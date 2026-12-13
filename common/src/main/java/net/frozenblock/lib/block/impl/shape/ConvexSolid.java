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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

final class ConvexSolid {
	static final ConvexSolid EMPTY = new ConvexSolid(new double[0], new double[0], new double[0], 1D, 0D);
	private static final double TOLERANCE = 1.0E-9D;
	final double[] vertices;
	final double[] normals;
	final double[] edges;
	final double[] axes;
	final double[] min;
	final double[] max;
	final int count;
	final boolean turned;
	final double[] frameAxes;
	final double[] frameMin;
	final double[] frameMax;
	final double[] frameSpread;
	final int frameCount;

	private ConvexSolid(double[] vertices, double[] normals, double[] edges, double frameX, double frameZ) {
		this.vertices = vertices;
		this.normals = normals;
		this.edges = edges;
		this.axes = vertices.length == 0 ? new double[0] : boxAxes(normals, edges);
		this.count = this.axes.length / 3;
		this.min = new double[this.count];
		this.max = new double[this.count];
		spans(vertices, this.axes, this.min, this.max);
		this.turned = Math.abs(frameX) > TOLERANCE && Math.abs(frameZ) > TOLERANCE;
		final DoubleArrayList frame = new DoubleArrayList();
		if (vertices.length > 0) {
			add(frame, frameX, 0D, frameZ);
			add(frame, 0D, 1D, 0D);
			add(frame, -frameZ, 0D, frameX);
			for (int i = 0; i < normals.length; i += 3) add(frame, normals[i], normals[i + 1], normals[i + 2]);
			for (int i = 0; i < edges.length; i += 3) {
				cross(frame, frameX, 0D, frameZ, edges, i);
				cross(frame, 0D, 1D, 0D, edges, i);
				cross(frame, -frameZ, 0D, frameX, edges, i);
			}
		}
		this.frameAxes = frame.toDoubleArray();
		this.frameCount = this.frameAxes.length / 3;
		this.frameMin = new double[this.frameCount];
		this.frameMax = new double[this.frameCount];
		spans(vertices, this.frameAxes, this.frameMin, this.frameMax);
		this.frameSpread = new double[this.frameCount];
		for (int i = 0; i < this.frameCount; i++) {
			final double x = this.frameAxes[i * 3];
			final double z = this.frameAxes[i * 3 + 2];
			this.frameSpread[i] = Math.abs(x * frameX + z * frameZ) + Math.abs(z * frameX - x * frameZ);
		}
	}

	private static void spans(double[] vertices, double[] axes, double[] min, double[] max) {
		for (int i = 0; i < min.length; i++) {
			double low = Double.MAX_VALUE;
			double high = -Double.MAX_VALUE;
			for (int vertex = 0; vertex < vertices.length; vertex += 3) {
				final double along = vertices[vertex] * axes[i * 3] + vertices[vertex + 1] * axes[i * 3 + 1] + vertices[vertex + 2] * axes[i * 3 + 2];
				low = Math.min(low, along);
				high = Math.max(high, along);
			}
			min[i] = low;
			max[i] = high;
		}
	}

	private static void cross(DoubleArrayList directions, double x, double y, double z, double[] edges, int at) {
		add(directions, y * edges[at + 2] - z * edges[at + 1], z * edges[at] - x * edges[at + 2], x * edges[at + 1] - y * edges[at]);
	}

	boolean isEmpty() {
		return this.vertices.length == 0;
	}

	static ConvexSolid of(OrientedBox box) {
		final double[] corners = new double[24];
		for (int corner = 0; corner < 8; corner++) {
			for (int axis = 0; axis < 3; axis++) corners[corner * 3 + axis] = box.corner(corner, axis);
		}

		int level = 0;
		double flattest = -1D;
		for (int axis = 0; axis < 3; axis++) {
			final double flat = box.axes[axis * 3] * box.axes[axis * 3] + box.axes[axis * 3 + 2] * box.axes[axis * 3 + 2];
			if (flat > flattest + TOLERANCE) {
				flattest = flat;
				level = axis;
			}
		}

		final double length = Math.sqrt(flattest);
		final double frameX = length < 1.0E-6D ? 1D : box.axes[level * 3] / length;
		final double frameZ = length < 1.0E-6D ? 0D : box.axes[level * 3 + 2] / length;
		final AABB limit = box.maxBounds;
		if (limit == null || inside(corners, limit)) {
			final double[] directions = Arrays.copyOf(box.axes, 9);
			return new ConvexSolid(corners, directions, directions, frameX, frameZ);
		}

		final double[][] planes = new double[12][];
		for (int axis = 0; axis < 3; axis++) {
			final double x = box.axes[axis * 3];
			final double y = box.axes[axis * 3 + 1];
			final double z = box.axes[axis * 3 + 2];
			final double half = axis == 0 ? box.halfX : axis == 1 ? box.halfY : box.halfZ;
			final double center = x * box.centerX + y * box.centerY + z * box.centerZ;
			planes[axis * 2] = new double[]{x, y, z, center + half};
			planes[axis * 2 + 1] = new double[]{-x, -y, -z, half - center};
		}
		planes[6] = new double[]{1D, 0D, 0D, limit.maxX};
		planes[7] = new double[]{-1D, 0D, 0D, -limit.minX};
		planes[8] = new double[]{0D, 1D, 0D, limit.maxY};
		planes[9] = new double[]{0D, -1D, 0D, -limit.minY};
		planes[10] = new double[]{0D, 0D, 1D, limit.maxZ};
		planes[11] = new double[]{0D, 0D, -1D, -limit.minZ};

		final double[] vertices = vertices(planes);
		if (vertices.length < 12) return EMPTY;

		final boolean[] faces = new boolean[planes.length];
		final DoubleArrayList normals = new DoubleArrayList();
		for (int i = 0; i < planes.length; i++) {
			faces[i] = touching(planes[i], null, vertices) >= 3;
			if (faces[i]) add(normals, planes[i][0], planes[i][1], planes[i][2]);
		}

		final DoubleArrayList edges = new DoubleArrayList();
		for (int i = 0; i < planes.length; i++) {
			for (int j = i + 1; j < planes.length; j++) {
				if (!faces[i] || !faces[j] || touching(planes[i], planes[j], vertices) < 2) continue;
				final double[] first = planes[i];
				final double[] second = planes[j];
				add(edges, first[1] * second[2] - first[2] * second[1], first[2] * second[0] - first[0] * second[2], first[0] * second[1] - first[1] * second[0]);
			}
		}

		return new ConvexSolid(vertices, normals.toDoubleArray(), edges.toDoubleArray(), frameX, frameZ);
	}

	private static boolean inside(double[] corners, AABB limit) {
		for (int i = 0; i < corners.length; i += 3) {
			if (corners[i] < limit.minX - TOLERANCE || corners[i] > limit.maxX + TOLERANCE) return false;
			if (corners[i + 1] < limit.minY - TOLERANCE || corners[i + 1] > limit.maxY + TOLERANCE) return false;
			if (corners[i + 2] < limit.minZ - TOLERANCE || corners[i + 2] > limit.maxZ + TOLERANCE) return false;
		}
		return true;
	}

	private static double[] vertices(double[][] planes) {
		final List<double[]> found = new ArrayList<>();
		for (int i = 0; i < planes.length; i++) {
			for (int j = i + 1; j < planes.length; j++) {
				for (int k = j + 1; k < planes.length; k++) {
					final double[] point = meet(planes[i], planes[j], planes[k]);
					if (point != null && within(planes, point) && !seen(found, point)) found.add(point);
				}
			}
		}

		final double[] vertices = new double[found.size() * 3];
		for (int i = 0; i < found.size(); i++) System.arraycopy(found.get(i), 0, vertices, i * 3, 3);
		return vertices;
	}

	private static double @Nullable [] meet(double[] a, double[] b, double[] c) {
		final double bcX = b[1] * c[2] - b[2] * c[1];
		final double bcY = b[2] * c[0] - b[0] * c[2];
		final double bcZ = b[0] * c[1] - b[1] * c[0];
		final double determinant = a[0] * bcX + a[1] * bcY + a[2] * bcZ;
		if (Math.abs(determinant) < 1.0E-12D) return null;

		final double caX = c[1] * a[2] - c[2] * a[1];
		final double caY = c[2] * a[0] - c[0] * a[2];
		final double caZ = c[0] * a[1] - c[1] * a[0];
		final double abX = a[1] * b[2] - a[2] * b[1];
		final double abY = a[2] * b[0] - a[0] * b[2];
		final double abZ = a[0] * b[1] - a[1] * b[0];
		return new double[]{
			(a[3] * bcX + b[3] * caX + c[3] * abX) / determinant,
			(a[3] * bcY + b[3] * caY + c[3] * abY) / determinant,
			(a[3] * bcZ + b[3] * caZ + c[3] * abZ) / determinant
		};
	}

	private static boolean within(double[][] planes, double[] point) {
		for (double[] plane : planes) {
			if (plane[0] * point[0] + plane[1] * point[1] + plane[2] * point[2] > plane[3] + TOLERANCE) return false;
		}
		return true;
	}

	private static boolean seen(List<double[]> found, double[] point) {
		for (double[] other : found) {
			if (Math.abs(other[0] - point[0]) <= TOLERANCE && Math.abs(other[1] - point[1]) <= TOLERANCE && Math.abs(other[2] - point[2]) <= TOLERANCE) return true;
		}
		return false;
	}

	private static int touching(double[] plane, double @Nullable [] other, double[] vertices) {
		int touching = 0;
		for (int i = 0; i < vertices.length; i += 3) {
			if (Math.abs(plane[0] * vertices[i] + plane[1] * vertices[i + 1] + plane[2] * vertices[i + 2] - plane[3]) > TOLERANCE) continue;
			if (other != null && Math.abs(other[0] * vertices[i] + other[1] * vertices[i + 1] + other[2] * vertices[i + 2] - other[3]) > TOLERANCE) continue;
			touching++;
		}
		return touching;
	}

	private static double[] boxAxes(double[] normals, double[] edges) {
		final DoubleArrayList axes = new DoubleArrayList();
		add(axes, 1D, 0D, 0D);
		add(axes, 0D, 1D, 0D);
		add(axes, 0D, 0D, 1D);
		for (int i = 0; i < normals.length; i += 3) add(axes, normals[i], normals[i + 1], normals[i + 2]);
		for (int i = 0; i < edges.length; i += 3) {
			add(axes, 0D, -edges[i + 2], edges[i + 1]);
			add(axes, edges[i + 2], 0D, -edges[i]);
			add(axes, -edges[i + 1], edges[i], 0D);
		}
		return axes.toDoubleArray();
	}

	private static void add(DoubleArrayList directions, double x, double y, double z) {
		final double length = Math.sqrt(x * x + y * y + z * z);
		if (length < TOLERANCE) return;

		final double unitX = x / length;
		final double unitY = y / length;
		final double unitZ = z / length;
		for (int i = 0; i < directions.size(); i += 3) {
			if (Math.abs(directions.getDouble(i) * unitX + directions.getDouble(i + 1) * unitY + directions.getDouble(i + 2) * unitZ) > 1D - TOLERANCE) return;
		}

		directions.add(unitX);
		directions.add(unitY);
		directions.add(unitZ);
	}
}
