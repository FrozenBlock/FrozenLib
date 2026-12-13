package net.frozenblock.lib.block.impl.shape;

import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class LoadedBlockShapeFeatures {
	private static boolean HAS_LARGE_SHAPES = false;
	private static boolean HAS_DIAGONAL_COLLISIONS = false;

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

	public static void resetLoadedFeatures() {
		HAS_LARGE_SHAPES = false;
		HAS_DIAGONAL_COLLISIONS = false;
	}
}
