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

package net.frozenblock.lib.embedding.mixin.fluid;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidReactions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {

	@WrapOperation(
		method = "shouldSpreadLiquid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$hardenEmbeddedFluid(Level level, BlockPos pos, BlockState result, Operation<Boolean> original) {
		final Boolean hardened = LoggedFluidReactions.hardenInto(level, pos, result);
		return hardened != null ? hardened : original.call(level, pos, result);
	}

	@WrapOperation(
		method = "shouldSpreadLiquid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/LiquidBlock;fizz(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)V"
		)
	)
	private void frozenLib$fizzOnlyWhenHardened(LiquidBlock block, LevelAccessor level, BlockPos pos, Operation<Void> original) {
		if (!LoggedFluidReactions.hardeningSkipsFizz()) original.call(block, level, pos);
	}

	@WrapOperation(
		method = "shouldSpreadLiquid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$fluidFacingThisTile(
		Level level, BlockPos pos, Operation<FluidState> original,
		@Local(argsOnly = true) BlockPos argPos
	) {
		return DividedFluids.seenFrom(level, pos, original.call(level, pos), argPos);
	}
}
