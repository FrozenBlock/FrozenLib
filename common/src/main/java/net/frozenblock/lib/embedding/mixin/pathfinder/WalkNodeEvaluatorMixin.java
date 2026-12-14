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

package net.frozenblock.lib.embedding.mixin.pathfinder;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WalkNodeEvaluator.class)
public abstract class WalkNodeEvaluatorMixin {

	@ModifyExpressionValue(
		method = "getPathTypeFromState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private static BlockState frozenLib$tallestMember(
		BlockState original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return EmbeddedBlocksImpl.pathState(level, pos, original);
	}

	@ModifyExpressionValue(
		method = "getPathTypeFromState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private static FluidState frozenLib$loggedPathFluid(
		FluidState original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "blockState") BlockState state
	) {
		if (!original.isEmpty() || !EmbedRulesImpl.mayHoldContent(state)) return original;
		final FluidState logged = level.getFluidState(pos);
		return logged.isEmpty() ? EmbeddedBlocksImpl.getFillerFluid(level, pos) : logged;
	}

	@ModifyExpressionValue(
		method = "getPathTypeFromState",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;isPathfindable(Lnet/minecraft/world/level/pathfinder/PathComputationType;)Z"
		)
	)
	private static boolean frozenLib$filledCellsBlockPaths(
		boolean original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "blockState") BlockState state
	) {
		return original && !(EmbedRulesImpl.mayHoldContent(state) && EmbeddedBlocksImpl.fillsCell(level, pos, state));
	}

	@ModifyExpressionValue(
		method = "getFloorLevel(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)D",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		)
	)
	private static VoxelShape frozenLib$floorWithParts(
		VoxelShape shape,
		@Local(argsOnly = true) BlockGetter level,
		@Local(name = "target") BlockPos target
	) {
		return EmbeddedBlocksImpl.withMembers(level, target, shape, CollisionContext.empty());
	}
}
