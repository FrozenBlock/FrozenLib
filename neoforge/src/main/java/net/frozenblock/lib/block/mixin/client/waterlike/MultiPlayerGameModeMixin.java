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

package net.frozenblock.lib.block.mixin.client.waterlike;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.frozenblock.lib.block.api.waterlike.WaterLikeBlock;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin { // In common mixins.json

	@ModifyExpressionValue(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;playerWillDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	public BlockState frozenLib$captureDestroyedBlockState(
		BlockState original,
		@Share("frozenLib$destroyedState") LocalRef<BlockState> destroyedStateRef
	) {
		destroyedStateRef.set(original);
		return original;
	}

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/world/level/material/FluidState;)Z"
		)
	)
	public boolean frozenLib$destroyWaterLikeBlock(
		BlockState instance,
		Level level,
		BlockPos blockPos,
		Player player,
		ItemStack itemStack,
		boolean b,
		FluidState fluidState,
		Operation<Boolean> original,
		@Share("frozenLib$destroyedState") LocalRef<BlockState> destroyedStateRef
	) {
		final BlockState destroyed = destroyedStateRef.get();
		if (destroyed.getBlock() instanceof WaterLikeBlock waterLikeBlock && level.getChunkAt(blockPos).getBlockState(blockPos).is(destroyed.getBlock())) {
			level.setBlock(blockPos, waterLikeBlock.postDestroyState(), Block.UPDATE_ALL_IMMEDIATE);
			return true;
		}
		return original.call(instance, level, blockPos, player, itemStack, b, fluidState);
	}
}
