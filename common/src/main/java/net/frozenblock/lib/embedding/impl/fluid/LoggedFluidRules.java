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

package net.frozenblock.lib.embedding.impl.fluid;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbedTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class LoggedFluidRules {

	public static EmbedTypes.LogMode mode(BlockState state, FluidState fluid) {
		if (fluid.isEmpty()) return EmbedTypes.LogMode.NONE;
		return EmbedRulesImpl.logMode(state, fluid.getType());
	}

	public static boolean canLog(BlockState state, FluidState fluid) {
		if (!state.getFluidState().isEmpty()) return false;
		return switch (mode(state, fluid)) {
			case PASSABLE -> true;
			case SHAPED -> !EmbedRulesImpl.hasFlag(state, ResolvedEmbedRules.FLAG_FLUID_FULL);
			case NONE -> false;
		};
	}

	public static boolean isLoggable(BlockState state) {
		return EmbedRulesImpl.hasFlag(state, ResolvedEmbedRules.FLAG_LOGGABLE);
	}

	public static boolean isFull(BlockState state) {
		return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
			|| Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	public static boolean canHold(BlockState state, FluidState fluid) {
		return state.is(Blocks.MOVING_PISTON) || canLog(state, fluid);
	}
}
