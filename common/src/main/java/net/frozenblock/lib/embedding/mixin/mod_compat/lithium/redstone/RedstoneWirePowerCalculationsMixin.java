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

package net.frozenblock.lib.embedding.mixin.mod_compat.lithium.redstone;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.view.EmbedViews;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.lithium.common.block.redstone.RedstoneWirePowerCalculations")
public abstract class RedstoneWirePowerCalculationsMixin {

	@Inject(
		method = "getNeighborSignal(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/redstone/RedstoneWireEvaluator;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ZZ)I",
		at = @At("HEAD"),
		require = 0
	)
	private static void frozenLib$quietWires(
		CallbackInfoReturnable<Integer> info,
		@Local(argsOnly = true) LocalRef<Block> block
	) {
		if (CellPartContext.isOpen() && block != null && block.get() instanceof RedstoneWireBlock) {
			((RedStoneWireBlockAccessor) block.get()).frozenLib$setShouldSignal(false);
		}
	}

	@ModifyReturnValue(
		method = "getNeighborSignal(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/redstone/RedstoneWireEvaluator;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ZZ)I",
		at = @At("RETURN"),
		require = 0
	)
	private static int frozenLib$wakeWires(
		int signal,
		@Local(argsOnly = true) Block wire
	) {
		if (CellPartContext.isOpen() && wire instanceof RedstoneWireBlock) ((RedStoneWireBlockAccessor) wire).frozenLib$setShouldSignal(true);
		return signal;
	}

	@WrapOperation(
		method = {"getNeighborSignal", "getSignalFromSide"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		),
		require = 0
	)
	private static BlockState frozenLib$readThroughParts(
		LevelChunk instance, BlockPos pos, Operation<BlockState> original,
		@Local(argsOnly = true) Level level
	) {
		return EmbedViews.anyOpen() ? level.getBlockState(pos) : original.call(instance, pos);
	}
}
