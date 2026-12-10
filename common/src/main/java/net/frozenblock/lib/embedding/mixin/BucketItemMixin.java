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
import net.frozenblock.lib.embedding.api.EmbeddedFluids;
import net.frozenblock.lib.embedding.impl.CellSpace;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.LoggedFluidStorage;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BucketItem.class)
public abstract class BucketItemMixin {

	@Shadow
	@Final
	protected Fluid content;

	@Shadow
	protected abstract void playEmptySound(@Nullable LivingEntity user, LevelAccessor level, BlockPos pos);

	@ModifyVariable(method = "use", at = @At("STORE"), ordinal = 0)
	private BlockPos frozenLib$clickBeyondTile(
		BlockPos pos,
		@Local(argsOnly = true) Level level,
		@Local(name = "hitResult") BlockHitResult hit
	) {
		if (this.content == Fluids.EMPTY) return pos;
		final BlockPos beyond = EmbeddedBlocksImpl.beyondClicked(level, pos, hit.getDirection(), hit.getLocation());
		return beyond == null ? pos : beyond;
	}

	@ModifyVariable(method = "use", at = @At("STORE"), ordinal = 2)
	private BlockPos frozenLib$placeIntoLoggable(
		BlockPos placePos,
		@Local(argsOnly = true) Player player,
		@Local(ordinal = 0) BlockPos pos,
		@Local(ordinal = 1) BlockPos inFront,
		@Local BlockState clicked
	) {
		if (!(this.content instanceof FlowingFluid flowing)) return placePos;
		if (EmbeddedFluidsImpl.holdsOtherFluid(player.level(), pos, flowing)) return inFront;
		final FluidState source = flowing.getSource();
		return EmbeddedFluids.canLog(clicked, source) && !EmbeddedBlocksImpl.refusesFluid(player.level(), pos, clicked, source) ? pos : placePos;
	}

	@Inject(
		method = "emptyContents(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;)Z",
		at = @At("HEAD"),
		cancellable = true
	)
	private void frozenLib$emptyIntoLoggable(
		@Nullable LivingEntity user,
		Level level,
		BlockPos pos,
		@Nullable BlockHitResult hitResult,
		CallbackInfoReturnable<Boolean> info
	) {
		if (this.content instanceof FlowingFluid && CellSpace.reachingRefuses(level, pos, this.content.defaultFluidState())) {
			info.setReturnValue(false);
		} else if (this.frozenLib$emptyIntoLoggable(user, level, pos)) {
			info.setReturnValue(true);
		}
	}

	@Inject(
		method = "emptyContents(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void frozenLib$emptyIntoLoggable(
		@Nullable LivingEntity user,
		Level level,
		BlockPos pos,
		@Nullable BlockHitResult hitResult,
		@Nullable ItemStack containerItem,
		CallbackInfoReturnable<Boolean> info
	) {
		if (this.content instanceof FlowingFluid && CellSpace.reachingRefuses(level, pos, this.content.defaultFluidState())) {
			info.setReturnValue(false);
		} else if (this.frozenLib$emptyIntoLoggable(user, level, pos)) {
			info.setReturnValue(true);
		}
	}

	@Inject(
		method = "use",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
			ordinal = 1
		),
		cancellable = true
	)
	private void frozenLib$pickUpLoggedFluid(
		Level level,
		Player player,
		InteractionHand hand,
		CallbackInfoReturnable<InteractionResult> info,
		@Local(name = "itemStack") ItemStack itemStack,
		@Local(name = "pos") BlockPos pos
	) {
		final FluidState logged = EmbeddedFluids.getLogged(level, pos);
		if (!logged.isSource()) return;

		final ItemStack taken = new ItemStack(level.registryAccess().getOrThrow(logged.getType().getBucket()));
		if (taken.isEmpty() || !EmbeddedFluids.setLogged(level, pos, LoggedFluidStorage.empty(), Block.UPDATE_ALL_IMMEDIATE)) return;

		player.awardStat(Stats.ITEM_USED.get(BucketItem.class.cast(this)));
		logged.getType().getPickupSound().ifPresent(sound -> player.playSound(sound, 1.0F, 1.0F));
		level.gameEvent(player, GameEvent.FLUID_PICKUP, pos);
		final ItemStack result = ItemUtils.createFilledResult(itemStack, player, taken);
		if (player instanceof ServerPlayer serverPlayer) CriteriaTriggers.FILLED_BUCKET.trigger(serverPlayer, taken);
		info.setReturnValue(InteractionResult.SUCCESS.heldItemTransformedTo(result));
	}

	@WrapOperation(
		method = {
			"emptyContents(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;)Z",
			"emptyContents(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/LiquidBlockContainer;canPlaceLiquid(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)Z"
		)
	)
	private boolean frozenLib$keepPartsDry(
		LiquidBlockContainer container,
		@Nullable LivingEntity user,
		BlockGetter level,
		BlockPos pos,
		BlockState state,
		FluidState fluid,
		Operation<Boolean> original
	) {
		return !EmbeddedBlocksImpl.refusesFluid(level, pos, state, fluid)
			&& !EmbeddedFluidsImpl.holdsOtherFluid(level, pos, fluid.getType())
			&& original.call(container, user, level, pos, state, fluid);
	}

	@Unique
	private boolean frozenLib$emptyIntoLoggable(@Nullable LivingEntity user, Level level, BlockPos pos) {
		if (!(this.content instanceof FlowingFluid flowing)) return false;

		final BlockState state = level.getBlockState(pos);
		final FluidState source = flowing.getSource();
		if (EmbeddedFluidsImpl.holdsOtherFluid(level, pos, flowing)) return false;
		if (!EmbeddedFluids.canLog(state, source) || EmbeddedBlocksImpl.refusesFluid(level, pos, state, source)) return false;
		if (state.getBlock() instanceof LiquidBlockContainer container && container.canPlaceLiquid(user, level, pos, state, source)) return false;
		if (this.content.builtInRegistryHolder().is(FluidTags.WATER) && level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos)) return false;
		if (!EmbeddedFluids.setLogged(level, pos, source, Block.UPDATE_ALL_IMMEDIATE)) return false;

		this.playEmptySound(user, level, pos);
		return true;
	}
}
