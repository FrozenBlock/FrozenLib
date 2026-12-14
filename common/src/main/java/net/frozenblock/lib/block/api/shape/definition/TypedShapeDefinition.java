/*
 * Copyright (C) 2026 FrozenBlock
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.frozenblock.lib.block.api.shape.definition;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.BlockShapeCompilerHelper;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public record TypedShapeDefinition(Type shape) implements ShapeDefinition {
	public static final TypedShapeDefinition OUTLINE = new TypedShapeDefinition(Type.OUTLINE);
	public static final TypedShapeDefinition COLLISION = new TypedShapeDefinition(Type.COLLISION);
	public static final TypedShapeDefinition INTERACTION = new TypedShapeDefinition(Type.INTERACTION);
	public static final TypedShapeDefinition FULL = new TypedShapeDefinition(Type.FULL);
	public static final TypedShapeDefinition EMPTY = new TypedShapeDefinition(Type.EMPTY);
	/**
	 * The block's selection, for collisions and outline files' drawn shapes.
	 */
	public static final TypedShapeDefinition SELECTION = new TypedShapeDefinition(Type.SELECTION);
	public static final TypedShapeDefinition SAME = new TypedShapeDefinition(Type.SAME);
	public static final MapCodec<TypedShapeDefinition> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		Type.CODEC.fieldOf("shape").forGetter(TypedShapeDefinition::shape)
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
		if (this.shape == Type.FULL) {
			return getFromCacheOrCreate.apply(
				new Key(Type.FULL, role),
				() -> ShapeGetter.fixed(Shapes.block(), role, false)
			);
		}

		if (this.shape == Type.EMPTY) {
			return getFromCacheOrCreate.apply(
				new Key(Type.EMPTY, role),
				() -> ShapeGetter.fixed(Shapes.empty(), role, false)
			);
		}

		if (this.shape == Type.SELECTION) {
			if (role == ShapeGetter.Role.COLLISION) throw new IllegalStateException("Typed shape definition (shape[selection], role[COLLISION]) is not being handled as a special case");

			return getFromCacheOrCreate.apply(
				new Key(Type.SELECTION, role),
				() -> vanilla(Type.SELECTION)
			);
		}

		return vanilla(this.shape, role, state, BlockShapeCompilerHelper.horizontalOffset(state), BlockShapeCompilerHelper.downwardOffset(state));
	}

	@Override
	public boolean refersTo(Type type) {
		return this.shape == type;
	}

	@Override
	public boolean isSpecialCompileCase(BlockState state, ShapeGetter.Role role) {
		return this.shape == Type.SELECTION && role == ShapeGetter.Role.COLLISION;
	}

	@Override
	public ShapeGetter compileSpecialCase(BlockState state, BlockShapeCompilerHelper.Compile compile) {
		if (this.shape != Type.SELECTION || compile.role() != ShapeGetter.Role.COLLISION) {
			throw new IllegalStateException(
				"Trying to compile typed shape definition as special case, but isn't a special case: "
				+ "shape[" + this.shape.getSerializedName() + "], role[" + compile.role().name() + "]"
			);
		}

		return getShapeGetterForSelectionTypeCollision(state, compile);
	}

	public static ShapeGetter getShapeGetterForSelectionTypeCollision(BlockState state, BlockShapeCompilerHelper.Compile compile) {
		final ShapeDefinition selectionShapeDefinition = compile.selection() == null
			? OUTLINE
			: compile.selection();

		final ShapeGetter shapeGetter = BlockShapeCompilerHelper.compile(
			selectionShapeDefinition,
			state,
			new BlockShapeCompilerHelper.Compile(compile.role(), compile.compiled(), compile.reportMissingProblem(), compile.onReachesTooFar(), null, false)
		);

		return BlockShapeCompilerHelper.maybeWrapForOffset(shapeGetter, state, compile.supportsRandomOffset(), compile.compiled());
	}

	static ShapeGetter vanilla(Type type) {
		return new ShapeGetter(getModeFor(type, ShapeGetter.Role.BASE), ShapeGetter.Role.BASE, null, ShapeGetter.NO_PARTS, null, false);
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
		if (state.getBlock().hasDynamicShape()) return ShapeGetter.BLOCK_SHAPE_MAXIMUM_BOUNDS;

		final VoxelShape shape = switch (mode) {
			case COLLISION -> BlockShapeOverrideHelper.getCollisionShapeFromVanillaMethod(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			case INTERACTION -> state.getInteractionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			case OWN -> role == ShapeGetter.Role.COLLISION
				?  BlockShapeOverrideHelper.getCollisionShapeFromVanillaMethod(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty())
				: state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			default -> state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
		};

		if (shape.isEmpty()) return ShapeGetter.FULL_BLOCK_BOX;

		final AABB bounds = shape.bounds().move(state.getOffset(BlockPos.ZERO).reverse());
		return new AABB(
			Math.min(bounds.minX - horizontal, 0D), Math.min(bounds.minY - Math.max(down, 0D), 0D), Math.min(bounds.minZ - horizontal, 0D),
			Math.max(bounds.maxX + horizontal, 1D), Math.max(bounds.maxY + Math.max(-down, 0D), 1D), Math.max(bounds.maxZ + horizontal, 1D)
		).intersect(ShapeGetter.BLOCK_SHAPE_MAXIMUM_BOUNDS);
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
