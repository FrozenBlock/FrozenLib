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

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public record UnionShapeDefinition(List<ShapeDefinition> shapeDefinitions) implements ShapeDefinition {
	public static final MapCodec<UnionShapeDefinition> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		FormatCodecs.nonEmptyList(Codec.lazyInitialized(() -> ShapeDefinition.CODEC).listOf()).fieldOf("union").forGetter(UnionShapeDefinition::shapeDefinitions)
	).apply(instance, UnionShapeDefinition::new));
	static final Codec<ShapeDefinition> SHORT = FormatCodecs.upcast(MAP_CODEC.codec(), UnionShapeDefinition.class);

	public UnionShapeDefinition {
		shapeDefinitions = List.copyOf(shapeDefinitions);
	}

	public static UnionShapeDefinition of(ShapeDefinition... shapeDefinitions) {
		return new UnionShapeDefinition(List.of(shapeDefinitions));
	}

	@Override
	public boolean refersTo(TypedShapeDefinition.Type type) {
		for (ShapeDefinition shapeDefinition : this.shapeDefinitions) {
			if (shapeDefinition.refersTo(type)) return true;
		}
		return false;
	}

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
