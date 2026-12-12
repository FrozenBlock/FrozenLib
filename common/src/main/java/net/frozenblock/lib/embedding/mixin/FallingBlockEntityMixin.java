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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.frozenblock.lib.embedding.api.EmbeddedFluids;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FallingBlockEntity.class)
public abstract class FallingBlockEntityMixin {

	@Shadow
	private BlockState blockState;
	@Shadow
	public boolean dropItem;

	@ModifyExpressionValue(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;canBeReplaced(Lnet/minecraft/world/item/context/BlockPlaceContext;)Z"
		)
	)
	private boolean frozenLib$settleIntoCell(boolean original) {
		if (original) return true;

		final FallingBlockEntity entity = FallingBlockEntity.class.cast(this);
		if (EmbeddedBlocksImpl.land(entity.level(), entity.blockPosition(), this.blockState)) this.dropItem = false;
		return false;
	}

	@WrapOperation(
		method = "fall",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private static boolean frozenLib$leaveLoggedFluid(Level level, BlockPos pos, BlockState state, Operation<Boolean> original) {
		if (state.isAir()) {
			final FluidState logged = EmbeddedFluids.getLogged(level, pos);
			if (!logged.isEmpty()) state = logged.createLegacyBlock();
		}

		return original.call(level, pos, state);
	}

	@WrapOperation(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$logLandingFluid(Level level, BlockPos pos, BlockState state, Operation<Boolean> original) {
		final FluidState before = level.getFluidState(pos);
		final boolean placed = original.call(level, pos, state);
		if (placed) EmbeddedFluidsImpl.keepFluid(level, pos, before, Block.UPDATE_ALL);
		return placed;
	}
}
