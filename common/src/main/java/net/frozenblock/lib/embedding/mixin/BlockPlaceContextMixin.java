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
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.EmptyTile;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockPlaceContext.class)
public abstract class BlockPlaceContextMixin {

	@WrapOperation(
		method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/BlockHitResult;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;canBeReplaced(Lnet/minecraft/world/item/context/BlockPlaceContext;)Z"
		)
	)
	private boolean frozenLib$clickedMembersReplaceable(
		BlockState state,
		BlockPlaceContext context,
		Operation<Boolean> original,
		@Local(argsOnly = true) Level level,
		@Local(argsOnly = true) BlockHitResult hit
	) {
		return EmbeddedBlocksImpl.joinsMix(level, hit.getBlockPos(), state, context)
			|| original.call(state, context) && EmbeddedBlocksImpl.membersReplaceable(level, hit.getBlockPos(), context);
	}

	@WrapOperation(
		method = "canPlace",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;canBeReplaced(Lnet/minecraft/world/item/context/BlockPlaceContext;)Z"
		)
	)
	private boolean frozenLib$targetMembersReplaceable(BlockState state, BlockPlaceContext context, Operation<Boolean> original) {
		if (EmptyTile.is(state)) return original.call(state, context);

		return EmbeddedBlocksImpl.joinsMix(context.getLevel(), context.getClickedPos(), state, context)
			|| EmbeddedBlocksImpl.placesIntoFiller(context, state)
			|| original.call(state, context) && EmbeddedBlocksImpl.membersReplaceable(context.getLevel(), context.getClickedPos(), context);
	}
}
