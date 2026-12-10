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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FireBlock.class)
public abstract class FireBlockMixin {

	@Shadow
	private int getBurnOdds(BlockState state) {
		throw new AssertionError();
	}

	@Shadow
	private int getIgniteOdds(BlockState state) {
		throw new AssertionError();
	}

	@WrapOperation(
		method = "checkBurnOut",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
			ordinal = 0
		)
	)
	private BlockState frozenLib$burningMember(
		Level level, BlockPos pos, Operation<BlockState> original,
		@Share("frozenLib$burning") LocalRef<Embed> burning
	) {
		final BlockState primary = original.call(level, pos);
		final Embed part = EmbeddedBlocksImpl.burning(level, pos, primary, this::getBurnOdds);
		burning.set(part);
		return part == null ? primary : part.state();
	}

	@WrapOperation(
		method = "checkBurnOut",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$catchPart(
		Level level, BlockPos pos, BlockState fire, Operation<Boolean> original,
		@Share("frozenLib$burning") LocalRef<Embed> burning
	) {
		final Embed part = burning.get();
		return part == null ? original.call(level, pos, fire) : EmbeddedBlocksImpl.burn(level, pos, part);
	}

	@WrapOperation(
		method = "checkBurnOut",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"
		)
	)
	private boolean frozenLib$burnPart(
		Level level, BlockPos pos, boolean movedByPiston, Operation<Boolean> original,
		@Share("frozenLib$burning") LocalRef<Embed> burning
	) {
		final Embed part = burning.get();
		return part == null ? original.call(level, pos, movedByPiston) : EmbeddedBlocksImpl.burn(level, pos, part);
	}

	@ModifyReturnValue(method = "isValidFireLocation", at = @At("RETURN"))
	private boolean frozenLib$besideBurnableParts(
		boolean original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return original || EmbeddedBlocksImpl.igniteOdds(level, pos, 0, this::getIgniteOdds) > 0;
	}

	@ModifyReturnValue(method = "getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"))
	private int frozenLib$igniteFromParts(
		int original,
		@Local(argsOnly = true) LevelReader level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return level.isEmptyBlock(pos) ? EmbeddedBlocksImpl.igniteOdds(level, pos, original, this::getIgniteOdds) : original;
	}
}
