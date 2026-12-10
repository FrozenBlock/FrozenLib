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

package net.frozenblock.lib.embedding.mixin.platform;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.CellPartTarget;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerGameModeBreakMixin {

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/neoforged/neoforge/common/CommonHooks;fireBlockBreak(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/GameType;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/neoforged/neoforge/event/level/block/BreakBlockEvent;"
		)
	)
	private BreakBlockEvent frozenLib$breakEventOnPart(Level level, GameType mode, Player player, BlockPos pos, BlockState state, Operation<BreakBlockEvent> original) {
		final Embed part = ((CellPartTarget) this).frozenLib$getTarget(pos);
		if (part == null || !EmbeddedBlocksImpl.get(level, pos).contains(part)) return original.call(level, mode, player, pos, state);

		final BreakBlockEvent event = CellPartContext.call(level, pos, part, () -> original.call(level, mode, player, pos, state));
		if (event.isCanceled() && event.shouldNotifyClient() && player instanceof ServerPlayer serverPlayer) {
			serverPlayer.connection.send(new ClientboundBlockUpdatePacket(level, pos));
		}
		return event;
	}

	@WrapOperation(
		method = "removeBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;ZLnet/minecraft/world/item/ItemStack;)Z",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/world/level/material/FluidState;)Z"
		)
	)
	private boolean frozenLib$removePart(
		BlockState state,
		Level level,
		BlockPos pos,
		Player player,
		ItemStack tool,
		boolean willHarvest,
		FluidState fluid,
		Operation<Boolean> original
	) {
		return EmbeddedBlocksImpl.removeTargeted((CellPartTarget) this, level, pos, () -> original.call(state, level, pos, player, tool, willHarvest, fluid));
	}
}
