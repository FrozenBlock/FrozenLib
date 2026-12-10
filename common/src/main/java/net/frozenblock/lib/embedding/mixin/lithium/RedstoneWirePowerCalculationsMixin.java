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

package net.frozenblock.lib.embedding.mixin.lithium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.EmbedViews;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.lithium.common.block.redstone.RedstoneWirePowerCalculations")
public abstract class RedstoneWirePowerCalculationsMixin {

	@ModifyVariable(
		method = "getNeighborSignal(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/redstone/RedstoneWireEvaluator;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ZZ)I",
		at = @At("HEAD"),
		argsOnly = true,
		require = 0
	)
	private static Block frozenLib$quietWires(Block wire) {
		if (CellPartContext.isOpen() && wire instanceof RedstoneWireBlock) ((RedStoneWireBlockAccessor) wire).frozenLib$setShouldSignal(false);
		return wire;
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

	@Redirect(
		method = {"getNeighborSignal", "getSignalFromSide"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		),
		require = 0
	)
	private static BlockState frozenLib$readThroughParts(
		LevelChunk chunk, BlockPos pos,
		@Local(argsOnly = true) Level level
	) {
		return EmbedViews.anyOpen() ? level.getBlockState(pos) : chunk.getBlockState(pos);
	}
}
