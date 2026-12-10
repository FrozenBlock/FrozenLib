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

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class ShapeBoxes {
	private static final int LIMIT = 8192;
	private static final Map<VoxelShape, float[]> BOXES = new ConcurrentHashMap<>();

	/**
	 * @return the shape's boxes, as {minX, minY, minZ, maxX, maxY, maxZ} for each
	 */
	public static float[] of(VoxelShape shape) {
		final float[] known = BOXES.get(shape);
		if (known != null) return known;

		final List<AABB> boxes = shape.toAabbs();
		final float[] flat = new float[boxes.size() * 6];
		for (int i = 0; i < boxes.size(); i++) {
			final AABB box = boxes.get(i);
			flat[i * 6] = (float) box.minX;
			flat[i * 6 + 1] = (float) box.minY;
			flat[i * 6 + 2] = (float) box.minZ;
			flat[i * 6 + 3] = (float) box.maxX;
			flat[i * 6 + 4] = (float) box.maxY;
			flat[i * 6 + 5] = (float) box.maxZ;
		}
		if (BOXES.size() >= LIMIT) BOXES.clear();
		BOXES.put(shape, flat);

		return flat;
	}
}
