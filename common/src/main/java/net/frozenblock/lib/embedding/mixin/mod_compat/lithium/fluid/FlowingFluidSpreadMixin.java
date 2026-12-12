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

package net.frozenblock.lib.embedding.mixin.mod_compat.lithium.fluid;

import com.google.common.collect.Maps;
import java.util.Map;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// FIXME: please explain why the priority isn't default
@Mixin(value = FlowingFluid.class, priority = 900)
public abstract class FlowingFluidSpreadMixin {

	@Shadow
	protected abstract boolean canMaybePassThrough(
		BlockGetter level,
		BlockPos sourcePos,
		BlockState sourceState,
		Direction direction,
		BlockPos testPos,
		BlockState testState,
		FluidState testFluidState
	);

	@Shadow
	protected abstract FluidState getNewLiquid(ServerLevel level, BlockPos pos, BlockState state);

	@Shadow
	protected abstract int getSlopeDistance(LevelReader level, BlockPos pos, int pass, Direction from, BlockState state, FlowingFluid.SpreadContext context);

	@Shadow
	protected abstract int getSlopeFindDistance(LevelReader level);

	@Shadow
	private static boolean canHoldSpecificFluid(BlockGetter level, BlockPos pos, BlockState state, FluidState newFluid) {
		throw new AssertionError();
	}

	@Inject(method = "getSpread", at = @At("HEAD"), cancellable = true)
	private void frozenLib$spreadNearLoggedFluids(ServerLevel level, BlockPos pos, BlockState state, CallbackInfoReturnable<Map<Direction, FluidState>> info) {
		if (!EmbeddedFluidsImpl.loggedFluidsNear(level, pos, this.getSlopeFindDistance(level) + 2)) return;

		int lowest = 1000;
		final Map<Direction, FluidState> spread = Maps.newEnumMap(Direction.class);
		FlowingFluid.SpreadContext context = null;
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			final BlockPos testPos = pos.relative(direction);
			final BlockState testState = level.getBlockState(testPos);
			final FluidState testFluid = EmbeddedFluidsImpl.cellFluid(level, testPos, testState, testState.getFluidState(), pos);
			if (!this.canMaybePassThrough(level, pos, state, direction, testPos, testState, testFluid)) continue;

			final FluidState newFluid = this.getNewLiquid(level, testPos, testState);
			if (!canHoldSpecificFluid(level, testPos, testState, newFluid)) continue;

			if (context == null) context = FlowingFluid.class.cast(this).new SpreadContext(level, pos);
			final int distance = context.isHole(testPos) ? 0 : this.getSlopeDistance(level, testPos, 1, direction.getOpposite(), testState, context);
			if (distance < lowest) spread.clear();
			if (distance <= lowest) {
				if (testFluid.canBeReplacedWith(level, testPos, newFluid, direction)) spread.put(direction, newFluid);
				lowest = distance;
			}
		}

		info.setReturnValue(spread);
	}
}
