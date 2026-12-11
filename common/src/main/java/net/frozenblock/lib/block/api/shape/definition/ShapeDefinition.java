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
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.registry.FrozenLibBuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A shape as block shape and outline files write it. A name is a {@link TypedShapeDefinition}, a list of boxes or a map with
 * {@code boxes} a {@link BoxShapeDefinition} and a map with {@code union} a {@link UnionShapeDefinition}; a map with a
 * {@code type} is read by that type's codec. Shapes are written in the short form when they have one.
 */
public interface ShapeDefinition {
	Codec<ShapeDefinition> CODEC = FrozenLibBuiltInRegistries.SHAPE_DEFINITION_TYPE.byNameCodec().dispatch(ShapeDefinition::codec, Function.identity());

	MapCodec<? extends ShapeDefinition> codec();

	/**
	 * @return whether this is or contains a typed shape of that type
	 */
	default boolean refersTo(TypedShapeDefinition.Type type) {
		return false;
	}

	ShapeGetter compile(
		BlockState state,
		ShapeGetter.Role role,
		BiFunction<Object, Supplier<ShapeGetter>, ShapeGetter> getFromCacheOrCreate,
		Consumer<String> onBlockStatePropertyMissing
	);

	default boolean isSpecialCompileCase(BlockState state, ShapeGetter.Role role) {
		return false;
	}

	default ShapeGetter compileSpecialCase(BlockState state, BlockShapes.Compile compile) {
		throw new IllegalStateException("Trying to compile special case for... a non-special case.");
	}
}
