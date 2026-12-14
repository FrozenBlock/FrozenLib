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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.BlockShapeCompilerHelper;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.frozenblock.lib.block.impl.shape.load.StateShapes;
import net.frozenblock.lib.embedding.api.Embed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The flat tops of a block with uneven tops, such as stairs, as steps of a height and footprint.
 * <p>
 * Where the steps leave part of the tile open, a step at most one layer below a higher step it touches joins it for layers.
 */
@ApiStatus.Internal
@UtilityClass
public final class StepSurfaces {
	private static final double EDGE = 1.0E-3;
	private static final double JOIN = 2D / 16D;
	private static final Map<BlockState, Surface> STATES = new ConcurrentHashMap<>();
	private static final Map<VoxelShape, Surface> BY_SHAPE = new ConcurrentHashMap<>();
	private static final Map<List<AABB>, Surface> BY_GEOMETRY = new ConcurrentHashMap<>();
	private static volatile int generation = Integer.MIN_VALUE;

	public static List<Step> of(BlockState host) {
		return surfaceOf(host).steps();
	}

	public static List<Step> layers(BlockState host) {
		return surfaceOf(host).layers();
	}

	public static boolean stepped(BlockState host) {
		return surfaceOf(host).stepped();
	}

	public static boolean coversTile(BlockState host) {
		return surfaceOf(host).coversTile();
	}

	private static Surface surfaceOf(BlockState host) {
		final int current = BlockShapeCompilerHelper.generation();
		if (generation != current) {
			STATES.clear();
			BY_SHAPE.clear();
			generation = current;
		}
		final Surface cached = STATES.get(host);
		if (cached != null) return cached;

		final VoxelShape shape = surface(host);
		Surface surface = BY_SHAPE.get(shape);
		if (surface == null) {
			surface = BY_GEOMETRY.computeIfAbsent(shape.toAabbs(), boxes -> measure(shape));
			BY_SHAPE.put(shape, surface);
		}
		STATES.put(host, surface);

		return surface;
	}

	private static Surface measure(VoxelShape shape) {
		final List<Step> steps = compute(shape);
		VoxelShape union = Shapes.empty();
		for (Step step : steps) union = Shapes.or(union, step.footprint());
		final boolean stepped = steps.size() >= 2 || steps.size() == 1 && !full(steps.getFirst().footprint());
		final boolean coversTile = !union.isEmpty() && full(union);
		return new Surface(steps, coversTile ? steps : joined(steps), stepped, coversTile);
	}

	private static List<Step> joined(List<Step> steps) {
		if (steps.size() < 2) return steps;

		final boolean[] taken = new boolean[steps.size()];
		final List<Step> joined = new ArrayList<>();
		for (int i = steps.size() - 1; i >= 0; i--) {
			if (taken[i]) continue;

			final Step top = steps.get(i);
			VoxelShape footprint = top.footprint();
			final List<Footing> footings = new ArrayList<>(top.footings());
			final List<Tier> tiers = new ArrayList<>(top.tiers());
			for (int j = i - 1; j >= 0; j--) {
				final Step lower = steps.get(j);
				if (taken[j] || top.height() - lower.height() > JOIN + EDGE || !touches(footprint, lower.footprint())) continue;

				taken[j] = true;
				footprint = Shapes.or(footprint, lower.footprint());
				footings.addAll(lower.footings());
				tiers.add(new Tier(top.height() - lower.height(), lower.footprint()));
			}

			joined.add(tiers.size() == 1 ? top : new Step(top.height(), footprint.optimize(), List.copyOf(footings), List.copyOf(tiers)));
		}
		joined.sort(Comparator.comparingDouble(Step::height));
		return List.copyOf(joined);
	}

	private static boolean touches(VoxelShape first, VoxelShape second) {
		for (AABB one : first.toAabbs()) {
			for (AABB other : second.toAabbs()) {
				final double x = Math.min(one.maxX, other.maxX) - Math.max(one.minX, other.minX);
				final double z = Math.min(one.maxZ, other.maxZ) - Math.max(one.minZ, other.minZ);
				if (x >= -EDGE && z >= -EDGE && (x > EDGE || z > EDGE)) return true;
			}
		}

		return false;
	}

	public static double ceiling(BlockState host, double height) {
		if (!coversTile(host)) return Double.POSITIVE_INFINITY;

		double next = Double.POSITIVE_INFINITY;
		for (Step step : of(host)) {
			if (step.height() > height + EDGE) next = Math.min(next, step.height());
		}
		if (next < Double.POSITIVE_INFINITY) return next;

		return height < 1D - EDGE ? 1D : Double.POSITIVE_INFINITY;
	}

	public static boolean flush(BlockState host, Embed part, VoxelShape shape) {
		if (!restsOnStep(part) || layerAt(host, part.offset().y) == null) return false;

		final double ceiling = ceiling(host, part.offset().y);
		return ceiling < Double.POSITIVE_INFINITY && shape.max(Direction.Axis.Y) + part.offset().y >= ceiling - EDGE;
	}

	public static @Nullable Step at(BlockState host, double height) {
		return at(of(host), height);
	}

	public static @Nullable Step layerAt(BlockState host, double height) {
		return at(layers(host), height);
	}

	private static @Nullable Step at(List<Step> steps, double height) {
		for (Step step : steps) if (Math.abs(step.height() - height) <= EDGE) return step;
		return null;
	}

	public static @Nullable Step nearest(BlockState host, double x, double z) {
		return nearest(of(host), x, z);
	}

	public static @Nullable Step nearestLayer(BlockState host, double x, double z) {
		return nearest(layers(host), x, z);
	}

	private static @Nullable Step nearest(List<Step> steps, double x, double z) {
		Step under = null;
		for (Step step : steps) {
			if (step.contains(x, z) && (under == null || step.height() > under.height())) under = step;
		}
		if (under != null) return under;

		Step found = null;
		double closest = Double.MAX_VALUE;
		for (Step step : steps) {
			for (AABB box : step.footprint().toAabbs()) {
				final double dx = Math.max(0D, Math.max(box.minX - x, x - box.maxX));
				final double dz = Math.max(0D, Math.max(box.minZ - z, z - box.maxZ));
				final double distance = dx * dx + dz * dz;
				if (distance < closest || distance == closest && found != null && step.height() > found.height()) {
					closest = distance;
					found = step;
				}
			}
		}

		return found;
	}

	public static VoxelShape cut(BlockState host, double height, VoxelShape shape) {
		if (!stepped(host)) return shape;

		Step step = layerAt(host, height);
		if (step == null) step = at(host, height);
		if (step == null) return shape;
		if (step.tiers().size() == 1) return OrientedShape.and(shape, step.footprint());

		VoxelShape cut = Shapes.empty();
		for (Tier tier : step.tiers()) {
			final VoxelShape part = OrientedShape.and(shape, tier.footprint());
			cut = OrientedShape.or(cut, tier.drop() < EDGE || part.isEmpty() ? part : part.move(new Vec3(0D, -tier.drop(), 0D)));
		}

		return cut;
	}

	public static VoxelShape cut(BlockState host, Embed part, VoxelShape shape) {
		return restsOnStep(part) ? cut(host, part.offset().y, shape) : shape;
	}

	public static VoxelShape cut(BlockGetter level, BlockPos pos, Embed part, VoxelShape shape) {
		return restsOnStep(part) ? cut(EmbeddedBlocksImpl.rawState(level, pos), part.offset().y, shape) : shape;
	}

	/**
	 * Cuts a layer's shape given at its own origin, as {@link #cut(BlockState, Embed, VoxelShape)} does for one placed in the tile.
	 */
	public static VoxelShape cutAtOrigin(BlockState host, Embed part, VoxelShape shape) {
		if (!restsOnStep(part) || !stepped(host)) return shape;
		return cut(host, part.offset().y, shape.move(part.offset())).move(part.offset().reverse());
	}

	public static VoxelShape surface(BlockState host) {
		final VoxelShape filed = BlockShapeOverrideHelper.getAsArtificiallyPlaced(
			BlockShapeOverrideHelper.tryGetShapeGetter(host, StateShapes::surfaceShape),
			host
		);
		if (filed != null) return filed;

		final VoxelShape collision = host.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		if (collision.isEmpty()) {
			final VoxelShape occlusion = host.getOcclusionShape();
			return !occlusion.isEmpty() && occlusion.max(Direction.Axis.Y) <= 1D + EDGE ? occlusion : collision;
		}
		if (collision.max(Direction.Axis.Y) <= 1D + EDGE) return collision;

		final VoxelShape occlusion = host.getOcclusionShape();
		if (!occlusion.isEmpty() && occlusion.max(Direction.Axis.Y) <= 1D + EDGE) return occlusion;

		return Shapes.join(host.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), Shapes.block(), BooleanOp.AND);
	}

	private static boolean restsOnStep(Embed part) {
		return part.layer() && part.offset().y > 0D && part.isCentered();
	}

	private static List<Step> compute(VoxelShape shape) {
		if (shape.isEmpty()) return List.of();

		final TreeSet<Double> heights = new TreeSet<>();
		for (AABB box : shape.toAabbs()) {
			if (box.maxY > EDGE && box.maxY <= 1D + EDGE) heights.add(box.maxY);
		}

		final List<Step> steps = new ArrayList<>();
		for (double height : heights) {
			final VoxelShape below = flatten(Shapes.join(shape, Shapes.create(new AABB(0D, height - EDGE, 0D, 1D, height, 1D)), BooleanOp.AND));
			final VoxelShape above = flatten(Shapes.join(shape, Shapes.create(new AABB(0D, height, 0D, 1D, height + EDGE, 1D)), BooleanOp.AND));
			final VoxelShape footprint = Shapes.join(below, above, BooleanOp.ONLY_FIRST);
			if (footprint.isEmpty()) continue;

			final List<Footing> footings = new ArrayList<>();
			for (AABB box : footprint.toAabbs()) footings.add(new Footing(box.minX, box.minZ, box.maxX, box.maxZ, height));
			steps.add(new Step(height, footprint, List.copyOf(footings), List.of(new Tier(0D, footprint))));
		}

		return List.copyOf(steps);
	}

	private static VoxelShape flatten(VoxelShape shape) {
		VoxelShape flat = Shapes.empty();
		for (AABB box : shape.toAabbs()) flat = Shapes.or(flat, Shapes.create(new AABB(box.minX, -1D, box.minZ, box.maxX, 3D, box.maxZ)));
		return flat.optimize();
	}

	private static boolean full(VoxelShape footprint) {
		return Shapes.join(Shapes.create(new AABB(0D, 0D, 0D, 1D, 1D, 1D)), footprint, BooleanOp.ONLY_FIRST).isEmpty();
	}

	/**
	 * @param footprint the step's area, as a tall column for cutting what rests on it
	 * @param footings the areas of the footprint with the height each rests at, lower than the step where a lower step joined it
	 * @param tiers the footprint split by how onReachesTooFar below the step each part rests
	 */
	public record Step(double height, VoxelShape footprint, List<Footing> footings, List<Tier> tiers) {
		public boolean contains(double x, double z) {
			for (AABB box : this.footprint.toAabbs()) {
				if (x >= box.minX - EDGE && x <= box.maxX + EDGE && z >= box.minZ - EDGE && z <= box.maxZ + EDGE) return true;
			}

			return false;
		}
	}

	public record Footing(double minX, double minZ, double maxX, double maxZ, double height) {}

	public record Tier(double drop, VoxelShape footprint) {}

	private record Surface(List<Step> steps, List<Step> layers, boolean stepped, boolean coversTile) {}
}
