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

package net.frozenblock.lib.embedding.impl.fluid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.mixin.fluid.FlowingFluidAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Fluid in tiles split by a dividing block such as a pane or wall, where each side holds its own flowing fluid.
 */
@ApiStatus.Internal
@UtilityClass
public final class DividedFluids {
	private static final AtomicInteger TICKING = new AtomicInteger();
	private static final EmbedThreadLocal<Current> CURRENT = EmbedThreadLocal.create();
	private static final AtomicInteger FACING = new AtomicInteger();
	private static final EmbedThreadLocal<BlockPos> FACING_FROM = EmbedThreadLocal.create();
	private static final BitSet ALL_CELLS = full();

	private static @Nullable Current tryGetCurrent() {
		return TICKING.getPlain() == 0 ? null : CURRENT.get();
	}

	public static boolean facingFrom(BlockPos from, BooleanSupplier test) {
		final BlockPos outer = FACING_FROM.get();
		FACING_FROM.set(from.immutable());
		FACING.incrementAndGet();
		try {
			return test.getAsBoolean();
		} finally {
			FACING.decrementAndGet();
			FACING_FROM.set(outer);
		}
	}

	public static FluidState facing(BlockGetter level, BlockPos queried, FluidState fluid) {
		if (FACING.getPlain() == 0) return fluid;

		final BlockPos from = FACING_FROM.get();
		return from == null ? fluid : seenFrom(level, queried, fluid, from);
	}

	private static BitSet full() {
		final BitSet cells = new BitSet(FluidSides.GRID * FluidSides.GRID);
		cells.set(0, FluidSides.GRID * FluidSides.GRID);
		return cells;
	}

	public static @Nullable FluidState[] sides(BlockGetter level, BlockPos pos) {
		final ChunkAccess chunk = EmbeddedBlocksImpl.chunk(level, pos);
		if (chunk == null) return null;

		return LoggedFluidStorage.of(chunk, pos.getY()).frozenLib$getSides(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	public static FluidState seenFrom(BlockGetter level, BlockPos queried, FluidState fluid, BlockPos from) {
		final Current current = tryGetCurrent();
		if (current != null && current.pos().equals(from) && !queried.equals(from)) {
			final Direction toward = direction(from, queried);
			if (toward != null && toward.getAxis().isHorizontal() && current.sides().contact(current.side(), toward) == 0) return LoggedFluidStorage.getEmptyState();
		}

		return facing(level, queried, fluid, from);
	}

	/**
	 * Limits a flow step out of a divided tile to directions its fluid's sides reach.
	 *
	 * @return the step as {dx, dz}
	 */
	public static int[] stepFrom(BlockGetter level, BlockPos pos, Fluid fluid, int dx, int dz) {
		if (dx == 0 && dz == 0) return new int[]{0, 0};
		final FluidState[] sides = sides(level, pos);
		if (sides == null) return new int[]{dx, dz};
		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(pos));
		if (geometry == null || geometry.count() != sides.length) return new int[]{dx, dz};

		boolean alongX = dx == 0;
		boolean alongZ = dz == 0;
		boolean corner = false;
		final Direction x = dx > 0 ? Direction.EAST : Direction.WEST;
		final Direction z = dz > 0 ? Direction.SOUTH : Direction.NORTH;
		for (int side = 0; side < sides.length; side++) {
			if (!sides[side].is(fluid)) continue;

			if (dx != 0 && geometry.contact(side, x) != 0) alongX = true;
			if (dz != 0 && geometry.contact(side, z) != 0) alongZ = true;
			if (dx != 0 && dz != 0 && geometry.covers(side, FluidSides.cornerCell(dx > 0, dz > 0))) corner = true;
		}

		if (dx != 0 && dz != 0 && corner) return new int[]{dx, dz};
		if (dx != 0 && dz != 0 && alongX && alongZ) return new int[]{dx, 0};
		return new int[]{alongX ? dx : 0, alongZ ? dz : 0};
	}

	public static boolean ticking(BlockPos pos) {
		final Current current = tryGetCurrent();
		return current != null && current.pos().equals(pos);
	}

	public static FluidState strongest(FluidState first, FluidState second) {
		if (first.isEmpty()) return second;
		if (second.isEmpty()) return first;
		if (second.isSource() != first.isSource()) return second.isSource() ? second : first;
		return second.getAmount() > first.getAmount() ? second : first;
	}

	public static FluidState strongest(FluidState[] sides) {
		FluidState strongest = LoggedFluidStorage.getEmptyState();
		for (FluidState side : sides) strongest = strongest(strongest, side);
		return strongest;
	}

	public static FluidState facing(BlockGetter level, BlockPos pos, FluidState fluid, @Nullable BlockPos from) {
		if (fluid.isEmpty()) return fluid;

		final Current current = tryGetCurrent();
		if (current != null && current.pos().equals(pos)) {
			final FluidState[] sides = sides(level, pos);
			final FluidState own = sides == null || current.side() >= sides.length ? LoggedFluidStorage.getEmptyState() : sides[current.side()];
			if (from == null || from.equals(pos)) return own;

			final Direction toward = direction(pos, from);
			return toward == null || reaches(current.sides(), current.side(), toward, null, -1) ? own : LoggedFluidStorage.getEmptyState();
		}
		if (from == null) return fluid;

		final FluidState[] sides = sides(level, pos);
		if (sides == null) return fluid;

		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(pos));
		if (geometry == null || geometry.count() != sides.length) return fluid;

		final Direction toward = direction(pos, from);
		if (toward == null) return fluid;

		final FluidSides.Sides asking = current != null && current.pos().equals(from)
			? current.sides()
			: null;
		final int askingSide = asking == null ? -1 : current.side();
		FluidState strongest = LoggedFluidStorage.getEmptyState();
		for (int side = 0; side < sides.length; side++) {
			if (reaches(geometry, side, toward, asking, askingSide)) strongest = strongest(strongest, sides[side]);
		}

		return strongest;
	}

	public static boolean passes(BlockGetter level, BlockPos from, BlockPos to) {
		return passes(level, from, level.getBlockState(from), to, level.getBlockState(to));
	}

	public static boolean passes(BlockGetter level, BlockPos from, BlockState fromState, BlockPos to, BlockState toState) {
		if (!EmbedRulesImpl.dividesFluids(fromState) && !EmbedRulesImpl.dividesFluids(toState)) return true;
		final Direction direction = direction(from, to);
		if (direction == null) return true;

		final Current current = tryGetCurrent();
		final FluidSides.Sides fromSides = current != null && current.pos().equals(from) ? current.sides() : FluidSides.of(fromState);
		final FluidSides.Sides toSides = current != null && current.pos().equals(to) ? current.sides() : FluidSides.of(toState);
		if (fromSides == null && toSides == null) return true;

		final int fromSide = current != null && current.pos().equals(from) ? current.side() : -1;
		final int toSide = current != null && current.pos().equals(to) ? current.side() : -1;
		if (direction.getAxis().isVertical()) return cells(fromSides, fromSide).intersects(cells(toSides, toSide));

		return (contact(fromSides, fromSide, direction) & contact(toSides, toSide, direction.getOpposite())) != 0;
	}

	private static boolean reaches(FluidSides.Sides geometry, int side, Direction toward, @Nullable FluidSides.Sides asking, int askingSide) {
		if (toward.getAxis().isVertical()) return geometry.overlaps(side, cells(asking, askingSide));
		return (geometry.contact(side, toward) & contact(asking, askingSide, toward.getOpposite())) != 0;
	}

	private static int contact(@Nullable FluidSides.Sides sides, int side, Direction direction) {
		if (sides == null) return FluidSides.FULL_EDGE;
		if (side >= 0) return sides.contact(side, direction);

		int contact = 0;
		for (int i = 0; i < sides.count(); i++) contact |= sides.contact(i, direction);
		return contact;
	}

	private static BitSet cells(@Nullable FluidSides.Sides sides, int side) {
		if (sides == null) return ALL_CELLS;
		if (side >= 0) return sides.cells()[side];
		final BitSet cells = new BitSet(FluidSides.GRID * FluidSides.GRID);
		for (BitSet own : sides.cells()) cells.or(own);
		return cells;
	}

	private static @Nullable Direction direction(BlockPos from, BlockPos to) {
		final int dx = to.getX() - from.getX();
		final int dy = to.getY() - from.getY();
		final int dz = to.getZ() - from.getZ();
		if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) return null;

		if (dx != 0) return dx > 0 ? Direction.EAST : Direction.WEST;
		if (dy != 0) return dy > 0 ? Direction.UP : Direction.DOWN;
		return dz > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	/**
	 * Sets the fluid of the side now ticking.
	 *
	 * @return null when no side of this tile is ticking
	 */
	public static @Nullable Boolean setTicking(LevelAccessor level, BlockPos pos, FluidState fluid, @Block.UpdateFlags int flags) {
		final Current current = tryGetCurrent();
		if (current == null || !current.pos().equals(pos)) return null;

		return set(level, pos, current.sides(), side -> side == current.side(), flowing(level, fluid), flags);
	}

	public static FluidState flowing(LevelReader level, FluidState fluid) {
		if (!fluid.isSource() || !(fluid.getType() instanceof FlowingFluid flowing)) return fluid;
		final int amount = Math.max(1, FluidState.AMOUNT_FULL - ((FlowingFluidAccessor) flowing).frozenLib$getDropOff(level));
		return flowing.getFlowing(amount);
	}

	public static boolean fill(LevelAccessor level, BlockPos pos, FluidSides.Sides geometry, FluidState fluid, @Block.UpdateFlags int flags) {
		return set(level, pos, geometry, side -> true, flowing(level, fluid), flags);
	}

	public static boolean spreadInto(LevelAccessor level, BlockPos pos, FluidSides.Sides geometry, Direction direction, FluidState fluid) {
		final BlockPos from = pos.relative(direction.getOpposite());
		final Current current = tryGetCurrent();
		final FluidSides.Sides asking = current != null && current.pos().equals(from) ? current.sides() : FluidSides.of(level.getBlockState(from));
		final int askingSide = current != null && current.pos().equals(from) ? current.side() : -1;
		final Direction face = direction.getOpposite();
		final FluidState[] sides = sides(level, pos);

		return set(
			level,
			pos,
			geometry,
			side -> reaches(geometry, side, face, asking, askingSide)
				&& (sides == null || side >= sides.length || sides[side].isEmpty()
				|| sides[side].is(fluid.getType()) && sides[side].getAmount() < fluid.getAmount()),
			flowing(level, fluid),
			Block.UPDATE_ALL
		);
	}

	private static boolean set(
		LevelAccessor level,
		BlockPos pos,
		FluidSides.Sides geometry,
		IntPredicate chosen,
		FluidState fluid,
		@Block.UpdateFlags int flags
	) {
		final FluidState[] previous = sides(level, pos);
		final FluidState[] sides = previous != null && previous.length == geometry.count() ? previous.clone() : empty(geometry.count());
		boolean changed = false;
		for (int side = 0; side < sides.length; side++) {
			if (!chosen.test(side) || sides[side] == fluid) continue;

			sides[side] = fluid;
			changed = true;
		}

		if (!changed) return false;

		return EmbeddedFluidsImpl.storeSides(level, pos, sides, flags);
	}

	private static FluidState[] empty(int count) {
		final FluidState[] sides = new FluidState[count];

		Arrays.fill(sides, LoggedFluidStorage.getEmptyState());
		return sides;
	}

	public static FluidState touching(BlockGetter level, BlockPos pos, FluidState fluid, @Nullable AABB box) {
		if (box == null) return fluid;
		if (fluid.isEmpty()) return EmbeddedBlocksImpl.getFillerFluid(level, pos);

		final FluidState[] sides = sides(level, pos);
		if (sides == null) return fluid;

		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(pos));
		if (geometry == null || geometry.count() != sides.length) return fluid;

		final int fromX = cell(box.minX - pos.getX());
		final int toX = cell(box.maxX - pos.getX() - 1.0E-7D);
		final int fromZ = cell(box.minZ - pos.getZ());
		final int toZ = cell(box.maxZ - pos.getZ() - 1.0E-7D);
		FluidState strongest = LoggedFluidStorage.getEmptyState();
		for (int side = 0; side < sides.length; side++) {
			if (sides[side].isEmpty()) continue;

			search: {
				for (int x = fromX; x <= toX; x++) {
					for (int z = fromZ; z <= toZ; z++) {
						if (geometry.covers(side, x + z * FluidSides.GRID)) {
							strongest = strongest(strongest, sides[side]);
							break search;
						}
					}
				}
			}
		}

		return strongest;
	}

	public static FluidState at(BlockGetter level, BlockPos pos, FluidState fluid, double x, double z) {
		if (fluid.isEmpty()) return EmbeddedBlocksImpl.getFillerFluid(level, pos);

		final FluidState[] sides = sides(level, pos);
		if (sides == null) return fluid;

		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(pos));
		if (geometry == null || geometry.count() != sides.length) return fluid;

		return sides[geometry.at(x - pos.getX(), z - pos.getZ())];
	}

	public static boolean eyeInside(BlockGetter level, BlockPos pos, FluidState fluid, double eyeX, double eyeY, double eyeZ) {
		final FluidState[] sides = sides(level, pos);
		if (sides == null) return true;

		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(pos));
		if (geometry == null || geometry.count() != sides.length) return true;

		final FluidState own = sides[geometry.at(eyeX - pos.getX(), eyeZ - pos.getZ())];
		return own.is(fluid.getType()) && eyeY <= pos.getY() + own.getHeight(level, pos);
	}

	/**
	 * @return the strongest fluid among the sides of a divided tile that a moving entity runs into, or null when the tile is not divided
	 */
	public static @Nullable FluidState collided(BlockGetter level, BlockPos pos, Entity entity, Vec3 from, Vec3 to) {
		final FluidState[] sides = sides(level, pos);
		if (sides == null) return null;

		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(pos));
		if (geometry == null || geometry.count() != sides.length) return null;

		FluidState strongest = LoggedFluidStorage.getEmptyState();
		for (int side = 0; side < sides.length; side++) {
			final FluidState fluid = sides[side];
			if (fluid.isEmpty()) continue;

			final double top = pos.getY() + fluid.getHeight(level, pos);
			final List<AABB> boxes = new ArrayList<>();
			for (float[] rect : geometry.rects().get(side)) {
				boxes.add(
					new AABB(
						pos.getX() + (double) rect[0],
						pos.getY(),
						pos.getZ() + (double) rect[1],
						pos.getX() + (double) rect[2],
						top,
						pos.getZ() + (double) rect[3])
				);
			}
			if (entity.collidedWithShapeMovingFrom(from, to, boxes)) strongest = strongest(strongest, fluid);
		}

		return strongest;
	}

	private static int cell(double coordinate) {
		return Math.clamp((int) Math.floor(coordinate * FluidSides.GRID), 0, FluidSides.GRID - 1);
	}

	public static @Nullable VoxelShape clipShape(BlockGetter level, BlockPos pos, ClipContext.Fluid picks) {
		final FluidState[] sides = sides(level, pos);
		if (sides == null) return null;

		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(pos));
		if (geometry == null || geometry.count() != sides.length) return null;

		VoxelShape shape = Shapes.empty();
		for (int side = 0; side < sides.length; side++) {
			final FluidState fluid = sides[side];
			if (fluid.isEmpty() || !picks.canPick(fluid)) continue;

			final double height = fluid.getHeight(level, pos);
			for (float[] rect : geometry.rects().get(side)) shape = Shapes.or(shape, Shapes.box(rect[0], 0D, rect[1], rect[2], height, rect[3]));
		}

		return shape;
	}

	public static boolean setSide(LevelAccessor level, BlockPos pos, FluidSides.Sides geometry, int side, FluidState fluid, @Block.UpdateFlags int flags) {
		return set(level, pos, geometry, index -> index == side, flowing(level, fluid), flags);
	}

	/**
	 * Runs vanilla's fluid tick for each side holding {@code ticked}.
	 *
	 * @return whether the tile is divided, in which case vanilla's own tick is skipped
	 */
	public static boolean tick(ServerLevel level, BlockPos pos, BlockState state, Fluid ticked) {
		if (ticking(pos)) return false;

		final FluidSides.Sides geometry = FluidSides.of(state);
		if (geometry == null) return false;

		final FluidState[] initial = sides(level, pos);
		if (initial == null || initial.length != geometry.count()) return false;

		final BlockPos at = pos.immutable();
		for (int side = 0; side < geometry.count(); side++) {
			final FluidState[] sides = sides(level, at);
			if (sides == null || sides.length != geometry.count()) break;

			final FluidState fluid = sides[side];
			if (fluid.isEmpty() || fluid.getType() != ticked || !(fluid.getType() instanceof FlowingFluid)) continue;

			final Current outer = tryGetCurrent();
			CURRENT.set(new Current(at, side, geometry));
			TICKING.incrementAndGet();
			try {
				fluid.tick(level, at, level.getBlockState(at));
			} finally {
				TICKING.decrementAndGet();
				CURRENT.set(outer);
			}
		}

		return true;
	}

	// FIXME: Current what? the name isn't descriptive
	private record Current(BlockPos pos, int side, FluidSides.Sides sides) {}
}
