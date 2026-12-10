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

package net.frozenblock.lib.embedding.impl.client;

import lombok.experimental.UtilityClass;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import org.jetbrains.annotations.ApiStatus;

/**
 * Allocation-free tests of whether a rectangle lies inside a union of rectangles.
 */
@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class Coverage {
	private static final float EDGE = 1.0E-4F;
	private static final int[] PLANE_A = {1, 0, 0};
	private static final int[] PLANE_B = {2, 2, 1};

	public static int planeA(int axis) {
		return PLANE_A[axis];
	}

	public static int planeB(int axis) {
		return PLANE_B[axis];
	}

	public static float pick(int axis, float x, float y, float z) {
		return axis == 0 ? x : axis == 1 ? y : z;
	}

	/**
	 * @param rects rectangles packed as {minA, minB, maxA, maxB}
	 */
	public static boolean rects(float minA, float minB, float maxA, float maxB, float[] rects) {
		return rects(minA, minB, maxA, maxB, rects, 0);
	}

	/**
	 * @param boxes boxes packed as {minX, minY, minZ, maxX, maxY, maxZ}; uses the first {@code count} that cross {@code probe} on
	 * {@code axis}, projected onto axes {@code a} and {@code b}
	 */
	public static boolean boxes(float minA, float minB, float maxA, float maxB, float[] boxes, int count, int a, int b, int axis, float probe) {
		return boxes(minA, minB, maxA, maxB, boxes, 0, count * 6, a, b, axis, probe);
	}

	private static boolean rects(float minA, float minB, float maxA, float maxB, float[] rects, int from) {
		for (int i = from; i < rects.length; i += 4) {
			final float rectMinA = rects[i];
			final float rectMinB = rects[i + 1];
			final float rectMaxA = rects[i + 2];
			final float rectMaxB = rects[i + 3];
			if (rectMinA >= maxA - EDGE || rectMaxA <= minA + EDGE || rectMinB >= maxB - EDGE || rectMaxB <= minB + EDGE) continue;

			final int next = i + 4;
			if (rectMinB > minB + EDGE && !rects(minA, minB, maxA, rectMinB, rects, next)) return false;
			if (rectMaxB < maxB - EDGE && !rects(minA, rectMaxB, maxA, maxB, rects, next)) return false;
			final float fromB = Math.max(minB, rectMinB);
			final float toB = Math.min(maxB, rectMaxB);
			if (rectMinA > minA + EDGE && !rects(minA, fromB, rectMinA, toB, rects, next)) return false;
			return rectMaxA >= maxA - EDGE || rects(rectMaxA, fromB, maxA, toB, rects, next);
		}
		return false;
	}

	private static boolean boxes(float minA, float minB, float maxA, float maxB, float[] boxes, int from, int end, int a, int b, int axis, float probe) {
		for (int i = from; i < end; i += 6) {
			if (boxes[i + axis] >= probe || boxes[i + 3 + axis] <= probe) continue;
			final float boxMinA = boxes[i + a];
			final float boxMinB = boxes[i + b];
			final float boxMaxA = boxes[i + 3 + a];
			final float boxMaxB = boxes[i + 3 + b];
			if (boxMinA >= maxA - EDGE || boxMaxA <= minA + EDGE || boxMinB >= maxB - EDGE || boxMaxB <= minB + EDGE) continue;

			final int next = i + 6;
			if (boxMinB > minB + EDGE && !boxes(minA, minB, maxA, boxMinB, boxes, next, end, a, b, axis, probe)) return false;
			if (boxMaxB < maxB - EDGE && !boxes(minA, boxMaxB, maxA, maxB, boxes, next, end, a, b, axis, probe)) return false;
			final float fromB = Math.max(minB, boxMinB);
			final float toB = Math.min(maxB, boxMaxB);
			if (boxMinA > minA + EDGE && !boxes(minA, fromB, boxMinA, toB, boxes, next, end, a, b, axis, probe)) return false;
			return boxMaxA >= maxA - EDGE || boxes(boxMaxA, fromB, maxA, toB, boxes, next, end, a, b, axis, probe);
		}
		return false;
	}
}
