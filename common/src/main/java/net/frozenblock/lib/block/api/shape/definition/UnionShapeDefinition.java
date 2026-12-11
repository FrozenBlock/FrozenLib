package net.frozenblock.lib.block.api.shape.definition;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public record UnionShapeDefinition(List<ShapeDefinition> shapeDefinitions) implements ShapeDefinition {
	public static final MapCodec<UnionShapeDefinition> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		ShapeDefinition.CODEC.listOf().fieldOf("shape_definitions").forGetter(UnionShapeDefinition::shapeDefinitions)
	).apply(instance, UnionShapeDefinition::new));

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
		VoxelShape fixed = null;
		boolean cut = false;
		final List<ShapeGetter> dynamic = new ArrayList<>();
		for (ShapeDefinition shapeDefinition : this.shapeDefinitions) {
			final ShapeGetter getter = shapeDefinition.compile(state, role, getFromCacheOrCreate, onBlockStatePropertyMissing);
			cut |= getter.cutAtReach();
			if (getter.isFixed()) {
				fixed = fixed == null ? getter.fixedShape() : OrientedShape.or(fixed, getter.fixedShape());
			} else {
				dynamic.add(getter);
			}
		}

		return dynamic.isEmpty()
			? ShapeGetter.fixed(fixed == null ? Shapes.empty() : fixed, role, cut)
			: union(fixed, dynamic, role, cut);
	}

	public static ShapeGetter union(@Nullable VoxelShape fixed, List<ShapeGetter> parts, ShapeGetter.Role role, boolean cutAtReach) {
		return new ShapeGetter(
			ShapeGetter.Mode.UNION,
			role,
			fixed,
			parts.toArray(ShapeGetter[]::new),
			role == ShapeGetter.Role.OUTLINE ? null : ShapeGetter.REACH,
			cutAtReach
		);
	}
}
