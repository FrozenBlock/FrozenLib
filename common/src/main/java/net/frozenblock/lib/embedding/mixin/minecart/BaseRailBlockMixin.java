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

package net.frozenblock.lib.embedding.mixin.minecart;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellLines;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BaseRailBlock.class)
public abstract class BaseRailBlockMixin {

	@WrapOperation(
		method = "shouldBeRemoved",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/BaseRailBlock;canSupportRigidBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private static boolean frozenLib$leanOnPartialSteps(
		BlockGetter getter, BlockPos support, Operation<Boolean> original,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) Level level
	) {
		if (original.call(getter, support)) return true;
		if (support.getY() != pos.getY() || !CellPartContext.isOpen()) return false;

		final BlockState rail = level.getBlockState(pos);
		final double step = CellLines.levelIn(CellLines.reader(level), support, rail) - CellPartContext.levelOf(level, pos, rail);
		return CellLines.isPartial(step);
	}

	@WrapMethod(method = "getStateForPlacement")
	private BlockState frozenLib$placeAmongParts(BlockPlaceContext context, Operation<BlockState> original) {
		return CellPartContext.readingLines(context.getLevel(), context.getClickedPos(), Block.class.cast(this).defaultBlockState(), () -> original.call(context));
	}

	@ModifyVariable(method = "updateDir", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginTurn(
		BlockPos pos,
		@Local(argsOnly = true) Level level,
		@Local(argsOnly = true) BlockState state
	) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyReturnValue(method = "updateDir", at = @At("RETURN"))
	private BlockState frozenLib$endTurn(
		BlockState turned,
		@Local(argsOnly = true) BlockPos pos
	) {
		CellPartContext.endLines(pos);
		return turned;
	}

	@ModifyVariable(method = "onPlace", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginPlaced(
		BlockPos pos,
		@Local(argsOnly = true, ordinal = 0) BlockState state,
		@Local(argsOnly = true) Level level
	) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyVariable(method = "onPlace", at = @At("RETURN"), argsOnly = true)
	private BlockPos frozenLib$endPlaced(BlockPos pos) {
		CellPartContext.endLines(pos);
		return pos;
	}

	@ModifyVariable(method = "affectNeighborsAfterRemoval", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginRemoved(
		BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) ServerLevel level
	) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyVariable(method = "affectNeighborsAfterRemoval", at = @At("RETURN"), argsOnly = true)
	private BlockPos frozenLib$endRemoved(BlockPos pos) {
		CellPartContext.endLines(pos);
		return pos;
	}

	@ModifyVariable(method = "neighborChanged", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginChanged(BlockPos pos, @Local(argsOnly = true) BlockState state, @Local(argsOnly = true) Level level) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyVariable(method = "neighborChanged", at = @At("RETURN"), argsOnly = true)
	private BlockPos frozenLib$endChanged(BlockPos pos) {
		CellPartContext.endLines(pos);
		return pos;
	}
}
