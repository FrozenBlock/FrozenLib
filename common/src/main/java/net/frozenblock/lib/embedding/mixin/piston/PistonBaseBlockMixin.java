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

package net.frozenblock.lib.embedding.mixin.piston;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.LoggedPistonMoves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {

	@WrapOperation(
		method = "moveBlocks",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"
		)
	)
	private boolean frozenLib$recordLoggedFluids(
		PistonStructureResolver resolver,
		Operation<Boolean> original,
		@Local(argsOnly = true) Level level,
		@Local(argsOnly = true) BlockPos pistonPos,
		@Local(argsOnly = true) Direction direction,
		@Local(argsOnly = true) boolean extending
	) {
		final boolean resolved = original.call(resolver);
		if (!resolved) return false;

		if (level.isClientSide()) {
			LoggedPistonMoves.beginShown(level, direction, extending, resolver);
		} else {
			LoggedPistonMoves.begin(level, pistonPos, direction, extending, resolver);
		}
		return true;
	}

	@ModifyReturnValue(method = "isPushable", at = @At("RETURN"))
	private static boolean frozenLib$keepImmovableContents(
		boolean original,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) Level level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return original && !(EmbedRulesImpl.mayHoldContent(state) && EmbeddedBlocksImpl.isImmovable(level, pos));
	}

	@Inject(method = "moveBlocks", at = @At("RETURN"))
	private void frozenLib$placeLoggedFluids(
		Level level,
		BlockPos pistonPos,
		Direction direction,
		boolean extending,
		CallbackInfoReturnable<Boolean> info
	) {
		if (level.isClientSide()) {
			LoggedPistonMoves.endShown(level, info.getReturnValueZ());
		} else {
			LoggedPistonMoves.end(level, info.getReturnValueZ());
		}
	}
}
