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

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import it.unimi.dsi.fastutil.objects.Object2DoubleLinkedOpenHashMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.BlockShapeCompilerHelper;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.EmbedTypes;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class LoggedFluidFlow {
	private static final double EPSILON = 1.0E-4D;
	private static final double LAYER = 1.0E-3D;
	private static final int CACHE_SIZE = 512;
	private static final EmbedThreadLocal<Caches> CACHES = EmbedThreadLocal.withInitial(Caches::new);
	private static final Map<BlockState, VoxelShape> SHAPED_SHAPES = new ConcurrentHashMap<>();
	private static volatile int shapedGeneration = Integer.MIN_VALUE;

	public static boolean involves(BlockState from, BlockState to, Fluid fluid) {
		final FluidState fluidState = fluid.defaultFluidState();
		return LoggedFluidRules.mode(from, fluidState) != EmbedTypes.LogMode.NONE
			|| LoggedFluidRules.mode(to, fluidState) != EmbedTypes.LogMode.NONE;
	}

	public static boolean canFlowSideways(
		BlockGetter level,
		Direction direction,
		BlockPos fromPos,
		BlockState fromState,
		BlockPos toPos,
		BlockState toState,
		Fluid fluid,
		float fromHeight,
		float toHeight,
		boolean vanilla
	) {
		final FluidState fluidState = fluid.defaultFluidState();
		final EmbedTypes.LogMode fromMode = LoggedFluidRules.mode(fromState, fluidState);
		final EmbedTypes.LogMode toMode = LoggedFluidRules.mode(toState, fluidState);
		if (fromMode == EmbedTypes.LogMode.NONE && toMode == EmbedTypes.LogMode.NONE) return vanilla;

		final double opening = opening(level, direction, fromPos, fromState, fromMode, toPos, toState, toMode);
		return opening < fromHeight - EPSILON && floor(level, toPos, toState, toMode) < toHeight - EPSILON;
	}

	public static boolean canPassFace(
		BlockGetter level,
		Direction direction,
		BlockPos fromPos,
		BlockState fromState,
		BlockPos toPos,
		BlockState toState,
		Fluid fluid,
		boolean vanilla
	) {
		final FluidState fluidState = fluid.defaultFluidState();
		final EmbedTypes.LogMode fromMode = LoggedFluidRules.mode(fromState, fluidState);
		final EmbedTypes.LogMode toMode = LoggedFluidRules.mode(toState, fluidState);
		if (fromMode == EmbedTypes.LogMode.NONE && toMode == EmbedTypes.LogMode.NONE) return vanilla;

		final VoxelShape from = shape(level, fromPos, fromState, fromMode);
		final VoxelShape to = shape(level, toPos, toState, toMode);
		if (from == Shapes.block() || to == Shapes.block()) return false;
		if (from.isEmpty() && to.isEmpty()) return true;
		return !Shapes.mergedFaceOccludes(from, to, direction);
	}

	private static VoxelShape shape(BlockGetter level, BlockPos pos, BlockState state, EmbedTypes.LogMode mode) {
		final VoxelShape shape = switch (mode) {
			case PASSABLE -> Shapes.empty();
			case NONE -> state.getCollisionShape(level, pos);
			case SHAPED -> shapedShape(level, pos, state);
		};
		if (mode == EmbedTypes.LogMode.PASSABLE) return shape;

		final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
		if (parts.isEmpty()) return shape;

		final VoxelShape filled = EmbeddedBlocksImpl.withParts(shape, parts, part -> part.collisionShape(level, pos, CollisionContext.empty()));
		return Block.isShapeFullBlock(filled) ? Shapes.block() : filled;
	}

	private static VoxelShape shapedShape(BlockGetter level, BlockPos pos, BlockState state) {
		if (state.getBlock().hasDynamicShape() || state.hasOffsetFunction()) return Shapes.or(state.getCollisionShape(level, pos), state.getShape(level, pos));

		final int generation = BlockShapeCompilerHelper.generation();
		if (shapedGeneration != generation) {
			SHAPED_SHAPES.clear();
			shapedGeneration = generation;
		}
		final VoxelShape cached = SHAPED_SHAPES.get(state);
		if (cached != null) return cached;

		return SHAPED_SHAPES.computeIfAbsent(state, key -> Shapes.or(key.getCollisionShape(level, pos), key.getShape(level, pos)));
	}

	// FIXME: what does this do? the name doesn't describe anything and we're not opening anything
	private static double opening(
		BlockGetter level,
		Direction direction,
		BlockPos fromPos,
		BlockState fromState,
		EmbedTypes.LogMode fromMode,
		BlockPos toPos,
		BlockState toState,
		EmbedTypes.LogMode toMode
	) {
		final boolean cacheable = hasStaticShape(fromState)
			&& hasStaticShape(toState)
			&& EmbeddedBlocksImpl.get(level, fromPos).isEmpty()
			&& EmbeddedBlocksImpl.get(level, toPos).isEmpty();
		final OpeningKey key = cacheable ? new OpeningKey(fromState, fromMode, toState, toMode, direction) : null;
		final Object2DoubleLinkedOpenHashMap<OpeningKey> cache = key == null ? null : CACHES.get().current().openings;
		if (cache != null) {
			final double cached = cache.getAndMoveToFirst(key);
			if (!Double.isNaN(cached)) return cached;
		}

		final double opening = lowestOpening(shape(level, fromPos, fromState, fromMode), shape(level, toPos, toState, toMode), direction);
		if (cache != null) {
			if (cache.size() >= CACHE_SIZE) cache.removeLastDouble();
			cache.putAndMoveToFirst(key, opening);
		}
		return opening;
	}

	private static double floor(BlockGetter level, BlockPos pos, BlockState state, EmbedTypes.LogMode mode) {
		if (mode == EmbedTypes.LogMode.PASSABLE) return 0D;
		if (!hasStaticShape(state) || !EmbeddedBlocksImpl.get(level, pos).isEmpty()) return lowestOpenLayer(shape(level, pos, state, mode));

		final Caches caches = CACHES.get().current();
		final Object2DoubleLinkedOpenHashMap<BlockState> cache = mode == EmbedTypes.LogMode.SHAPED ? caches.shapedFloors : caches.floors;
		final double cached = cache.getAndMoveToFirst(state);
		if (!Double.isNaN(cached)) return cached;

		final double floor = lowestOpenLayer(shape(level, pos, state, mode));
		if (cache.size() >= CACHE_SIZE) cache.removeLastDouble();
		cache.putAndMoveToFirst(state, floor);
		return floor;
	}

	private static boolean hasStaticShape(BlockState state) {
		return !state.getBlock().hasDynamicShape() && !state.hasOffsetFunction();
	}

	private static double lowestOpenLayer(VoxelShape shape) {
		if (shape.isEmpty()) return 0D;
		for (double y : candidates(shape.getCoords(Direction.Axis.Y))) {
			if (Shapes.joinIsNotEmpty(Shapes.box(0D, y, 0D, 1D, y + LAYER, 1D), shape, BooleanOp.ONLY_FIRST)) return y;
		}
		return 1D;
	}

	private static double lowestOpening(VoxelShape from, VoxelShape to, Direction direction) {
		final Direction.Axis axis = direction.getAxis();
		final boolean positive = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		VoxelShape cover = Shapes.empty();
		final DoubleList tops = new DoubleArrayList();
		for (AABB box : from.toAabbs()) {
			if (touches(box, axis, positive)) {
				cover = Shapes.or(cover, extrude(box, axis));
				tops.add(box.maxY);
			}
		}
		for (AABB box : to.toAabbs()) {
			if (touches(box, axis, !positive)) {
				cover = Shapes.or(cover, extrude(box, axis));
				tops.add(box.maxY);
			}
		}
		if (cover.isEmpty()) return 0D;

		for (double y : candidates(tops)) {
			if (Shapes.joinIsNotEmpty(Shapes.box(0D, y, 0D, 1D, y + LAYER, 1D), cover, BooleanOp.ONLY_FIRST)) return y;
		}

		return Double.POSITIVE_INFINITY;
	}


	// FIXME: what does this do? candidates of what?
	private static double[] candidates(DoubleList coordinates) {
		final DoubleArrayList list = new DoubleArrayList();
		list.add(0D);
		for (int i = 0; i < coordinates.size(); i++) {
			final double y = coordinates.getDouble(i);
			if (y > 0D && y < 1D - LAYER) list.add(y);
		}
		final double[] sorted = list.toDoubleArray();
		Arrays.sort(sorted);
		return sorted;
	}

	private static boolean touches(AABB box, Direction.Axis axis, boolean isDirectionPositive) {
		return isDirectionPositive ? box.max(axis) >= 1D - EPSILON : box.min(axis) <= EPSILON;
	}

	// FIXME: could this have a doc or more descriptive name?
	private static VoxelShape extrude(AABB box, Direction.Axis axis) {
		final double minY = Math.max(0D, box.minY);
		final double maxY = Math.min(1D, box.maxY);
		if (axis == Direction.Axis.X) return Shapes.box(0D, minY, Math.max(0D, box.minZ), 1D, maxY, Math.min(1D, box.maxZ));

		return Shapes.box(Math.max(0D, box.minX), minY, 0D, Math.min(1D, box.maxX), maxY, 1D);
	}

	private static final class Caches {
		private final Object2DoubleLinkedOpenHashMap<OpeningKey> openings = map();
		private final Object2DoubleLinkedOpenHashMap<BlockState> floors = map();
		private final Object2DoubleLinkedOpenHashMap<BlockState> shapedFloors = map();
		private int generation = Integer.MIN_VALUE;

		private Caches current() {
			final int generation = BlockShapeCompilerHelper.generation();
			if (this.generation != generation) {
				this.openings.clear();
				this.floors.clear();
				this.shapedFloors.clear();
				this.generation = generation;
			}
			return this;
		}

		private static <K> Object2DoubleLinkedOpenHashMap<K> map() {
			final Object2DoubleLinkedOpenHashMap<K> map = new Object2DoubleLinkedOpenHashMap<>(CACHE_SIZE);
			map.defaultReturnValue(Double.NaN);
			return map;
		}
	}

	private record OpeningKey(BlockState from, EmbedTypes.LogMode fromMode, BlockState to, EmbedTypes.LogMode toMode, Direction direction) {}
}
