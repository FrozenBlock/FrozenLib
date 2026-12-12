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

package net.frozenblock.lib.embedding.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.LoggedFluidStorage;
import net.frozenblock.lib.embedding.impl.client.CellPartsClient;
import net.frozenblock.lib.embedding.impl.client.ClientPartBreaking;
import net.frozenblock.lib.embedding.impl.networking.CellPartTargetPacket;
import net.frozenblock.lib.networking.api.ClientNetworkingHelper;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@ClientOnly
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin implements ClientPartBreaking {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private int destroyDelay;

	@Shadow
	@Final
	private static int DEFAULT_DESTROY_COOLDOWN_TICKS;
	@Unique
	@Nullable private Embed frozenLib$destroyPart;
	@Unique
	@Nullable private BlockPos frozenLib$sentPos;
	@Unique
	@Nullable private Embed frozenLib$sentPart;

	@Unique
	private @Nullable Embed frozenLib$aimedPart(BlockPos pos) {
		final ClientLevel level = this.minecraft.level;
		if (level == null || !(this.minecraft.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) return null;

		final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
		final Entity aiming = this.minecraft.getCameraEntity() == null ? this.minecraft.player : this.minecraft.getCameraEntity();
		final int target = EmbeddedBlocksImpl.target(
			level,
			pos,
			level.getBlockState(pos),
			parts,
			hit.getLocation(),
			aiming == null ? CollisionContext.empty() : CollisionContext.of(aiming)
		);
		return target < 0 ? null : parts.get(target);
	}

	@Unique
	private void frozenLib$aim(BlockPos pos, boolean resend) {
		final ClientLevel level = this.minecraft.level;
		if (level == null) return;

		this.frozenLib$destroyPart = this.frozenLib$aimedPart(pos);
		if (this.minecraft.player != null) CellPartsClient.setBreaking(this.minecraft.player.getId(), pos, this.frozenLib$destroyPart);

		final boolean changed = !pos.equals(this.frozenLib$sentPos) || !Objects.equals(this.frozenLib$destroyPart, this.frozenLib$sentPart);
		if (!changed && !resend) return;
		if (this.frozenLib$destroyPart == null && EmbeddedBlocksImpl.get(level, pos).isEmpty() && !pos.equals(this.frozenLib$sentPos)) return;

		ClientNetworkingHelper.sendToServer(new CellPartTargetPacket(pos, Optional.ofNullable(this.frozenLib$destroyPart)));
		this.frozenLib$sentPos = pos.immutable();
		this.frozenLib$sentPart = this.frozenLib$destroyPart;
	}

	@Unique
	private boolean frozenLib$isTargetingPart(BlockPos pos) {
		return this.frozenLib$destroyPart != null && pos.equals(this.frozenLib$sentPos);
	}

	@Unique
	@Override
	public @Nullable Embed frozenLib$destroyedPart(Level level, BlockPos pos) {
		if (!this.frozenLib$isTargetingPart(pos)) return null;
		return EmbeddedBlocksImpl.get(level, pos).contains(this.frozenLib$destroyPart) ? this.frozenLib$destroyPart : null;
	}

	@Inject(method = "startDestroyBlock", at = @At("HEAD"))
	private void frozenLib$aimAtPart(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> info) {
		this.frozenLib$aim(pos, true);
	}

	@Inject(method = "handlePickItemFromBlock", at = @At("HEAD"))
	private void frozenLib$aimPick(BlockPos pos, boolean includeData, CallbackInfo info) {
		this.frozenLib$aim(pos, true);
	}

	@Inject(method = "continueDestroyBlock", at = @At("HEAD"))
	private void frozenLib$aimCreative(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> info) {
		if (this.minecraft.player != null && this.minecraft.player.getAbilities().instabuild) this.frozenLib$aim(pos, false);
	}

	@WrapOperation(
		method = {"startDestroyBlock", "destroyBlock"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;blockActionRestricted(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/GameType;)Z"
		)
	)
	private boolean frozenLib$restrictedOnPart(LocalPlayer player, Level level, BlockPos pos, GameType mode, Operation<Boolean> original) {
		final Embed part = this.frozenLib$destroyedPart(level, pos);
		if (part == null) return original.call(player, level, pos, mode);
		return CellPartContext.call(level, pos, part, () -> original.call(player, level, pos, mode));
	}

	@ModifyReturnValue(method = "sameDestroyTarget", at = @At("RETURN"))
	private boolean frozenLib$setSamePartIfAimedAtSame(
		boolean original,
		@Local(argsOnly = true) BlockPos pos
	) {
		return original && Objects.equals(this.frozenLib$aimedPart(pos), this.frozenLib$destroyPart);
	}

	@WrapOperation(
		method = {"startDestroyBlock", "continueDestroyBlock", "stopDestroyBlock"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$destroyingPartState(ClientLevel level, BlockPos pos, Operation<BlockState> original) {
		if (!this.frozenLib$isTargetingPart(pos)) return original.call(level, pos);

		final Embed part = this.frozenLib$destroyedPart(level, pos);
		return part == null ? Blocks.AIR.defaultBlockState() : part.state();
	}

	@WrapOperation(
		method = "performUseItemOn",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$useTargetedPart(
		ClientLevel level,
		BlockPos pos,
		Operation<BlockState> original,
		@Local(argsOnly = true) BlockHitResult hit,
		@Local(argsOnly = true) LocalPlayer player,
		@Share("frozenLib$used") LocalRef<Embed> used
	) {
		final BlockState primary = original.call(level, pos);
		final Embed part = EmbeddedBlocksImpl.usedPart(level, pos, primary, hit.getLocation(), CollisionContext.of(player));
		used.set(part);
		return part == null ? primary : part.state();
	}

	@WrapOperation(
		method = "performUseItemOn",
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
		return CellPartsClient.asPart(level, hit.getBlockPos(), part, () -> original.call(state, stack, level, player, hand, hit));
	}

	@WrapOperation(
		method = "performUseItemOn",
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
		return CellPartsClient.asPart(level, hit.getBlockPos(), part, () -> original.call(state, level, player, hit));
	}

	@WrapOperation(
		method = "performUseItemOn",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"
		)
	)
	private InteractionResult frozenLib$useStackOnPart(
		ItemStack stack,
		UseOnContext context,
		Operation<InteractionResult> original,
		@Share("frozenLib$used") LocalRef<Embed> used
	) {
		final Embed part = used.get();
		if (part == null || stack.getItem() instanceof BlockItem) return original.call(stack, context);
		return CellPartsClient.asPart(context.getLevel(), context.getClickedPos(), part, () -> original.call(stack, context));
	}

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$destroyedPartState(Level level, BlockPos pos, Operation<BlockState> original) {
		if (!this.frozenLib$isTargetingPart(pos)) return original.call(level, pos);

		final Embed part = this.frozenLib$destroyedPart(level, pos);
		return part == null ? Blocks.AIR.defaultBlockState() : part.state();
	}

	@WrapOperation(
		method = "destroyBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;playerWillDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$partWillBreak(
		Block block,
		Level level,
		BlockPos pos,
		BlockState state,
		Player player,
		Operation<BlockState> original
	) {
		final Embed part = this.frozenLib$destroyedPart(level, pos);
		if (part == null) return original.call(block, level, pos, state, player);

		return CellPartsClient.asPart(level, pos, part, () -> original.call(block, level, pos, state, player));
	}

	@Unique
	@Override
	public boolean frozenLib$replaceDestroyed(Level level, BlockPos pos, BlockState replacement, Function<BlockState, Boolean> set) {
		if (this.frozenLib$isTargetingPart(pos)) {
			final Embed part = this.frozenLib$destroyPart;
			this.frozenLib$destroyPart = null;
			this.frozenLib$sentPart = null;
			this.destroyDelay = DEFAULT_DESTROY_COOLDOWN_TICKS;
			return EmbeddedBlocksImpl.remove(level, pos, part);
		}

		if (!replacement.isAir()) return set.apply(replacement);

		final BlockState encased = LoggedFluidStorage.of(level.getChunkAt(pos), pos.getY()).frozenLib$getEncased(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		if (encased != null) return set.apply(encased);

		final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
		if (parts.isEmpty()) return set.apply(replacement);

		final EmbeddedBlocksImpl.Promotion promotion = EmbeddedBlocksImpl.promotion(level, pos, parts);
		if (promotion.primary() == null) {
			EmbeddedBlocksImpl.set(level, pos, List.of());
			return set.apply(replacement);
		}

		this.destroyDelay = DEFAULT_DESTROY_COOLDOWN_TICKS;
		EmbeddedBlocksImpl.set(level, pos, promotion.kept());
		return set.apply(promotion.primary());
	}
}
