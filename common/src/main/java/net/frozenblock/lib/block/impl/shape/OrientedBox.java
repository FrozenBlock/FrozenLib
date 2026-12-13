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

import java.util.Arrays;
import java.util.Objects;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;

/**
 * A box turned by any rotation, in block units, optionally limited to an axis-aligned region.
 */
@ApiStatus.Internal
public final class OrientedBox {
	private static final double PARALLEL = 1.0E-12D;
	private static final double EPSILON = 1.0E-7D;
	final double centerX;
	final double centerY;
	final double centerZ;
	final double halfX;
	final double halfY;
	final double halfZ;
	final double[] axes;
	@Nullable final AABB maxBounds;
	private final OrientedBox base;
	private final double shiftX;
	private final double shiftY;
	private final double shiftZ;
	@Nullable private volatile ConvexSolid solid;

	private OrientedBox(
		double centerX, double centerY, double centerZ,
		double halfX, double halfY, double halfZ,
		double[] axes,
		@Nullable AABB maxBounds
	) {
		this(centerX, centerY, centerZ, halfX, halfY, halfZ, axes, maxBounds, null, 0D, 0D, 0D);
	}

	private OrientedBox(
		double centerX, double centerY, double centerZ,
		double halfX, double halfY, double halfZ,
		double[] axes,
		@Nullable AABB maxBounds,
		@Nullable OrientedBox base,
		double shiftX, double shiftY, double shiftZ
	) {
		this.centerX = centerX;
		this.centerY = centerY;
		this.centerZ = centerZ;
		this.halfX = halfX;
		this.halfY = halfY;
		this.halfZ = halfZ;
		this.axes = axes;
		this.maxBounds = maxBounds;
		this.base = base == null ? this : base;
		this.shiftX = shiftX;
		this.shiftY = shiftY;
		this.shiftZ = shiftZ;
	}

	public static OrientedBox of(AABB box, Matrix3d rotation, double pivotX, double pivotY, double pivotZ, @Nullable AABB maxBounds) {
		final double x = (box.minX + box.maxX) * 0.5D - pivotX;
		final double y = (box.minY + box.maxY) * 0.5D - pivotY;
		final double z = (box.minZ + box.maxZ) * 0.5D - pivotZ;
		return new OrientedBox(
			pivotX + rotation.m00 * x + rotation.m10 * y + rotation.m20 * z,
			pivotY + rotation.m01 * x + rotation.m11 * y + rotation.m21 * z,
			pivotZ + rotation.m02 * x + rotation.m12 * y + rotation.m22 * z,
			(box.maxX - box.minX) * 0.5D,
			(box.maxY - box.minY) * 0.5D,
			(box.maxZ - box.minZ) * 0.5D,
			new double[]{rotation.m00, rotation.m01, rotation.m02, rotation.m10, rotation.m11, rotation.m12, rotation.m20, rotation.m21, rotation.m22},
			maxBounds
		);
	}

	public static OrientedBox aligned(AABB box, @Nullable AABB maxBounds) {
		return of(box, new Matrix3d(), 0D, 0D, 0D, maxBounds);
	}

	public OrientedBox move(double x, double y, double z) {
		return new OrientedBox(
			this.centerX + x, this.centerY + y, this.centerZ + z,
			this.halfX, this.halfY, this.halfZ,
			this.axes,
			this.maxBounds == null ? null : this.maxBounds.move(x, y, z),
			this.base,
			this.shiftX + x, this.shiftY + y, this.shiftZ + z
		);
	}

	public OrientedBox withMaxBounds(AABB maxBounds) {
		return new OrientedBox(
			this.centerX, this.centerY, this.centerZ,
			this.halfX, this.halfY, this.halfZ,
			this.axes,
			this.maxBounds == null ? maxBounds : overlap(this.maxBounds, maxBounds)
		);
	}

	private static AABB overlap(AABB first, AABB second) {
		final double minX = Math.max(first.minX, second.minX);
		final double minY = Math.max(first.minY, second.minY);
		final double minZ = Math.max(first.minZ, second.minZ);
		final double maxX = Math.min(first.maxX, second.maxX);
		final double maxY = Math.min(first.maxY, second.maxY);
		final double maxZ = Math.min(first.maxZ, second.maxZ);
		return minX < maxX && minY < maxY && minZ < maxZ ? new AABB(minX, minY, minZ, maxX, maxY, maxZ) : new AABB(minX, minY, minZ, minX, minY, minZ);
	}

	public double corner(int corner, int axis) {
		final double sx = (corner & 1) == 0 ? -this.halfX : this.halfX;
		final double sy = (corner & 2) == 0 ? -this.halfY : this.halfY;
		final double sz = (corner & 4) == 0 ? -this.halfZ : this.halfZ;
		final double center = axis == 0 ? this.centerX : axis == 1 ? this.centerY : this.centerZ;
		return center + this.axes[axis] * sx + this.axes[3 + axis] * sy + this.axes[6 + axis] * sz;
	}

	boolean isLevel() {
		return Math.abs(this.axes[1]) > 1D - 1.0E-9D || Math.abs(this.axes[4]) > 1D - 1.0E-9D || Math.abs(this.axes[7]) > 1D - 1.0E-9D;
	}

	public AABB bounds() {
		double minX = Double.MAX_VALUE;
		double minY = Double.MAX_VALUE;
		double minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE;
		double maxY = -Double.MAX_VALUE;
		double maxZ = -Double.MAX_VALUE;
		for (int corner = 0; corner < 8; corner++) {
			final double x = this.corner(corner, 0);
			final double y = this.corner(corner, 1);
			final double z = this.corner(corner, 2);
			minX = Math.min(minX, x);
			minY = Math.min(minY, y);
			minZ = Math.min(minZ, z);
			maxX = Math.max(maxX, x);
			maxY = Math.max(maxY, y);
			maxZ = Math.max(maxZ, z);
		}
		final AABB bounds = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
		return this.maxBounds == null ? bounds : overlap(bounds, this.maxBounds);
	}

	public boolean contains(double x, double y, double z) {
		if (this.maxBounds != null && !this.maxBounds.contains(x, y, z)) return false;

		final double dx = x - this.centerX;
		final double dy = y - this.centerY;
		final double dz = z - this.centerZ;
		return Math.abs(dx * this.axes[0] + dy * this.axes[1] + dz * this.axes[2]) < this.halfX
			&& Math.abs(dx * this.axes[3] + dy * this.axes[4] + dz * this.axes[5]) < this.halfY
			&& Math.abs(dx * this.axes[6] + dy * this.axes[7] + dz * this.axes[8]) < this.halfZ;
	}

	/**
	 * @param hit receives the distance along the ray in [0] and the entered face's normal in [1..3]
	 * @return whether the ray enters the box between its start and end
	 */
	public boolean enter(double fromX, double fromY, double fromZ, double dx, double dy, double dz, double[] hit) {
		double enter = -Double.MAX_VALUE;
		double exit = Double.MAX_VALUE;
		double normalX = 0D;
		double normalY = 0D;
		double normalZ = 0D;
		final double px = fromX - this.centerX;
		final double py = fromY - this.centerY;
		final double pz = fromZ - this.centerZ;

		for (int axis = 0; axis < 3; axis++) {
			final double ax = this.axes[axis * 3];
			final double ay = this.axes[axis * 3 + 1];
			final double az = this.axes[axis * 3 + 2];
			final double half = axis == 0 ? this.halfX : axis == 1 ? this.halfY : this.halfZ;
			final double start = px * ax + py * ay + pz * az;
			final double step = dx * ax + dy * ay + dz * az;
			if (Math.abs(step) < PARALLEL) {
				if (Math.abs(start) > half) return false;
				continue;
			}

			final double first = (-half - start) / step;
			final double second = (half - start) / step;
			final double near = Math.min(first, second);
			final double far = Math.max(first, second);
			if (near > enter) {
				enter = near;
				final double sign = step > 0D ? -1D : 1D;
				normalX = ax * sign;
				normalY = ay * sign;
				normalZ = az * sign;
			}
			exit = Math.min(exit, far);
			if (enter > exit) return false;
		}

		if (this.maxBounds != null) {
			for (int axis = 0; axis < 3; axis++) {
				final double start = axis == 0 ? fromX : axis == 1 ? fromY : fromZ;
				final double step = axis == 0 ? dx : axis == 1 ? dy : dz;
				final double min = axis == 0 ? this.maxBounds.minX : axis == 1 ? this.maxBounds.minY : this.maxBounds.minZ;
				final double max = axis == 0 ? this.maxBounds.maxX : axis == 1 ? this.maxBounds.maxY : this.maxBounds.maxZ;
				if (Math.abs(step) < PARALLEL) {
					if (start < min || start > max) return false;
					continue;
				}

				final double first = (min - start) / step;
				final double second = (max - start) / step;
				final double near = Math.min(first, second);
				final double far = Math.max(first, second);
				if (near > enter) {
					enter = near;
					normalX = axis == 0 ? (step > 0D ? -1D : 1D) : 0D;
					normalY = axis == 1 ? (step > 0D ? -1D : 1D) : 0D;
					normalZ = axis == 2 ? (step > 0D ? -1D : 1D) : 0D;
				}
				exit = Math.min(exit, far);
				if (enter > exit) return false;
			}
		}

		if (exit < 0D || enter > 1D) return false;

		hit[0] = enter;
		hit[1] = normalX;
		hit[2] = normalY;
		hit[3] = normalZ;
		return true;
	}

	private ConvexSolid solid() {
		final OrientedBox base = this.base;
		ConvexSolid solid = base.solid;
		if (solid == null) {
			solid = ConvexSolid.of(base);
			base.solid = solid;
		}

		return solid;
	}

	/**
	 * Clips an axis-aligned box's move along one axis against this box, as vanilla does. Boxes with a square footprint, such as
	 * entities', are turned to face this box first.
	 *
	 * @return the distance the box can move
	 */
	double collide(int axis, AABB moving, double distance) {
		final double fraction = this.along(
			moving,
			axis == 0 ? distance : 0D,
			axis == 1 ? distance : 0D,
			axis == 2 ? distance : 0D,
			null
		);
		return Double.isNaN(fraction) ? distance : distance * fraction;
	}

	private static boolean square(double halfX, double halfZ) {
		return Math.abs(halfX - halfZ) <= 1.0E-6D * Math.max(halfX, halfZ);
	}

	/**
	 * @param square whether to turn square-footprint boxes to face this box
	 * @return how onReachesTooFar the box, moved across, must rise to rest on top of this box, or NaN if it doesn't meet it above its start
	 */
	double rise(AABB box, double moveX, double moveZ, boolean square) {
		final ConvexSolid solid = this.solid();
		if (solid.isEmpty()) return Double.NaN;

		final double halfX = (box.maxX - box.minX) * 0.5D - EPSILON;
		final double halfZ = (box.maxZ - box.minZ) * 0.5D - EPSILON;
		if (halfX <= 0D || halfZ <= 0D) return Double.NaN;

		final double halfY = (box.maxY - box.minY) * 0.5D;
		final double centerX = (box.minX + box.maxX) * 0.5D - this.shiftX + moveX;
		final double centerY = (box.minY + box.maxY) * 0.5D - this.shiftY;
		final double centerZ = (box.minZ + box.maxZ) * 0.5D - this.shiftZ + moveZ;
		square &= square(halfX, halfZ);
		final double half = (halfX + halfZ) * 0.5D;
		final double[] axes = square ? solid.frameAxes : solid.axes;
		final double[] mins = square ? solid.frameMin : solid.min;
		final double[] maxes = square ? solid.frameMax : solid.max;
		double enter = -Double.MAX_VALUE;
		double exit = Double.MAX_VALUE;

		for (int i = 0, count = square ? solid.frameCount : solid.count; i < count; i++) {
			final double x = axes[i * 3];
			final double y = axes[i * 3 + 1];
			final double z = axes[i * 3 + 2];
			final double center = centerX * x + centerY * y + centerZ * z;
			final double radius = (square ? half * solid.frameSpread[i] : halfX * Math.abs(x) + halfZ * Math.abs(z)) + halfY * Math.abs(y);
			final double low = mins[i] - center - radius;
			final double high = maxes[i] - center + radius;
			if (Math.abs(y) < PARALLEL) {
				if (low >= 0D || high <= 0D) return Double.NaN;
				continue;
			}

			final double from = low / y;
			final double to = high / y;
			enter = Math.max(enter, Math.min(from, to));
			exit = Math.min(exit, Math.max(from, to));
			if (enter >= exit) return Double.NaN;
		}

		return exit > 0D ? exit : Double.NaN;
	}

	/**
	 * Sweeps an axis-aligned box into this box, as vanilla sweeps moves, turning square-footprint boxes to face this box.
	 *
	 * @param normal receives the normal of the face hit, when not null
	 * @return the fraction of the move at which the box touches this box, or NaN if it doesn't within the move or already overlaps it
	 */
	double along(AABB box, double moveX, double moveY, double moveZ, double @Nullable [] normal) {
		final ConvexSolid solid = this.solid();
		if (solid.isEmpty()) return Double.NaN;

		final boolean square = square((box.maxX - box.minX) * 0.5D, (box.maxZ - box.minZ) * 0.5D);
		final double set = this.sweep(solid, box, moveX, moveY, moveZ, normal, square);
		if (!square || !solid.turned || moveX != 0D || moveZ != 0D) return set;

		final double lying = this.sweep(solid, box, 0D, moveY, 0D, null, false);
		if (Double.isNaN(lying) || !Double.isNaN(set) && set <= lying) return set;

		if (normal != null) this.sweep(solid, box, 0D, moveY, 0D, normal, false);
		return lying;
	}

	private double sweep(ConvexSolid solid, AABB box, double moveX, double moveY, double moveZ, double @Nullable [] normal, boolean square) {
		final double centerX = (box.minX + box.maxX) * 0.5D - this.shiftX;
		final double centerY = (box.minY + box.maxY) * 0.5D - this.shiftY;
		final double centerZ = (box.minZ + box.maxZ) * 0.5D - this.shiftZ;
		final double halfX = (box.maxX - box.minX) * 0.5D;
		final double halfY = (box.maxY - box.minY) * 0.5D;
		final double halfZ = (box.maxZ - box.minZ) * 0.5D;
		final double half = (halfX + halfZ) * 0.5D;
		final double[] axes = square ? solid.frameAxes : solid.axes;
		final double[] mins = square ? solid.frameMin : solid.min;
		final double[] maxes = square ? solid.frameMax : solid.max;
		double enter = -Double.MAX_VALUE;
		double exit = Double.MAX_VALUE;
		double touch = -Double.MAX_VALUE;
		int entering = -1;
		double sign = 0D;

		for (int i = 0, count = square ? solid.frameCount : solid.count; i < count; i++) {
			final double x = axes[i * 3];
			final double y = axes[i * 3 + 1];
			final double z = axes[i * 3 + 2];
			final double center = centerX * x + centerY * y + centerZ * z;
			final double level = square ? solid.frameSpread[i] : Math.abs(x) + Math.abs(z);
			final double radius = (square ? half * level : halfX * Math.abs(x) + halfZ * Math.abs(z)) + halfY * Math.abs(y);
			final double skin = EPSILON * (level + Math.abs(y));
			final double low = mins[i] - center - radius;
			final double high = maxes[i] - center + radius;
			final double rate = x * moveX + y * moveY + z * moveZ;
			if (Math.abs(rate) < PARALLEL) {
				if (low + skin >= 0D || high - skin <= 0D) return Double.NaN;
				continue;
			}

			final double near = (rate > 0D ? low + skin : high - skin) / rate;
			if (near > enter) {
				enter = near;
				entering = i;
				sign = rate > 0D ? -1D : 1D;
			}

			touch = Math.max(touch, (rate > 0D ? low : high) / rate);
			exit = Math.min(exit, (rate > 0D ? high - skin : low + skin) / rate);
			if (enter >= exit) return Double.NaN;
		}

		if (entering < 0 || enter < 0D || enter > 1D || exit <= 0D) return Double.NaN;

		if (normal != null) {
			normal[0] = axes[entering * 3] * sign;
			normal[1] = axes[entering * 3 + 1] * sign;
			normal[2] = axes[entering * 3 + 2] * sign;
		}

		return Math.max(touch, 0D);
	}

	boolean intersects(AABB box) {
		final double halfX = (box.maxX - box.minX) * 0.5D;
		final double halfZ = (box.maxZ - box.minZ) * 0.5D;
		if (!square(halfX, halfZ)) return this.intersectsAround(box, 0D);

		final ConvexSolid solid = this.solid();
		if (solid.isEmpty()) return false;

		final double centerX = (box.minX + box.maxX) * 0.5D - this.shiftX;
		final double centerY = (box.minY + box.maxY) * 0.5D - this.shiftY;
		final double centerZ = (box.minZ + box.maxZ) * 0.5D - this.shiftZ;
		final double half = (halfX + halfZ) * 0.5D;
		final double halfY = (box.maxY - box.minY) * 0.5D;
		final double[] axes = solid.frameAxes;
		for (int i = 0; i < solid.frameCount; i++) {
			final double x = axes[i * 3];
			final double y = axes[i * 3 + 1];
			final double z = axes[i * 3 + 2];
			final double center = centerX * x + centerY * y + centerZ * z;
			final double radius = half * solid.frameSpread[i] + halfY * Math.abs(y);
			if (center + radius <= solid.frameMin[i] + EPSILON || center - radius >= solid.frameMax[i] - EPSILON) return false;
		}

		return true;
	}

	boolean intersectsAround(AABB box, double margin) {
		return this.intersectsAround(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, margin);
	}

	boolean intersectsAround(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, double margin) {
		final ConvexSolid solid = this.solid();
		if (solid.isEmpty()) return false;
		final double centerX = (minX + maxX) * 0.5D - this.shiftX;
		final double centerY = (minY + maxY) * 0.5D - this.shiftY;
		final double centerZ = (minZ + maxZ) * 0.5D - this.shiftZ;
		final double halfX = (maxX - minX) * 0.5D + margin;
		final double halfY = (maxY - minY) * 0.5D;
		final double halfZ = (maxZ - minZ) * 0.5D + margin;
		final double[] axes = solid.axes;

		for (int i = 0; i < solid.count; i++) {
			final double x = axes[i * 3];
			final double y = axes[i * 3 + 1];
			final double z = axes[i * 3 + 2];
			final double center = centerX * x + centerY * y + centerZ * z;
			final double radius = halfX * Math.abs(x) + halfY * Math.abs(y) + halfZ * Math.abs(z);
			if (center + radius <= solid.min[i] + EPSILON || center - radius >= solid.max[i] - EPSILON) return false;
		}

		return true;
	}

	// FIXME (name): does this require being level?
	boolean isTurnedAndLevel() {
		return this.solid().turned;
	}

	boolean meets(OrientedBox other) {
		final ConvexSolid first = this.solid();
		final ConvexSolid second = other.solid();
		if (first.isEmpty() || second.isEmpty()) return false;

		for (int i = 0; i < first.normals.length; i += 3) {
			if (parts(first, this, second, other, first.normals[i], first.normals[i + 1], first.normals[i + 2])) return false;
		}

		for (int i = 0; i < second.normals.length; i += 3) {
			if (parts(first, this, second, other, second.normals[i], second.normals[i + 1], second.normals[i + 2])) return false;
		}

		for (int i = 0; i < first.edges.length; i += 3) {
			for (int j = 0; j < second.edges.length; j += 3) {
				final double x = first.edges[i + 1] * second.edges[j + 2] - first.edges[i + 2] * second.edges[j + 1];
				final double y = first.edges[i + 2] * second.edges[j] - first.edges[i] * second.edges[j + 2];
				final double z = first.edges[i] * second.edges[j + 1] - first.edges[i + 1] * second.edges[j];
				final double length = Math.sqrt(x * x + y * y + z * z);
				if (length > 1.0E-9D && parts(first, this, second, other, x / length, y / length, z / length)) return false;
			}
		}

		return true;
	}

	private static boolean parts(ConvexSolid first, OrientedBox firstBox, ConvexSolid second, OrientedBox secondBox, double x, double y, double z) {
		final double firstShift = (firstBox.shiftX - secondBox.shiftX) * x
			+ (firstBox.shiftY - secondBox.shiftY) * y
			+ (firstBox.shiftZ - secondBox.shiftZ) * z;
		double firstMin = Double.MAX_VALUE;
		double firstMax = -Double.MAX_VALUE;
		for (int i = 0; i < first.vertices.length; i += 3) {
			final double along = first.vertices[i] * x + first.vertices[i + 1] * y + first.vertices[i + 2] * z + firstShift;
			firstMin = Math.min(firstMin, along);
			firstMax = Math.max(firstMax, along);
		}

		double secondMin = Double.MAX_VALUE;
		double secondMax = -Double.MAX_VALUE;
		for (int i = 0; i < second.vertices.length; i += 3) {
			final double along = second.vertices[i] * x + second.vertices[i + 1] * y + second.vertices[i + 2] * z;
			secondMin = Math.min(secondMin, along);
			secondMax = Math.max(secondMax, along);
		}

		return firstMax <= secondMin + EPSILON || secondMax <= firstMin + EPSILON;
	}

	@Override
	public boolean equals(Object object) {
		if (this == object) return true;
		if (!(object instanceof OrientedBox other)) return false;
		return this.centerX == other.centerX && this.centerY == other.centerY && this.centerZ == other.centerZ
			&& this.halfX == other.halfX && this.halfY == other.halfY && this.halfZ == other.halfZ
			&& Arrays.equals(this.axes, other.axes) && Objects.equals(this.maxBounds, other.maxBounds);
	}

	@Override
	public int hashCode() {
		int hash = Double.hashCode(this.centerX);
		hash = 31 * hash + Double.hashCode(this.centerY);
		hash = 31 * hash + Double.hashCode(this.centerZ);
		hash = 31 * hash + Double.hashCode(this.halfX);
		hash = 31 * hash + Double.hashCode(this.halfY);
		hash = 31 * hash + Double.hashCode(this.halfZ);
		hash = 31 * hash + Arrays.hashCode(this.axes);
		return 31 * hash + Objects.hashCode(this.maxBounds);
	}
}
