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

package net.frozenblock.lib.embedding.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellLines;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PoweredRailBlock.class)
public abstract class PoweredRailBlockMixin {

	@Unique
	private static final EmbedThreadLocal<BlockPos> FROZENLIB$SEARCH_POS = EmbedThreadLocal.create();
	@Unique
	private static final EmbedThreadLocal<BlockState> FROZENLIB$SEARCH_STATE = EmbedThreadLocal.create();

	@WrapMethod(method = "findPoweredRailSignal")
	private boolean frozenLib$searchFromRail(
		Level level,
		BlockPos pos,
		BlockState state,
		boolean forward,
		int searchDepth,
		Operation<Boolean> original
	) {
		final BlockPos outerPos = FROZENLIB$SEARCH_POS.get();
		final BlockState outerState = FROZENLIB$SEARCH_STATE.get();
		FROZENLIB$SEARCH_POS.set(pos);
		FROZENLIB$SEARCH_STATE.set(state);
		try {
			return original.call(level, pos, state, forward, searchDepth);
		} finally {
			FROZENLIB$SEARCH_POS.set(outerPos);
			FROZENLIB$SEARCH_STATE.set(outerState);
		}
	}

	@WrapOperation(
		method = "findPoweredRailSignal",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/PoweredRailBlock;isSameRailWithPower(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ZILnet/minecraft/world/level/block/state/properties/RailShape;)Z"
		)
	)
	private boolean frozenLib$followAcrossSteps(
		PoweredRailBlock block,
		Level level,
		BlockPos target,
		boolean searchForward,
		int searchDepth,
		RailShape shape,
		Operation<Boolean> original,
		@Local(argsOnly = true) BlockPos from,
		@Local(argsOnly = true) BlockState fromState
	) {
		if (original.call(block, level, target, searchForward, searchDepth, shape)) return true;
		if (!CellPartContext.isOpen()) return false;
		final BlockPos step = CellLines.acrossStep(level, from, fromState, target);
		return step != null && original.call(block, level, step, searchForward, searchDepth, shape);
	}

	@WrapOperation(
		method = "isSameRailWithPower",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$railSeenFromSearch(Level level, BlockPos pos, Operation<BlockState> original) {
		final BlockPos from = FROZENLIB$SEARCH_POS.get();
		if (from == null || !CellPartContext.isOpen()) return original.call(level, pos);
		return CellLines.seenFrom(level, from, FROZENLIB$SEARCH_STATE.get(), pos);
	}
}
