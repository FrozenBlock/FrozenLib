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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultifaceBlock.class)
public abstract class MultifaceBlockMixin {

	@ModifyReturnValue(
		method = "canAttachTo(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
		at = @At("RETURN")
	)
	private static boolean frozenLib$attachToShownFaces(
		boolean original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) Direction towardsNeighbor,
		@Local(argsOnly = true) BlockPos neighborPos,
		@Local(argsOnly = true) BlockState neighborState
	) {
		final Direction face = towardsNeighbor.getOpposite();
		if (original) return !BlockShapeOverrideHelper.hasFillerShape(neighborState) || EmbeddedBlocksImpl.fillerFaceShown(level, neighborPos, neighborState, face);

		return EmbeddedBlocksImpl.supports(level, neighborPos, neighborState, face, SupportType.FULL);
	}
}
