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

package net.frozenblock.lib.embedding.impl;

import net.frozenblock.lib.embedding.mixin.platform.IdMapperAccessor;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.registries.callback.BakeCallback;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class FluidStateIds implements BakeCallback<Fluid> {

	private FluidStateIds() {}

	public static void register() {
		BuiltInRegistries.FLUID.addCallback(new FluidStateIds());
	}

	@Override
	public void onBake(Registry<Fluid> registry) {
		final IdMapperAccessor ids = (IdMapperAccessor) Fluid.FLUID_STATE_REGISTRY;
		ids.frozenLib$getTToId().clear();
		ids.frozenLib$getIdToT().clear();
		ids.frozenLib$setNextId(0);
		for (Fluid fluid : registry) {
			for (FluidState state : fluid.getStateDefinition().getPossibleStates()) Fluid.FLUID_STATE_REGISTRY.add(state);
		}
	}
}
