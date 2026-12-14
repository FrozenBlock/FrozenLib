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

package net.frozenblock.lib.block.impl.shape.feature;

import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class LoadedBlockShapeFeatures {
	private static boolean HAS_LARGE_SHAPES = false;
	private static boolean HAS_DIAGONAL_COLLISIONS = false;
	private static boolean HAS_FLUID_FILLERS = false;
	private static Reach REACH = Reach.NONE;

	public static void setHasLargeShapes(boolean hasLargeShapes) {
		HAS_LARGE_SHAPES = hasLargeShapes;
	}

	public static boolean hasLargeShapes() {
		return HAS_LARGE_SHAPES;
	}

	public static void setHasDiagonalCollisions(boolean hasDiagonalCollisions) {
		HAS_DIAGONAL_COLLISIONS = hasDiagonalCollisions;
	}

	public static boolean hasDiagonalCollisions() {
		return HAS_DIAGONAL_COLLISIONS;
	}

	public static void setHasFluidFillers(boolean hasFluidFillers) {
		HAS_FLUID_FILLERS = hasFluidFillers;
	}

	public static boolean hasFluidFillers() {
		return HAS_FLUID_FILLERS;
	}

	public static void setReach(Reach reach) {
		REACH = reach;
	}

	public static Reach getReach() {
		return REACH;
	}

	public static void resetLoadedFeatures() {
		HAS_LARGE_SHAPES = false;
		HAS_DIAGONAL_COLLISIONS = false;
		HAS_FLUID_FILLERS = false;
		REACH = Reach.NONE;
	}
}
