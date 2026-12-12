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
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartTarget;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidResyncs;
import net.frozenblock.lib.embedding.impl.MixedSlots;
import net.frozenblock.lib.embedding.impl.network.CellContentsUpdatePacket;
import net.frozenblock.lib.embedding.impl.network.LoggedFluidsUpdatePacket;
import net.frozenblock.lib.network.api.NetworkingHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin implements LoggedFluidResyncs {
	@Shadow
	public ServerPlayer player;

	@Unique
	private final LongSet frozenLib$fluidResyncs = new LongOpenHashSet();

	@Unique
	@Override
	public void frozenLib$resyncLoggedFluid(BlockPos pos) {
		this.frozenLib$fluidResyncs.add(pos.asLong());
	}

	@Inject(
		method = "tick",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;ackBlockChangesUpTo:I",
			opcode = Opcodes.PUTFIELD,
			ordinal = 0,
			shift = At.Shift.AFTER
		)
	)
	private void frozenLib$resyncLoggedFluidsAfterAck(CallbackInfo info) {
		final LongSet resyncs = this.frozenLib$fluidResyncs;
		if (resyncs.isEmpty()) return;
		final ServerLevel level = this.player.level();
		final LongIterator iterator = resyncs.iterator();
		while (iterator.hasNext()) {
			final BlockPos pos = BlockPos.of(iterator.nextLong());
			if (level.isLoaded(pos) && !level.isOutsideBuildHeight(pos)) NetworkingHelper.sendToPlayer(this.player, LoggedFluidsUpdatePacket.of(level, pos));
		}

		resyncs.clear();
	}

	@Inject(
		method = "handleUseItem",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayerGameMode;useItem(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"
		)
	)
	private void frozenLib$noteBucketTarget(ServerboundUseItemPacket packet, CallbackInfo info) {
		if (!(this.player.getItemInHand(packet.hand()).getItem() instanceof BucketItem bucket)) return;

		final BlockHitResult hit = ItemAccessor.frozenLib$getPlayerPOVHitResult(this.player.level(), this.player, bucket.getFluidContext());
		if (hit.getType() != HitResult.Type.BLOCK) return;

		this.frozenLib$resyncLoggedFluid(hit.getBlockPos());
		this.frozenLib$resyncLoggedFluid(hit.getBlockPos().relative(hit.getDirection()));
	}

	@Inject(method = "handleUseItemOn", at = @At("HEAD"))
	private void frozenLib$noteUsedItem(
		ServerboundUseItemOnPacket packet, CallbackInfo info,
		@Share("frozenLib$predicts") LocalBooleanRef predicts
	) {
		final Item item = this.player.getItemInHand(packet.hand()).getItem();
		predicts.set(item instanceof BlockItem || item instanceof BucketItem);
	}

	@Inject(method = "handleUseItemOn", at = @At("RETURN"))
	private void frozenLib$resyncUsedCells(
		ServerboundUseItemOnPacket packet, CallbackInfo info,
		@Share("frozenLib$predicts") LocalBooleanRef predicts
	) {
		final ServerLevel level = this.player.level();
		final BlockPos pos = packet.hitResult().getBlockPos();
		for (BlockPos cell : new BlockPos[]{pos, pos.relative(packet.hitResult().getDirection())}) {
			if (!level.isLoaded(cell) || level.isOutsideBuildHeight(cell)) continue;

			if (predicts.get() || !EmbeddedBlocksImpl.get(level, cell).isEmpty() || EmbeddedBlocksImpl.encasedCell(level, cell) != null) {
				NetworkingHelper.sendToPlayer(this.player, CellContentsUpdatePacket.of(level, cell));
				EmbedBlockEntities.sendTile(this.player, level, cell);
			}

			if (predicts.get() || EmbeddedFluidsImpl.hasLoggedFluid(level, cell)) this.frozenLib$resyncLoggedFluid(cell);
		}
	}

	@ModifyExpressionValue(
		method = "handleUseItemOn",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/phys/Vec3;subtract(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"
		)
	)
	private Vec3 frozenLib$reachContents(
		Vec3 distance,
		@Local(name = "blockHit") BlockHitResult blockHit
	) {
		return EmbeddedBlocksImpl.onContents(this.player.level(), blockHit.getBlockPos(), blockHit.getLocation()) ? Vec3.ZERO : distance;
	}

	@WrapOperation(
		method = "handlePickItemFromBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$pickTargetedPart(ServerLevel level, BlockPos pos, Operation<BlockState> original) {
		final BlockState primary = original.call(level, pos);
		final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
		final Embed part = ((CellPartTarget) this.player.gameMode).frozenLib$getTarget(pos);
		final BlockState picked = part != null && parts.contains(part) ? part.state() : primary;
		if (!MixedSlots.hasMarkers(parts) || MixedSlots.hostState(primary, parts) != picked) return picked;

		if (this.player.pick(this.player.blockInteractionRange(), 1F, false) instanceof BlockHitResult hit && hit.getBlockPos().equals(pos)) {
			return MixedSlots.stateAt(level, pos, primary, hit.getLocation());
		}

		return picked;
	}
}
