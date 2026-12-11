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
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.registry.FrozenLibBuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

public interface ShapeDefinition {
	Codec<ShapeDefinition> CODEC = FrozenLibBuiltInRegistries.SHAPE_DEFINITION_TYPE.byNameCodec().dispatch(ShapeDefinition::codec, Function.identity());
	Codec<ShapeDefinition> SHAPE_CODEC = CODEC.validate(ShapeDefinition::validateShape);
	Codec<ShapeDefinition> SELECTION_CODEC = CODEC.validate(ShapeDefinition::validateSelection);
	Codec<ShapeDefinition> OUTLINE_SELECTION_CODEC = CODEC.validate(
		definition -> definition.equals(TypedShapeDefinition.SAME)
			? DataResult.success(definition)
			: validateSelection(definition)
		);

	private static DataResult<ShapeDefinition> validateShape(ShapeDefinition definition) {
		if (definition.refersTo(TypedShapeDefinition.Type.SAME)) return DataResult.error(() -> "\"same\" can only be used for an outline shape override's selection shape");
		return DataResult.success(definition);
	}

	private static DataResult<ShapeDefinition> validateSelection(ShapeDefinition definition) {
		if (definition.refersTo(TypedShapeDefinition.Type.SELECTION)) return DataResult.error(() -> "A selection can't be made of the selection itself");
		return validateShape(definition);
	}

	MapCodec<? extends ShapeDefinition> codec();

	/**
	 * @return Whether this is, or contains, a typed shape of that {@link TypedShapeDefinition.Type}.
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
		throw new IllegalStateException("Attempted to compile special case for: [" + state + ", " + this + ", role[" + compile.role().name() + "]");
	}
}
