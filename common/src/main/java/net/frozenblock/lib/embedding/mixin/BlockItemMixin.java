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
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellSpace;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class BlockItemMixin {

	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void frozenLib$placeAsPart(BlockPlaceContext placeContext, CallbackInfoReturnable<InteractionResult> info) {
		final InteractionResult result = EmbeddedBlocksImpl.place(BlockItem.class.cast(this), placeContext);
		if (result != null) info.setReturnValue(result);
	}

	@ModifyReturnValue(method = "canPlace", at = @At("RETURN"))
	private boolean frozenLib$roomBesideParts(
		boolean original,
		@Local(argsOnly = true) BlockPlaceContext context,
		@Local(argsOnly = true) BlockState state
	) {
		if (!original) return false;
		return !CellSpace.blocksPlacement(context.getLevel(), context.getClickedPos(), state.getShape(context.getLevel(), context.getClickedPos()), context);
	}

	@ModifyExpressionValue(
		method = "place",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/BlockItem;getPlacementState(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$refuseIntrudedPlacement(
		@Nullable BlockState state,
		@Local(name = "updatedPlaceContext") BlockPlaceContext updatedPlaceContext
	) {
		if (state == null) return null;

		return CellSpace.blocksPlacement(
			updatedPlaceContext.getLevel(),
			updatedPlaceContext.getClickedPos(),
			state.getShape(updatedPlaceContext.getLevel(), updatedPlaceContext.getClickedPos()),
			updatedPlaceContext
		) ? null : state;
	}

	@ModifyReturnValue(method = "getPlacementState", at = @At("RETURN"))
	private BlockState frozenLib$refuseBlockedLinks(
		@Nullable BlockState state,
		@Local(argsOnly = true) BlockPlaceContext context
	) {
		return state == null ? null : EmbeddedBlocksImpl.refuseLinks(context.getLevel(), context.getClickedPos(), state);
	}

	@WrapOperation(
		method = "placeBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"
		)
	)
	private boolean frozenLib$keepFluidPlacedInto(Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
		final FluidState before = EmbeddedBlocksImpl.isFillerBlock(level.getBlockState(pos)) ? Fluids.EMPTY.defaultFluidState() : level.getFluidState(pos);
		final boolean placed = original.call(level, pos, state, flags);
		if (placed) EmbeddedFluidsImpl.keepFluid(level, pos, before, flags);
		return placed;
	}
}
