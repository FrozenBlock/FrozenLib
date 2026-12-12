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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidReactions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LavaFluid.class)
public abstract class LavaFluidMixin {

	@ModifyExpressionValue(
		method = "spreadTo",
		at = @At(
			value = "CONSTANT",
			args = "classValue=net/minecraft/world/level/block/LiquidBlock"
		)
	)
	private boolean frozenLib$quenchEmbeddedWater(
		boolean original,
		@Local(argsOnly = true) LevelAccessor level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return original || LoggedFluidReactions.quenches(level, pos);
	}

	@WrapOperation(
		method = "spreadTo",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/LevelAccessor;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$encaseInStone(LevelAccessor level, BlockPos pos, BlockState stone, Operation<Boolean> original) {
		if (!LoggedFluidReactions.quenches(level, pos)) return original.call(level, pos, stone);
		return LoggedFluidReactions.quench(level, pos, stone);
	}

	@WrapOperation(
		method = "randomTick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/core/BlockPos;offset(III)Lnet/minecraft/core/BlockPos;"
		)
	)
	private BlockPos frozenLib$igniteOnLavaSide(
		BlockPos from,
		int x,
		int y,
		int z,
		Operation<BlockPos> original,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) FluidState fluid
	) {
		if (!from.equals(pos)) return original.call(from, x, y, z);

		final int[] step = DividedFluids.stepFrom(level, pos, fluid.getType(), x, z);
		return original.call(from, step[0], y, step[1]);
	}
}
