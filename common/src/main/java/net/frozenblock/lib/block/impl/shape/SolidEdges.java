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
import java.util.Comparator;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.ApiStatus;

/**
 * Finds the edges of the solid a set of boxes forms: the lines where its surface bends. Edges buried inside the solid or lying flat
 * across touching boxes are left out.
 */
@ApiStatus.Internal
@UtilityClass
final class SolidEdges {
	private static final double DISTANCE = 1.0E-7D;
	private static final double PARALLEL = 1.0E-9D;
	private static final double ANGLE = 1.0E-6D;
	private static final double TURN = Math.PI * 2D;

	static double[] of(OrientedBox[] boxes) {
		final double[][] solids = new double[boxes.length][];
		final AABB[] bounds = new AABB[boxes.length];
		for (int i = 0; i < boxes.length; i++) {
			solids[i] = planes(boxes[i]);
			bounds[i] = boxes[i].bounds().inflate(DISTANCE);
		}

		final Lines lines = new Lines();
		final double[] dir = new double[3];
		final double[] point = new double[3];
		for (int a = 0; a < solids.length; a++) {
			final int planes = solids[a].length / 4;
			for (int i = 0; i < planes; i++) {
				for (int j = i + 1; j < planes; j++) line(solids, a, i, a, j, dir, point, lines);
				for (int b = a + 1; b < solids.length; b++) {
					if (!bounds[a].intersects(bounds[b])) continue;

					for (int j = 0; j < solids[b].length / 4; j++) line(solids, a, i, b, j, dir, point, lines);
				}
			}
		}
		return lines.segments();
	}

	private static double[] planes(OrientedBox box) {
		final double[] planes = new double[box.maxBounds == null ? 24 : 48];

		for (int axis = 0; axis < 3; axis++) {
			final double x = box.axes[axis * 3];
			final double y = box.axes[axis * 3 + 1];
			final double z = box.axes[axis * 3 + 2];
			final double length = Math.sqrt(x * x + y * y + z * z);
			final double half = axis == 0 ? box.halfX : axis == 1 ? box.halfY : box.halfZ;
			final double center = (x * box.centerX + y * box.centerY + z * box.centerZ) / length;
			set(planes, axis * 2, x / length, y / length, z / length, center + half);
			set(planes, axis * 2 + 1, -x / length, -y / length, -z / length, -center + half);
		}

		if (box.maxBounds != null) {
			set(planes, 6, 1D, 0D, 0D, box.maxBounds.maxX);
			set(planes, 7, -1D, 0D, 0D, -box.maxBounds.minX);
			set(planes, 8, 0D, 1D, 0D, box.maxBounds.maxY);
			set(planes, 9, 0D, -1D, 0D, -box.maxBounds.minY);
			set(planes, 10, 0D, 0D, 1D, box.maxBounds.maxZ);
			set(planes, 11, 0D, 0D, -1D, -box.maxBounds.minZ);
		}

		return planes;
	}

	private static void set(double[] planes, int plane, double x, double y, double z, double distance) {
		planes[plane * 4] = x;
		planes[plane * 4 + 1] = y;
		planes[plane * 4 + 2] = z;
		planes[plane * 4 + 3] = distance;
	}

	private static void line(double[][] solids, int a, int i, int b, int j, double[] dir, double[] point, Lines lines) {
		final double[] first = solids[a];
		final double[] second = solids[b];
		final double ax = first[i * 4];
		final double ay = first[i * 4 + 1];
		final double az = first[i * 4 + 2];
		final double ad = first[i * 4 + 3];
		final double bx = second[j * 4];
		final double by = second[j * 4 + 1];
		final double bz = second[j * 4 + 2];
		final double bd = second[j * 4 + 3];
		double dx = ay * bz - az * by;
		double dy = az * bx - ax * bz;
		double dz = ax * by - ay * bx;
		final double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (length < PARALLEL) return;

		dx /= length;
		dy /= length;
		dz /= length;

		final double cos = ax * bx + ay * by + az * bz;
		final double scale = 1D / (1D - cos * cos);
		final double firstWeight = (ad - bd * cos) * scale;
		final double secondWeight = (bd - ad * cos) * scale;
		dir[0] = dx;
		dir[1] = dy;
		dir[2] = dz;
		point[0] = firstWeight * ax + secondWeight * bx;
		point[1] = firstWeight * ay + secondWeight * by;
		point[2] = firstWeight * az + secondWeight * bz;

		final double[] range = {-Double.MAX_VALUE, Double.MAX_VALUE};
		if (!clip(first, i, a == b ? j : -1, dir, point, range)) return;
		if (a != b && !clip(second, j, -1, dir, point, range)) return;
		if (range[1] - range[0] <= DISTANCE) return;

		final DoubleArrayList cuts = new DoubleArrayList();
		cuts.add(range[0]);
		for (double[] solid : solids) {
			for (int plane = 0; plane < solid.length / 4; plane++) {
				final double along = solid[plane * 4] * dx + solid[plane * 4 + 1] * dy + solid[plane * 4 + 2] * dz;
				if (Math.abs(along) < PARALLEL) continue;

				final double at = (solid[plane * 4 + 3] - (solid[plane * 4] * point[0] + solid[plane * 4 + 1] * point[1] + solid[plane * 4 + 2] * point[2])) / along;
				if (at > range[0] + DISTANCE && at < range[1] - DISTANCE) cuts.add(at);
			}
		}

		cuts.add(range[1]);
		final double[] sorted = cuts.toDoubleArray();
		Arrays.sort(sorted);
		for (int piece = 0; piece + 1 < sorted.length; piece++) {
			final double from = sorted[piece];
			final double to = sorted[piece + 1];
			if (to - from <= DISTANCE) continue;

			final double middle = (from + to) * 0.5D;
			if (bends(solids, point[0] + dx * middle, point[1] + dy * middle, point[2] + dz * middle, dx, dy, dz)) lines.add(dx, dy, dz, point, from, to);
		}
	}

	private static boolean clip(double[] solid, int own, int other, double[] dir, double[] point, double[] range) {
		for (int plane = 0; plane < solid.length / 4; plane++) {
			if (plane == own || plane == other) continue;

			final double nx = solid[plane * 4];
			final double ny = solid[plane * 4 + 1];
			final double nz = solid[plane * 4 + 2];
			final double along = nx * dir[0] + ny * dir[1] + nz * dir[2];
			final double room = solid[plane * 4 + 3] - (nx * point[0] + ny * point[1] + nz * point[2]);
			if (Math.abs(along) < PARALLEL) {
				if (room < -DISTANCE) return false;
				continue;
			}

			final double at = room / along;
			if (along > 0D) {
				range[1] = Math.min(range[1], at);
			} else {
				range[0] = Math.max(range[0], at);
			}
			if (range[0] >= range[1]) return false;
		}

		return true;
	}

	private static boolean bends(double[][] solids, double x, double y, double z, double dx, double dy, double dz) {
		final double sideX;
		final double sideY;
		final double sideZ;
		if (Math.abs(dx) < 0.9D) {
			final double length = Math.sqrt(dz * dz + dy * dy);
			sideX = 0D;
			sideY = dz / length;
			sideZ = -dy / length;
		} else {
			final double length = Math.sqrt(dz * dz + dx * dx);
			sideX = -dz / length;
			sideY = 0D;
			sideZ = dx / length;
		}

		final double upX = dy * sideZ - dz * sideY;
		final double upY = dz * sideX - dx * sideZ;
		final double upZ = dx * sideY - dy * sideX;

		final DoubleArrayList arcs = new DoubleArrayList();
		for (double[] solid : solids) {
			double start = 0D;
			double length = TURN;
			boolean inside = true;
			for (int plane = 0; plane < solid.length / 4 && inside; plane++) {
				final double nx = solid[plane * 4];
				final double ny = solid[plane * 4 + 1];
				final double nz = solid[plane * 4 + 2];
				final double distance = nx * x + ny * y + nz * z - solid[plane * 4 + 3];
				if (distance > DISTANCE) {
					inside = false;
				} else if (distance >= -DISTANCE && Math.abs(nx * dx + ny * dy + nz * dz) < ANGLE) {
					final double facing = Math.atan2(nx * upX + ny * upY + nz * upZ, nx * sideX + ny * sideY + nz * sideZ);
					final double[] kept = overlap(start, length, facing + Math.PI * 0.5D, Math.PI);
					start = kept[0];
					length = kept[1];
					if (length <= ANGLE) inside = false;
				}
			}
			if (!inside) continue;
			if (length >= TURN - ANGLE) return false;

			arcs.add(start);
			arcs.add(length);
		}
		if (arcs.isEmpty()) return false;

		return !coversAllOrHalf(arcs.toDoubleArray());
	}

	/**
	 * @return the overlap of two arcs as {start, length}; each arc spans at most half the circle or all of it
	 */
	private static double[] overlap(double firstStart, double firstLength, double secondStart, double secondLength) {
		if (firstLength >= TURN) return new double[]{normalize(secondStart), secondLength};

		final double offset = normalize(secondStart - firstStart);
		double from = Math.max(0D, offset);
		double to = Math.min(firstLength, offset + secondLength);
		if (to - from <= ANGLE) {
			from = Math.max(0D, offset - TURN);
			to = Math.min(firstLength, offset + secondLength - TURN);
		}
		if (to - from <= ANGLE) return new double[]{0D, 0D};

		return new double[]{normalize(firstStart + from), to - from};
	}

	private static boolean coversAllOrHalf(double[] arcs) {
		final List<double[]> pieces = new ArrayList<>();
		for (int i = 0; i < arcs.length; i += 2) {
			final double start = normalize(arcs[i]);
			final double end = start + arcs[i + 1];
			if (end > TURN) {
				pieces.add(new double[]{start, TURN});
				pieces.add(new double[]{0D, end - TURN});
			} else {
				pieces.add(new double[]{start, end});
			}
		}
		pieces.sort(Comparator.comparingDouble(doubles -> doubles[0]));

		final List<double[]> merged = new ArrayList<>();
		for (double[] piece : pieces) {
			final double[] last = merged.isEmpty() ? null : merged.getLast();
			if (last != null && piece[0] <= last[1] + ANGLE) {
				last[1] = Math.max(last[1], piece[1]);
			} else {
				merged.add(piece.clone());
			}
		}

		if (merged.size() > 1 && merged.getFirst()[0] <= ANGLE && merged.getLast()[1] >= TURN - ANGLE) {
			merged.getFirst()[0] = merged.getLast()[0] - TURN;
			merged.removeLast();
		}

		double covered = 0D;
		for (double[] piece : merged) covered += piece[1] - piece[0];
		if (covered >= TURN - ANGLE) return true;

		return merged.size() == 1 && Math.abs(covered - Math.PI) <= ANGLE;
	}

	private static double normalize(double angle) {
		final double turned = angle % TURN;
		return turned < 0D ? turned + TURN : turned;
	}

	private static final class Lines {
		private final List<double[]> lines = new ArrayList<>();
		private final List<DoubleArrayList> spans = new ArrayList<>();

		private void add(double dx, double dy, double dz, double[] point, double from, double to) {
			double x = dx;
			double y = dy;
			double z = dz;
			double start = from;
			double end = to;
			final double largest = Math.abs(x) >= Math.abs(y) && Math.abs(x) >= Math.abs(z) ? x : Math.abs(y) >= Math.abs(z) ? y : z;
			if (largest < 0D) {
				x = -x;
				y = -y;
				z = -z;
				start = -to;
				end = -from;
			}

			final double along = point[0] * x + point[1] * y + point[2] * z;
			final double footX = point[0] - x * along;
			final double footY = point[1] - y * along;
			final double footZ = point[2] - z * along;
			start += along;
			end += along;
			for (int i = 0; i < this.lines.size(); i++) {
				final double[] line = this.lines.get(i);
				if (line[0] * x + line[1] * y + line[2] * z < 1D - ANGLE) continue;

				final double gapX = line[3] - footX;
				final double gapY = line[4] - footY;
				final double gapZ = line[5] - footZ;
				if (gapX * gapX + gapY * gapY + gapZ * gapZ > DISTANCE * DISTANCE * 100D) continue;

				this.spans.get(i).add(start);
				this.spans.get(i).add(end);
				return;
			}

			this.lines.add(new double[]{x, y, z, footX, footY, footZ});
			final DoubleArrayList span = new DoubleArrayList();
			span.add(start);
			span.add(end);
			this.spans.add(span);
		}

		private double[] segments() {
			final DoubleArrayList out = new DoubleArrayList();
			for (int i = 0; i < this.lines.size(); i++) {
				final double[] line = this.lines.get(i);
				final double[] span = this.spans.get(i).toDoubleArray();
				final Integer[] order = new Integer[span.length / 2];
				for (int k = 0; k < order.length; k++) order[k] = k;
				Arrays.sort(order, Comparator.comparingDouble(integer -> span[integer * 2]));

				double from = Double.NaN;
				double to = Double.NaN;
				for (int k : order) {
					final double start = span[k * 2];
					final double end = span[k * 2 + 1];
					if (!Double.isNaN(to) && start <= to + DISTANCE * 10D) {
						to = Math.max(to, end);
						continue;
					}

					if (!Double.isNaN(from)) emit(out, line, from, to);
					from = start;
					to = end;
				}

				if (!Double.isNaN(from)) emit(out, line, from, to);
			}

			return out.toDoubleArray();
		}

		private static void emit(DoubleArrayList out, double[] line, double from, double to) {
			out.add(line[3] + line[0] * from);
			out.add(line[4] + line[1] * from);
			out.add(line[5] + line[2] * from);
			out.add(line[3] + line[0] * to);
			out.add(line[4] + line[1] * to);
			out.add(line[5] + line[2] * to);
		}
	}
}
