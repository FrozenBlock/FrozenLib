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

package net.frozenblock.lib.block.impl.shape;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.frozenblock.lib.block.impl.shape.mod_compat.ShapeCompat;
import net.frozenblock.lib.block.mixin.shape.VoxelShapeAccessor;
import net.minecraft.core.AxisCycle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * A shape of boxes turned by any angle. Rays, outlines and entity collisions use the exact boxes; everything else sees their bounding box.
 */
@ApiStatus.Internal
public final class OrientedShape extends VoxelShape {
	private static final double SPARE = Math.sqrt(2D) - 1D;
	private final OrientedBox[] boxes;
	private final boolean tilted;
	private final boolean turned;
	private final AABB bounds;
	@Nullable private final OrientedShape source;
	private final double shiftX;
	private final double shiftY;
	private final double shiftZ;
	@Nullable private volatile DoubleList xs;
	@Nullable private volatile DoubleList ys;
	@Nullable private volatile DoubleList zs;
	private volatile double @Nullable [] edges;
	private long seenIn;

	private OrientedShape(OrientedBox[] boxes, AABB bounds) {
		this(boxes, bounds, isTilted(boxes), isTurned(boxes), null, 0D, 0D, 0D);
	}

	private OrientedShape(
		OrientedBox[] boxes,
		AABB bounds,
		boolean tilted,
		boolean turned,
		@Nullable OrientedShape source,
		double shiftX,
		double shiftY,
		double shiftZ
	) {
		super(((VoxelShapeAccessor) Shapes.block()).frozenLib$getShape());
		this.boxes = boxes;
		this.tilted = tilted;
		this.turned = turned;
		this.bounds = bounds;
		this.source = source;
		this.shiftX = shiftX;
		this.shiftY = shiftY;
		this.shiftZ = shiftZ;
		ShapeCompat.cache(this);
	}

	private static boolean isTurned(OrientedBox[] boxes) {
		for (OrientedBox box : boxes) if (box.isTurnedAndLevel()) return true;
		return false;
	}

	private static boolean isTilted(OrientedBox[] boxes) {
		for (OrientedBox box : boxes) if (!box.isLevel()) return true;
		return false;
	}

	/**
	 * @return the edges of the solid the boxes make together, as {x1, y1, z1, x2, y2, z2} for each
	 */
	public double[] edges() {
		double[] edges = this.edges;
		if (edges == null) {
			final OrientedShape source = this.source;
			if (source == null) {
				edges = SolidEdges.of(this.boxes);
			} else {
				final double[] from = source.edges();
				edges = new double[from.length];
				for (int i = 0; i < from.length; i += 3) {
					edges[i] = from[i] + this.shiftX;
					edges[i + 1] = from[i + 1] + this.shiftY;
					edges[i + 2] = from[i + 2] + this.shiftZ;
				}
			}
			this.edges = edges;
		}

		return edges;
	}

	public static VoxelShape of(List<OrientedBox> boxes) {
		AABB bounds = null;
		final List<OrientedBox> kept = new ArrayList<>(boxes.size());
		for (OrientedBox box : boxes) {
			final AABB boxBounds = box.bounds();
			if (boxBounds.minX >= boxBounds.maxX || boxBounds.minY >= boxBounds.maxY || boxBounds.minZ >= boxBounds.maxZ) continue;

			kept.add(box);
			bounds = bounds == null ? boxBounds : bounds.minmax(boxBounds);
		}

		return bounds == null ? Shapes.empty() : new OrientedShape(kept.toArray(OrientedBox[]::new), bounds);
	}

	public static VoxelShape or(VoxelShape first, VoxelShape second) {
		if (second.isEmpty()) return first;
		if (first.isEmpty()) return second;

		if (!(first instanceof OrientedShape) && !(second instanceof OrientedShape)) return Shapes.or(first, second);

		final List<OrientedBox> boxes = new ArrayList<>();
		addBoxes(first, boxes);
		addBoxes(second, boxes);
		return of(boxes);
	}

	public static void addBoxes(VoxelShape shape, List<OrientedBox> boxes) {
		if (shape instanceof OrientedShape oriented) {
			boxes.addAll(Arrays.asList(oriented.boxes));
			return;
		}

		for (AABB box : shape.toAabbs()) boxes.add(OrientedBox.aligned(box, null));
	}

	public static VoxelShape and(VoxelShape shape, VoxelShape region) {
		if (!(shape instanceof OrientedShape oriented)) return Shapes.join(shape, region, BooleanOp.AND);
		if (region.isEmpty()) return Shapes.empty();

		final List<OrientedBox> boxes = new ArrayList<>();
		for (AABB area : region.toAabbs()) {
			for (OrientedBox box : oriented.boxes) boxes.add(box.withMaxBounds(area));
		}
		return of(boxes);
	}

	public static VoxelShape limit(VoxelShape shape, AABB region) {
		if (shape.isEmpty()) return shape;

		if (shape instanceof OrientedShape oriented) {
			final List<OrientedBox> boxes = new ArrayList<>(oriented.boxes.length);
			for (OrientedBox box : oriented.boxes) boxes.add(box.withMaxBounds(region));
			return of(boxes);
		}

		return Shapes.join(shape, Shapes.create(region), BooleanOp.AND);
	}

	public boolean contains(double x, double y, double z) {
		for (OrientedBox box : this.boxes) if (box.contains(x, y, z)) return true;
		return false;
	}

	public static double distanceSqr(VoxelShape shape, Vec3 point) {
		if (!(shape instanceof OrientedShape oriented)) {
			double closest = Double.MAX_VALUE;
			for (AABB box : shape.toAabbs()) closest = Math.min(closest, box.distanceToSqr(point));
			return closest;
		}

		double closest = Double.MAX_VALUE;
		for (OrientedBox box : oriented.boxes) closest = Math.min(closest, distanceSqr(box, point));
		return closest;
	}

	private static double distanceSqr(OrientedBox box, Vec3 point) {
		final double dx = point.x - box.centerX;
		final double dy = point.y - box.centerY;
		final double dz = point.z - box.centerZ;
		final double ox = Math.max(0D, Math.abs(dx * box.axes[0] + dy * box.axes[1] + dz * box.axes[2]) - box.halfX);
		final double oy = Math.max(0D, Math.abs(dx * box.axes[3] + dy * box.axes[4] + dz * box.axes[5]) - box.halfY);
		final double oz = Math.max(0D, Math.abs(dx * box.axes[6] + dy * box.axes[7] + dz * box.axes[8]) - box.halfZ);
		final double outside = (ox * ox) + (oy * oy) + (oz * oz);

		return box.maxBounds == null ? outside : Math.max(outside, box.maxBounds.distanceToSqr(point));
	}

	/**
	 * @return whether the box overlaps any of the boxes by more than vanilla's tolerance, turning square-footprint boxes to face each
	 * one, or grown to cover any turn while gathering colliders
	 */
	public boolean intersects(AABB box) {
		return this.intersects(box, TurnedSlides.motion());
	}

	private boolean intersects(AABB box, TurnedSlides.Motion motion) {
		final boolean gathering = motion.gathering;
		final double own = SPARE * Math.min(box.maxX - box.minX, box.maxZ - box.minZ) * 0.5D;
		final double margin = gathering ? Math.max(own, motion.reach) : own;
		final boolean swept = gathering && motion.sweeping;
		final double minX = swept ? Math.min(box.minX, motion.sweptMinX) : box.minX;
		final double minY = swept ? Math.min(box.minY, motion.sweptMinY) : box.minY;
		final double minZ = swept ? Math.min(box.minZ, motion.sweptMinZ) : box.minZ;
		final double maxX = swept ? Math.max(box.maxX, motion.sweptMaxX) : box.maxX;
		final double maxY = swept ? Math.max(box.maxY, motion.sweptMaxY) : box.maxY;
		final double maxZ = swept ? Math.max(box.maxZ, motion.sweptMaxZ) : box.maxZ;

		if (
			minX - margin >= this.bounds.maxX
			|| maxX + margin <= this.bounds.minX
			|| minY >= this.bounds.maxY
			|| maxY <= this.bounds.minY
			|| minZ - margin >= this.bounds.maxZ
			|| maxZ + margin <= this.bounds.minZ
		) {
			return false;
		}

		if (this.tilted || this.turned) motion.testedTurned = true;
		for (OrientedBox oriented : this.boxes) {
			if (gathering ? oriented.intersectsAround(minX, minY, minZ, maxX, maxY, maxZ, margin) : oriented.intersects(box)) return true;
		}

		return false;
	}

	// FIXME (name): does this require being level?
	public boolean isTurnedAndLevel() {
		return this.turned;
	}

	/**
	 * Swaps the first shape of a vanilla overlap or full-block test for one giving the exact answer when either shape has turned boxes.
	 */
	public static VoxelShape joinStandIn(VoxelShape first, VoxelShape second, BooleanOp op) {
		if (!(first instanceof OrientedShape) && !(second instanceof OrientedShape) || first == second) return first;

		if (op == BooleanOp.NOT_SAME) return first == Shapes.block() || second == Shapes.block() ? Shapes.empty() : first;
		if (op != BooleanOp.AND || first.isEmpty() || second.isEmpty()) return first;

		return overlap(first, second) ? second : Shapes.empty();
	}

	private static boolean overlap(VoxelShape first, VoxelShape second) {
		if (!(first instanceof OrientedShape oriented)) return overlap(second, first);

		if (second instanceof OrientedShape other) {
			if (!oriented.bounds.intersects(other.bounds)) return false;

			for (OrientedBox box : oriented.boxes) {
				for (OrientedBox otherBox : other.boxes) if (box.meets(otherBox)) return true;
			}

			return false;
		}
		final TurnedSlides.Motion motion = TurnedSlides.motion();
		final AABB single = motion.getShapeIfSingle(second);
		if (single != null) return oriented.intersects(single, motion);

		for (AABB box : second.toAabbs()) if (oriented.intersects(box, motion)) return true;

		return false;
	}

	static boolean single(VoxelShape shape) {
		return shape.getCoords(Direction.Axis.X).size() == 2
			&& shape.getCoords(Direction.Axis.Y).size() == 2
			&& shape.getCoords(Direction.Axis.Z).size() == 2
			&& ((VoxelShapeAccessor) shape).frozenLib$getShape().isFull(0, 0, 0);
	}

	public static float[] withStepHeights(float[] heights, AABB grounded, double moveX, double moveZ, List<VoxelShape> colliders, float maxStep, float skip) {
		float[] added = null;
		int count = 0;
		for (int i = 0, size = colliders.size(); i < size; i++) {
			if (!(colliders.get(i) instanceof OrientedShape oriented)) continue;

			for (OrientedBox box : oriented.boxes) {
				for (int pass = 0, passes = box.isTurnedAndLevel() ? 2 : 1; pass < passes; pass++) {
					final double rise = box.rise(grounded, moveX, moveZ, pass == 0);
					if (!(rise <= maxStep)) continue;

					float step = (float) rise;
					if (step < rise) step = Math.nextUp(step);
					if (step > maxStep || step == skip) continue;

					if (added == null) {
						added = new float[4];
					} else if (count == added.length) {
						added = Arrays.copyOf(added, count * 2);
					}
					added[count++] = step;
				}
			}
		}
		if (count == 0) return heights;

		final float[] merged = Arrays.copyOf(heights, heights.length + count);
		System.arraycopy(added, 0, merged, heights.length, count);
		Arrays.sort(merged);
		int unique = 0;
		for (float height : merged) {
			if (unique == 0 || height != merged[unique - 1]) merged[unique++] = height;
		}

		return unique == merged.length ? merged : Arrays.copyOf(merged, unique);
	}

	@Override
	public double collide(Direction.Axis axis, AABB moving, double distance) {
		if (Math.abs(distance) < 1.0E-7D) return 0D;

		final TurnedSlides.Motion motion = TurnedSlides.motion();
		if (this.tilted) motion.tilted = true;
		if (motion.gathering && this.seenIn != motion.mark) {
			this.seenIn = motion.mark;
			motion.see(this, this.turned);
		}

		final int index = axis.ordinal();
		for (OrientedBox box : this.boxes) {
			final double limited = box.collide(index, moving, distance);
			if (limited != distance) {
				motion.limited = true;
				if (index != 1) {
					motion.limitedAcross = true;
				} else if (this.tilted && distance < 0D) {
					motion.tiltedBelow = true;
				}
			}
			distance = limited;
		}

		return distance;
	}

	OrientedBox[] boxes() {
		return this.boxes;
	}

	@Override
	protected double collideX(AxisCycle transform, AABB moving, double distance) {
		return this.collide(transform.inverse().cycle(Direction.Axis.X), moving, distance);
	}

	@Override
	public DoubleList getCoords(Direction.Axis axis) {
		if (axis == Direction.Axis.X) {
			DoubleList xs = this.xs;
			if (xs == null) {
				xs = DoubleArrayList.wrap(new double[]{this.bounds.minX, this.bounds.maxX});
				this.xs = xs;
			}
			return xs;
		} else if (axis == Direction.Axis.Y) {
			DoubleList ys = this.ys;
			if (ys == null) {
				ys = DoubleArrayList.wrap(new double[]{this.bounds.minY, this.bounds.maxY});
				this.ys = ys;
			}
			return ys;
		} else if (axis == Direction.Axis.Z) {
			DoubleList zs = this.zs;
			if (zs == null) {
				zs = DoubleArrayList.wrap(new double[]{this.bounds.minZ, this.bounds.maxZ});
				this.zs = zs;
			}
			return zs;
		}

		throw new IllegalStateException("No valid axis provided for getCoords");
	}

	@Override
	public boolean isEmpty() {
		return false;
	}

	@Override
	public AABB bounds() {
		return this.bounds;
	}

	@Override
	public double min(Direction.Axis axis) {
		return axis.choose(this.bounds.minX, this.bounds.minY, this.bounds.minZ);
	}

	@Override
	public double max(Direction.Axis axis) {
		return axis.choose(this.bounds.maxX, this.bounds.maxY, this.bounds.maxZ);
	}

	@Override
	public VoxelShape optimize() {
		return this;
	}

	@Override
	public VoxelShape move(Vec3 offset) {
		return this.move(offset.x, offset.y, offset.z);
	}

	@Override
	public VoxelShape move(Vec3i offset) {
		return this.move(offset.getX(), offset.getY(), offset.getZ());
	}

	@Override
	public VoxelShape move(double x, double y, double z) {
		if (x == 0D && y == 0D && z == 0D) return this;

		final OrientedBox[] moved = new OrientedBox[this.boxes.length];
		for (int i = 0; i < moved.length; i++) moved[i] = this.boxes[i].move(x, y, z);
		final OrientedShape source = this.source == null ? this : this.source;

		return new OrientedShape(
			moved,
			this.bounds.move(x, y, z),
			this.tilted,
			this.turned,
			source,
			this.shiftX + x,
			this.shiftY + y,
			this.shiftZ + z
		);
	}

	@Override
	public void forAllEdges(Shapes.DoubleLineConsumer consumer) {
		final double[] edges = this.edges();
		for (int i = 0; i < edges.length; i += 6) consumer.consume(edges[i], edges[i + 1], edges[i + 2], edges[i + 3], edges[i + 4], edges[i + 5]);
	}

	@Override
	public void forAllBoxes(Shapes.DoubleLineConsumer consumer) {
		for (OrientedBox box : this.boxes) {
			final AABB bounds = box.bounds();
			consumer.consume(bounds.minX, bounds.minY, bounds.minZ, bounds.maxX, bounds.maxY, bounds.maxZ);
		}
	}

	@Override
	public List<AABB> toAabbs() {
		final List<AABB> aabbs = new ArrayList<>(this.boxes.length);
		for (OrientedBox box : this.boxes) aabbs.add(box.bounds());
		return aabbs;
	}

	@Override
	public @Nullable BlockHitResult clip(Vec3 from, Vec3 to, BlockPos pos) {
		final double dx = to.x - from.x;
		final double dy = to.y - from.y;
		final double dz = to.z - from.z;
		if (dx * dx + dy * dy + dz * dz < 1.0E-7D) return null;

		final double fromX = from.x - pos.getX();
		final double fromY = from.y - pos.getY();
		final double fromZ = from.z - pos.getZ();
		final double startX = fromX + dx * 0.001D;
		final double startY = fromY + dy * 0.001D;
		final double startZ = fromZ + dz * 0.001D;
		for (OrientedBox box : this.boxes) {
			if (box.contains(startX, startY, startZ)) {
				return new BlockHitResult(from.add(dx * 0.001D, dy * 0.001D, dz * 0.001D), Direction.getApproximateNearest(dx, dy, dz).getOpposite(), pos, true);
			}
		}

		final double[] hit = new double[4];
		double nearest = Double.MAX_VALUE;
		double normalX = 0D;
		double normalY = 0D;
		double normalZ = 0D;
		for (OrientedBox box : this.boxes) {
			if (!box.enter(fromX, fromY, fromZ, dx, dy, dz, hit) || hit[0] < 0D || hit[0] >= nearest) continue;
			nearest = hit[0];
			normalX = hit[1];
			normalY = hit[2];
			normalZ = hit[3];
		}
		if (nearest == Double.MAX_VALUE) return null;
		return new BlockHitResult(from.add(dx * nearest, dy * nearest, dz * nearest), Direction.getApproximateNearest(normalX, normalY, normalZ), pos, false);
	}

	@Override
	public boolean equals(Object object) {
		return this == object || object instanceof OrientedShape other && Arrays.equals(this.boxes, other.boxes);
	}

	@Override
	public int hashCode() {
		return Arrays.hashCode(this.boxes);
	}

	@Override
	public String toString() {
		return "OrientedShape[" + this.boxes.length + " boxes in " + this.bounds + "]";
	}
}
