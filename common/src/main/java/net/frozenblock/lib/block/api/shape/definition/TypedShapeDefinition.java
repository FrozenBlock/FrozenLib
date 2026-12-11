package net.frozenblock.lib.block.api.shape.definition;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public record TypedShapeDefinition(Type type) implements ShapeDefinition {
	public static final MapCodec<TypedShapeDefinition> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		Type.CODEC.fieldOf("type").forGetter(TypedShapeDefinition::type)
	).apply(instance, TypedShapeDefinition::new));

	@Override
	public MapCodec<? extends ShapeDefinition> codec() {
		return MAP_CODEC;
	}

	@Override
	public ShapeGetter compile(
		BlockState state,
		ShapeGetter.Role role,
		BiFunction<Object, Supplier<ShapeGetter>, ShapeGetter> getFromCacheOrCreate,
		Consumer<String> onBlockStatePropertyMissing
	) {
		if (this.type == Type.FULL) {
			return getFromCacheOrCreate.apply(
				new Key(Type.FULL, role),
				() -> ShapeGetter.fixed(Shapes.block(), role, false)
			);
		}

		if (this.type == Type.EMPTY) {
			return getFromCacheOrCreate.apply(
				new Key(Type.EMPTY, role),
				() -> ShapeGetter.fixed(Shapes.empty(), role, false)
			);
		}

		if (this.type == Type.SELECTION) {
			if (role == ShapeGetter.Role.COLLISION) throw new IllegalStateException("Typed shape definition (selection, collision,) is not being handled as a special case");

			return getFromCacheOrCreate.apply(
				new Key(Type.SELECTION, role),
				() -> vanilla(Type.SELECTION)
			);
		}

		if (role == ShapeGetter.Role.OUTLINE) {
			return getFromCacheOrCreate.apply(
				new Key(this.type, role),
				() -> vanilla(this.type)
			);
		}

		return vanilla(this.type, role, state, BlockShapes.horizontalOffset(state), BlockShapes.downwardOffset(state));
	}

	@Override
	public boolean isSpecialCompileCase(BlockState state, ShapeGetter.Role role) {
		return this.type == Type.SELECTION && role == ShapeGetter.Role.COLLISION;
	}

	@Override
	public ShapeGetter compileSpecialCase(BlockState state, BlockShapes.Compile compile) {
		if (this.type != Type.SELECTION || compile.role() != ShapeGetter.Role.COLLISION) {
			throw new IllegalStateException("Trying to compile typed shape definition as special case, but isn't a special case");
		}

		return getShapeGetterForSelectionTypeCollision(state, compile);
	}

	public static ShapeGetter getShapeGetterForSelectionTypeCollision(BlockState state, BlockShapes.Compile compile) {
		final ShapeDefinition selectionShapeDefinition = compile.selection() == null
			? new TypedShapeDefinition(Type.OUTLINE)
			: compile.selection();

		final ShapeGetter shapeGetter = BlockShapes.compile(
			selectionShapeDefinition,
			state,
			new BlockShapes.Compile(compile.role(), compile.compiled(), compile.missingProperties(), compile.far(), null, false)
		);

		return BlockShapes.moving(shapeGetter, state, compile.selectionOffset(), compile.compiled());
	}

	static ShapeGetter vanilla(Type type) {
		return new ShapeGetter(getModeFor(type, ShapeGetter.Role.OUTLINE), ShapeGetter.Role.OUTLINE, null, ShapeGetter.NO_PARTS, null, false);
	}

	/**
	 * @param horizontal the most the random offset moves the block along x and z
	 * @param down the most it moves the block down; negative means up
	 * @return a getter for vanilla's selection or collision of one block state, measured with room for its random offset
	 */
	static ShapeGetter vanilla(Type type, ShapeGetter.Role role, BlockState state, double horizontal, double down) {
		final ShapeGetter.Mode mode = getModeFor(type, role);
		return new ShapeGetter(mode, role, null, ShapeGetter.NO_PARTS, measured(mode, role, state, horizontal, down), false);
	}

	private static AABB measured(ShapeGetter.Mode mode, ShapeGetter.Role role, BlockState state, double horizontal, double down) {
		if (state.getBlock().hasDynamicShape()) return ShapeGetter.REACH;

		final VoxelShape shape = switch (mode) {
			case COLLISION -> BlockShapes.vanillaCollision(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			case INTERACTION -> state.getInteractionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			case OWN -> role == ShapeGetter.Role.COLLISION
				? BlockShapes.vanillaCollision(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty())
				: state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			default -> state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
		};

		if (shape.isEmpty()) return ShapeGetter.BLOCK;

		final AABB bounds = shape.bounds().move(state.getOffset(BlockPos.ZERO).reverse());
		return new AABB(
			Math.min(bounds.minX - horizontal, 0D), Math.min(bounds.minY - Math.max(down, 0D), 0D), Math.min(bounds.minZ - horizontal, 0D),
			Math.max(bounds.maxX + horizontal, 1D), Math.max(bounds.maxY + Math.max(-down, 0D), 1D), Math.max(bounds.maxZ + horizontal, 1D)
		).intersect(ShapeGetter.REACH);
	}

	private static ShapeGetter.Mode getModeFor(TypedShapeDefinition.Type type, ShapeGetter.Role role) {
		return switch (type) {
			case COLLISION -> role == ShapeGetter.Role.COLLISION ? ShapeGetter.Mode.OWN : ShapeGetter.Mode.COLLISION;
			case INTERACTION -> ShapeGetter.Mode.INTERACTION;
			case SELECTION -> ShapeGetter.Mode.SELECTION;
			default -> role == ShapeGetter.Role.COLLISION ? ShapeGetter.Mode.OUTLINE : ShapeGetter.Mode.OWN;
		};
	}

	public enum Type implements StringRepresentable {
		OUTLINE("outline"),
		COLLISION("collision"),
		INTERACTION("interaction"),
		FULL("full"),
		EMPTY("empty"),
		SELECTION("selection"),
		SAME("same");
		public static final EnumCodec<Type> CODEC = StringRepresentable.fromEnum(Type::values);

		private final String name;

		Type(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	private record Key(Type type, ShapeGetter.Role role) {}
}
