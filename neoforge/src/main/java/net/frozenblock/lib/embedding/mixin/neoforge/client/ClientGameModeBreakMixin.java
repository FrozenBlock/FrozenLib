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

package net.frozenblock.lib.embedding.mixin.neoforge.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.client.ClientPartBreaking;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(MultiPlayerGameMode.class)
public abstract class ClientGameModeBreakMixin {

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/neoforged/neoforge/common/CommonHooks;fireBlockBreak(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/GameType;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/neoforged/neoforge/event/level/block/BreakBlockEvent;"
		)
	)
	private BreakBlockEvent frozenLib$breakEventOnPart(Level level, GameType mode, Player player, BlockPos pos, BlockState state, Operation<BreakBlockEvent> original) {
		final Embed part = ((ClientPartBreaking) this).frozenLib$destroyedPart(level, pos);
		if (part == null) return original.call(level, mode, player, pos, state);
		return CellPartContext.call(level, pos, part, () -> original.call(level, mode, player, pos, state));
	}

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/world/level/material/FluidState;)Z"
		)
	)
	private boolean frozenLib$removeDestroyedPart(
		BlockState state,
		Level level,
		BlockPos pos,
		Player player,
		ItemStack tool,
		boolean willHarvest,
		FluidState fluid,
		Operation<Boolean> original
	) {
		final BlockState emptied = fluid.createLegacyBlock();
		return ((ClientPartBreaking) this).frozenLib$replaceDestroyed(
			level,
			pos,
			emptied,
			replacement -> replacement == emptied ? original.call(state, level, pos, player, tool, willHarvest, fluid) : level.setBlock(pos, replacement, Block.UPDATE_ALL_IMMEDIATE)
		);
	}
}
