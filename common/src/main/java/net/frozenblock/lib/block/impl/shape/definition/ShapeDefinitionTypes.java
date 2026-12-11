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

package net.frozenblock.lib.block.impl.shape.definition;

import com.mojang.serialization.MapCodec;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.block.api.shape.definition.BoxShapeDefinition;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.api.shape.definition.TypedShapeDefinition;
import net.frozenblock.lib.block.api.shape.definition.UnionShapeDefinition;
import net.frozenblock.lib.platform.api.registry.DeferredRegister;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class ShapeDefinitionTypes {

	public static void init() {
		final DeferredRegister<MapCodec<? extends ShapeDefinition>> register = DeferredRegister.create(
			FrozenLibRegistries.SHAPE_DEFINITION_TYPE,
			FrozenLibConstants.MOD_ID
		);

		register.register("box", () -> BoxShapeDefinition.MAP_CODEC);
		register.register("typed", () -> TypedShapeDefinition.MAP_CODEC);
		register.register("union", () -> UnionShapeDefinition.MAP_CODEC);

		register.register();
	}
}
