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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.CellPartTarget;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidResyncs;
import net.frozenblock.lib.embedding.impl.network.CellContentsUpdatePacket;
import net.frozenblock.lib.embedding.impl.network.CellPartTargetPacket;
import net.frozenblock.lib.network.api.NetworkingHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin implements CellPartTarget {
	@Shadow
	@Final
	protected ServerPlayer player;
	@Shadow
	protected ServerLevel level;

	@Unique
	@Nullable private BlockPos frozenLib$targetPos;
	@Unique
	@Nullable private Embed frozenLib$targetPart;
	@Unique
	private long frozenLib$broadcastTick = Long.MIN_VALUE;
	@Unique
	private boolean frozenLib$broadcastPending;

	@Unique
	@Override
	public void frozenLib$setTarget(BlockPos pos, @Nullable Embed part) {
		this.frozenLib$targetPos = pos.immutable();
		this.frozenLib$targetPart = part;
	}

	@Unique
	@Override
	public @Nullable Embed frozenLib$getTarget(BlockPos pos) {
		return pos.equals(this.frozenLib$targetPos) ? this.frozenLib$targetPart : null;
	}

	@Unique
	@Override
	public boolean frozenLib$mayBroadcast(long gameTime) {
		if (gameTime == this.frozenLib$broadcastTick) {
			this.frozenLib$broadcastPending = true;
			return false;
		}
		this.frozenLib$broadcastTick = gameTime;
		this.frozenLib$broadcastPending = false;
		return true;
	}

	@Unique
	@Override
	public boolean frozenLib$preventsDrops() {
		return this.player.preventsBlockDrops();
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void frozenLib$broadcastLatestTarget(CallbackInfo info) {
		if (!this.frozenLib$broadcastPending) return;
		this.frozenLib$broadcastPending = false;
		final BlockPos pos = this.frozenLib$targetPos;
		if (pos == null || !this.level.isLoaded(pos)) return;
		this.frozenLib$broadcastTick = this.level.getGameTime();
		CellPartTargetPacket.broadcast(this.player, pos, this.frozenLib$targetPart);
	}

	@WrapOperation(
		method = {"handleBlockBreakAction", "destroyBlock"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;blockActionRestricted(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/GameType;)Z"
		)
	)
	private boolean frozenLib$restrictedOnPart(ServerPlayer player, Level level, BlockPos pos, GameType mode, Operation<Boolean> original) {
		final Embed part = this.frozenLib$getTarget(pos);
		if (part == null || !EmbeddedBlocksImpl.get(level, pos).contains(part)) return original.call(player, level, pos, mode);

		return CellPartContext.call(level, pos, part, () -> original.call(player, level, pos, mode));
	}

	@WrapOperation(
		method = {"tick", "destroyBlock"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$targetPartState(ServerLevel level, BlockPos pos, Operation<BlockState> original) {
		final Embed part = this.frozenLib$getTarget(pos);
		if (part == null) return original.call(level, pos);

		return EmbeddedBlocksImpl.get(level, pos).contains(part) ? part.state() : Blocks.AIR.defaultBlockState();
	}

	@WrapOperation(
		method = "handleBlockBreakAction",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
			ordinal = 3
		)
	)
	private BlockState frozenLib$startOnPart(ServerLevel level, BlockPos pos, Operation<BlockState> original) {
		return this.frozenLib$targetPartState(level, pos, original);
	}

	@WrapOperation(
		method = "handleBlockBreakAction",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
			ordinal = 5
		)
	)
	private BlockState frozenLib$stopOnPart(ServerLevel level, BlockPos pos, Operation<BlockState> original) {
		return this.frozenLib$targetPartState(level, pos, original);
	}

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;playerWillDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$partWillBreak(
		Block block, Level level, BlockPos pos, BlockState state, Player player, Operation<BlockState> original
	) {
		final Embed part = this.frozenLib$getTarget(pos);
		if (part == null) return original.call(block, level, pos, state, player);

		return CellPartContext.call(level, pos, part, () -> original.call(block, level, pos, state, player));
	}

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"
		)
	)
	@Nullable
	private BlockEntity frozenLib$partBlockEntity(ServerLevel level, BlockPos pos, Operation<BlockEntity> original) {
		final Embed part = this.frozenLib$getTarget(pos);
		return part == null ? original.call(level, pos) : EmbedBlockEntities.get(level, pos, part);
	}

	@WrapOperation(
		method = "useItemOn",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$useTargetedPart(
		Level level,
		BlockPos pos,
		Operation<BlockState> original,
		@Local(argsOnly = true) BlockHitResult hit,
		@Local(argsOnly = true) ServerPlayer player,
		@Share("frozenLib$used") LocalRef<Embed> used
	) {
		final BlockState primary = original.call(level, pos);
		final Embed part = EmbeddedBlocksImpl.usedPart(level, pos, primary, hit.getLocation(), CollisionContext.of(player));
		used.set(part);
		return part == null ? primary : part.state();
	}

	@WrapOperation(
		method = "useItemOn",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"
		)
	)
	private InteractionResult frozenLib$useItemOnPart(
		BlockState state,
		ItemStack stack,
		Level level,
		Player player,
		InteractionHand hand,
		BlockHitResult hit,
		Operation<InteractionResult> original,
		@Share("frozenLib$used") LocalRef<Embed> used
	) {
		final Embed part = used.get();
		if (part == null) return original.call(state, stack, level, player, hand, hit);
		return CellPartContext.call(level, hit.getBlockPos(), part, () -> original.call(state, stack, level, player, hand, hit));
	}

	@WrapOperation(
		method = "useItemOn",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;useWithoutItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"
		)
	)
	private InteractionResult frozenLib$useWithoutItemOnPart(
		BlockState state,
		Level level,
		Player player,
		BlockHitResult hit,
		Operation<InteractionResult> original,
		@Share("frozenLib$used") LocalRef<Embed> used
	) {
		final Embed part = used.get();
		if (part == null) return original.call(state, level, player, hit);
		return CellPartContext.call(level, hit.getBlockPos(), part, () -> original.call(state, level, player, hit));
	}

	@WrapOperation(
		method = "useItemOn",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"
		)
	)
	private InteractionResult frozenLib$useStackOnPart(
		ItemStack stack, UseOnContext context, Operation<InteractionResult> original,
		@Share("frozenLib$used") LocalRef<Embed> used
	) {
		final Embed part = used.get();
		if (part == null || stack.getItem() instanceof BlockItem) return original.call(stack, context);
		return CellPartContext.call(context.getLevel(), context.getClickedPos(), part, () -> original.call(stack, context));
	}

	@Inject(method = "handleBlockBreakAction", at = @At("RETURN"))
	private void frozenLib$resyncTargetedCell(
		BlockPos pos,
		ServerboundPlayerActionPacket.Action action,
		Direction direction,
		int maxY,
		int sequence,
		CallbackInfo info
	) {
		if (!this.level.isLoaded(pos)) return;

		if (pos.equals(this.frozenLib$targetPos)) {
			NetworkingHelper.sendToPlayer(this.player, CellContentsUpdatePacket.of(this.level, pos));
			EmbedBlockEntities.sendTile(this.player, this.level, pos);
		}

		if (this.player.connection instanceof LoggedFluidResyncs resyncs && EmbeddedFluidsImpl.hasLoggedFluid(this.level, pos)) resyncs.frozenLib$resyncLoggedFluid(pos);
	}
}
