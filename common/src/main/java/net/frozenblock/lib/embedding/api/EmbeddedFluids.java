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

package net.frozenblock.lib.embedding.api;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

@UtilityClass
public final class EmbeddedFluids {

	public static FluidState getLogged(BlockGetter level, BlockPos pos) {
		if (!level.getBlockState(pos).getFluidState().isEmpty()) return Fluids.EMPTY.defaultFluidState();
		return level.getFluidState(pos);
	}

	public static boolean isLogged(BlockGetter level, BlockPos pos) {
		return !getLogged(level, pos).isEmpty();
	}

	public static boolean canLog(BlockState state, FluidState fluid) {
		return LoggedFluidRules.canLog(state, fluid);
	}

	public static boolean setLogged(LevelAccessor level, BlockPos pos, FluidState fluid, @Block.UpdateFlags int flags) {
		return EmbeddedFluidsImpl.setLogged(level, pos, fluid, flags);
	}

	public static boolean setLogged(LevelAccessor level, BlockPos pos, FluidState fluid) {
		return setLogged(level, pos, fluid, Block.UPDATE_ALL);
	}
}
