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
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidFlow;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidReactions;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// FIXME: please explain the increased priority
@Mixin(value = FlowingFluid.class, priority = 1100)
public abstract class FlowingFluidMixin {

	@Shadow
	protected abstract int getDropOff(LevelReader level);

	@ModifyExpressionValue(
		method = "spread",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$spreadBelow(
		FluidState own,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "belowPos") BlockPos belowPos,
		@Local(name = "belowState") BlockState belowState
	) {
		return EmbeddedFluidsImpl.cellFluid(level, belowPos, belowState, own, pos);
	}

	@ModifyExpressionValue(
		method = "getNewLiquid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;",
			ordinal = 0
		)
	)
	private FluidState frozenLib$newLiquidSide(
		FluidState own,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "relativePos") BlockPos relativePos,
		@Local(name = "blockState") BlockState blockState
	) {
		return EmbeddedFluidsImpl.cellFluid(level, relativePos, blockState, own, pos);
	}

	@ModifyExpressionValue(
		method = "getNewLiquid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;",
			ordinal = 1
		)
	)
	private FluidState frozenLib$newLiquidBelow(
		FluidState own,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "mutablePos") BlockPos.MutableBlockPos mutablePos,
		@Local(name = "belowState") BlockState belowState
	) {
		return EmbeddedFluidsImpl.cellFluid(level, mutablePos, belowState, own, pos);
	}

	@ModifyExpressionValue(
		method = "getNewLiquid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;",
			ordinal = 2
		)
	)
	private FluidState frozenLib$newLiquidAbove(
		FluidState own,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "abovePos") BlockPos abovePos,
		@Local(name = "aboveState") BlockState aboveState
	) {
		return EmbeddedFluidsImpl.cellFluid(level, abovePos, aboveState, own, pos);
	}

	@ModifyExpressionValue(
		method = "getSpread",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$spreadNeighbor(
		FluidState own,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "testPos") BlockPos testPos,
		@Local(name = "testState") BlockState testState
	) {
		return EmbeddedFluidsImpl.cellFluid(level, testPos, testState, own, pos);
	}

	@ModifyExpressionValue(
		method = "getSlopeDistance",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$slopeNeighbor(
		FluidState own,
		@Local(argsOnly = true) LevelReader level,
		@Local(argsOnly = true, ordinal = 0) BlockPos pos,
		@Local(name = "testPos") BlockPos testPos,
		@Local(name = "testState") BlockState testState
	) {
		return EmbeddedFluidsImpl.cellFluid(level, testPos, testState, own, pos);
	}

	@ModifyExpressionValue(
		method = "isWaterHole",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$holeBottom(
		FluidState own,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true, ordinal = 0) BlockPos topPos,
		@Local(argsOnly = true, ordinal = 1) BlockPos bottomPos,
		@Local(argsOnly = true, ordinal = 1) BlockState bottomState
	) {
		return EmbeddedFluidsImpl.cellFluid(level, bottomPos, bottomState, own, topPos);
	}

	@ModifyExpressionValue(
		method = "getNewLiquid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;canPassThroughWall(Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
			ordinal = 0
		)
	)
	private boolean frozenLib$canSideReach(
		boolean original,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(name = "direction") Direction direction,
		@Local(name = "relativePos") BlockPos relativePos,
		@Local(name = "blockState") BlockState blockState
	) {
		return this.frozenLib$canNeighborReach(original, direction, level, pos, state, relativePos, blockState);
	}

	@ModifyExpressionValue(
		method = "getNewLiquid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;canPassThroughWall(Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
			ordinal = 1
		)
	)
	private boolean frozenLib$canAboveReach(
		boolean original,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(name = "abovePos") BlockPos abovePos,
		@Local(name = "aboveState") BlockState aboveState
	) {
		return this.frozenLib$canNeighborReach(original, Direction.UP, level, pos, state, abovePos, aboveState);
	}

	@Unique
	private boolean frozenLib$canNeighborReach(
		boolean original,
		Direction direction,
		BlockGetter level,
		BlockPos pos,
		BlockState state,
		BlockPos neighborPos,
		BlockState neighborState
	) {
		final boolean passes = DividedFluids.passes(level, pos, state, neighborPos, neighborState);
		final boolean vanilla = original && passes;
		final Fluid fluid = Fluid.class.cast(this);
		if (!LoggedFluidFlow.involves(neighborState, state, fluid)) return vanilla;
		if (!passes) return false;

		if (direction.getAxis().isVertical()) {
			return LoggedFluidFlow.canPassFace(level, direction.getOpposite(), neighborPos, neighborState, pos, state, fluid, vanilla);
		}

		final FluidState neighborFluid = level.getFluidState(neighborPos);
		final int amount = neighborFluid.getAmount() - this.getDropOff((LevelReader) level);
		return LoggedFluidFlow.canFlowSideways(
			level, direction.getOpposite(), neighborPos, neighborState, pos, state, fluid, neighborFluid.getHeight(level, neighborPos), amount / 9.0F, vanilla
		);
	}

	@ModifyExpressionValue(
		method = "canMaybePassThrough",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;canPassThroughWall(Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$canSpreadReach(
		boolean original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true, ordinal = 0) BlockPos sourcePos,
		@Local(argsOnly = true, ordinal = 0) BlockState sourceState,
		@Local(argsOnly = true) Direction direction,
		@Local(argsOnly = true, ordinal = 1) BlockPos targetPos,
		@Local(argsOnly = true, ordinal = 1) BlockState targetState
	) {
		final boolean passes = DividedFluids.passes(level, sourcePos, sourceState, targetPos, targetState);
		final boolean vanilla = original && passes;
		final Fluid fluid = Fluid.class.cast(this);
		if (!LoggedFluidFlow.involves(sourceState, targetState, fluid)) return vanilla;
		if (!passes) return false;
		final FluidState sourceFluid = level.getFluidState(sourcePos);
		if (direction.getAxis().isVertical() || !sourceFluid.is(fluid)) {
			return LoggedFluidFlow.canPassFace(level, direction, sourcePos, sourceState, targetPos, targetState, fluid, vanilla);
		}

		final int amount = sourceFluid.isFalling() ? 7 : sourceFluid.getAmount() - this.getDropOff((LevelReader) level);
		return LoggedFluidFlow.canFlowSideways(
			level, direction, sourcePos, sourceState, targetPos, targetState, fluid, sourceFluid.getHeight(level, sourcePos), amount / 9.0F, vanilla
		);
	}

	@ModifyExpressionValue(
		method = "isWaterHole",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;canPassThroughWall(Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$canFallInto(
		boolean original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true, ordinal = 0) BlockPos topPos,
		@Local(argsOnly = true, ordinal = 0) BlockState topState,
		@Local(argsOnly = true, ordinal = 1) BlockPos bottomPos,
		@Local(argsOnly = true, ordinal = 1) BlockState bottomState
	) {
		final boolean passes = DividedFluids.passes(level, topPos, topState, bottomPos, bottomState);
		return passes && LoggedFluidFlow.canPassFace(level, Direction.DOWN, topPos, topState, bottomPos, bottomState, Fluid.class.cast(this), original);
	}

	@ModifyReturnValue(method = "canHoldAnyFluid", at = @At("RETURN"))
	private static boolean frozenLib$canHoldLoggable(boolean original, @Local(argsOnly = true) BlockState state) {
		return original || LoggedFluidRules.isLoggable(state);
	}

	@ModifyExpressionValue(
		method = "spread",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;canHoldSpecificFluid(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)Z"
		)
	)
	private boolean frozenLib$fallIntoHeldWater(
		boolean original,
		@Local(argsOnly = true) ServerLevel level,
		@Local(name = "belowPos") BlockPos belowPos,
		@Local(name = "belowState") BlockState belowState,
		@Local(name = "newBelowFluid") FluidState newBelowFluid
	) {
		return original || LoggedFluidReactions.quenchesHeld(level, belowPos, belowState, newBelowFluid.getType());
	}

	@ModifyReturnValue(method = "canHoldSpecificFluid", at = @At("RETURN"))
	private static boolean frozenLib$canHoldLogged(
		boolean original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) FluidState fluid
	) {
		final boolean loggable = LoggedFluidRules.canLog(state, fluid);
		final boolean blocksMotion = state.isSolid() && !state.is(Blocks.COBWEB) && !state.is(Blocks.BAMBOO_SAPLING);
		final boolean holds = state.getBlock() instanceof LiquidBlockContainer || !blocksMotion
			? original || loggable
			: loggable || !level.getFluidState(pos).isEmpty();
		return holds && !EmbeddedBlocksImpl.refusesFluid(level, pos, state, fluid);
	}

	@Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
	private void frozenLib$spreadIntoLoggable(
		LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState target, CallbackInfo info
	) {
		if (EmbeddedFluidsImpl.spreadInto(level, pos, state, direction, target)) info.cancel();
	}

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void frozenLib$reactLoggedFluid(ServerLevel level, BlockPos pos, BlockState blockState, FluidState fluidState, CallbackInfo info) {
		if (DividedFluids.tick(level, pos, blockState, fluidState.getType())) {
			info.cancel();
			return;
		}

		if (DividedFluids.ticking(pos)) return;
		if (EmbeddedFluidsImpl.hasLoggedFluid(level, pos) && LoggedFluidReactions.react(level, pos, fluidState)) info.cancel();
	}

	@WrapOperation(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$updateLoggedFluid(ServerLevel level, BlockPos pos, BlockState state, Operation<Boolean> original) {
		if (!EmbeddedFluidsImpl.hasLoggedFluid(level, pos)) return original.call(level, pos, state);
		return EmbeddedFluidsImpl.flow(level, pos, state.getFluidState(), Block.UPDATE_ALL);
	}

	@WrapWithCondition(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;spread(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V"
		)
	)
	private boolean frozenLib$spreadWhileHeld(FlowingFluid fluid, ServerLevel level, BlockPos pos, BlockState state, FluidState fluidState) {
		return fluidState.isEmpty() || level.getBlockState(pos).getBlock() instanceof LiquidBlock || !level.getFluidState(pos).isEmpty();
	}

	@ModifyArg(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FlowingFluid;spread(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V"
		),
		index = 2
	)
	private BlockState frozenLib$spreadFromLoggingBlock(
		BlockState state,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) BlockPos pos
	) {
		final BlockState actual = level.getBlockState(pos);
		return actual.getBlock() instanceof LiquidBlock ? state : actual;
	}
}
