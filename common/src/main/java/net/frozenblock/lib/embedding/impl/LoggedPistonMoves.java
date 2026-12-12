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

package net.frozenblock.lib.embedding.impl;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidRules;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class LoggedPistonMoves {
	private static final Deque<Move> MOVES = new ArrayDeque<>();
	private static final Deque<Map<BlockPos, EmbeddedBlocksImpl.Contents>> SHOWN = new ArrayDeque<>();

	public static void beginShown(Level level, Direction direction, boolean extending, PistonStructureResolver resolver) {
		final Direction pushDirection = extending ? direction : direction.getOpposite();
		final Map<BlockPos, EmbeddedBlocksImpl.Contents> shown = new HashMap<>();
		for (BlockPos pos : resolver.getToPush()) {
			final EmbeddedBlocksImpl.Contents contents = EmbeddedBlocksImpl.peekMoving(level, pos);
			if (!contents.isEmpty()) shown.put(pos.relative(pushDirection).immutable(), contents);
		}
		SHOWN.push(shown);
	}

	public static void endShown(Level level, boolean moved) {
		final Map<BlockPos, EmbeddedBlocksImpl.Contents> shown = SHOWN.poll();
		if (shown == null || !moved) return;

		for (Map.Entry<BlockPos, EmbeddedBlocksImpl.Contents> entry : shown.entrySet()) {
			if (level.getBlockEntity(entry.getKey()) instanceof MovingCellContents moving) moving.frozenLib$setContents(entry.getValue());
		}
	}

	public static void begin(Level level, BlockPos pistonPos, Direction direction, boolean extending, PistonStructureResolver resolver) {
		final Direction pushDirection = extending ? direction : direction.getOpposite();
		final Map<BlockPos, FluidState> fluids = new HashMap<>();
		final Map<BlockPos, BlockState> arriving = new HashMap<>();
		final Map<BlockPos, EmbeddedBlocksImpl.Contents> contents = new HashMap<>();

		for (BlockPos pos : resolver.getToPush()) {
			record(level, pos, fluids);
			final BlockPos destination = pos.relative(pushDirection);
			arriving.put(destination, level.getBlockState(pos));
			record(level, destination, fluids);
			final EmbeddedBlocksImpl.Contents moving = EmbeddedBlocksImpl.takeMoving(level, pos);
			if (!moving.isEmpty()) contents.put(destination.immutable(), moving);
		}

		for (BlockPos pos : resolver.getToDestroy()) {
			record(level, pos, fluids);
			EmbeddedBlocksImpl.dropMoving(level, pos);
		}

		if (extending) {
			final BlockPos armPos = pistonPos.relative(direction);
			arriving.put(armPos, Blocks.PISTON_HEAD.defaultBlockState());
			record(level, armPos, fluids);
		}

		MOVES.push(new Move(fluids, arriving, contents));
	}

	public static void end(Level level, boolean moved) {
		final Move move = MOVES.poll();
		if (move == null || !moved) return;

		for (Map.Entry<BlockPos, EmbeddedBlocksImpl.Contents> entry : move.contents().entrySet()) {
			if (level.getBlockEntity(entry.getKey()) instanceof MovingCellContents moving) {
				moving.frozenLib$setContents(entry.getValue());
			} else {
				EmbeddedBlocksImpl.placeMoved(level, entry.getKey(), entry.getValue());
			}
		}

		for (Map.Entry<BlockPos, FluidState> entry : move.fluids().entrySet()) {
			final BlockPos pos = entry.getKey();
			final FluidState fluid = entry.getValue();
			final BlockState current = level.getBlockState(pos);
			if (current.is(Blocks.MOVING_PISTON)) {
				final BlockState arrivingState = move.arriving().get(pos);
				final boolean keeps = arrivingState != null && LoggedFluidRules.canLog(arrivingState, fluid);
				EmbeddedFluidsImpl.hold(level, pos, keeps ? fluid : LoggedFluidStorage.getEmptyState(), Block.UPDATE_ALL);
			} else if (current.isAir()) {
				level.setBlock(pos, fluid.createLegacyBlock(), Block.UPDATE_ALL);
			}
		}
	}

	private static void record(Level level, BlockPos pos, Map<BlockPos, FluidState> fluids) {
		if (fluids.containsKey(pos)) return;

		final BlockState state = level.getBlockState(pos);
		final FluidState fluid;
		if (state.getBlock() instanceof LiquidBlock) {
			fluid = state.getFluidState();
		} else if (state.getFluidState().isEmpty()) {
			fluid = level.getFluidState(pos);
		} else {
			return;
		}

		if (!fluid.isEmpty()) fluids.put(pos.immutable(), fluid);
	}

	private record Move(Map<BlockPos, FluidState> fluids, Map<BlockPos, BlockState> arriving, Map<BlockPos, EmbeddedBlocksImpl.Contents> contents) {}
}
