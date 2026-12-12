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

package net.frozenblock.lib.block.impl.shape.mod_compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class ShapeCompat {
	private static final @Nullable MethodHandle LITHIUM_PATH_TYPES = find(
		"net.caffeinemc.mods.lithium.common.ai.pathing.BlockStatePathingCache",
		"lithium$initializePathNodeTypeCache"
	);
	private static final @Nullable MethodHandle MOONRISE_SHAPE_CACHE = findShapeCache();

	static void refresh(List<BlockState> states) {
		final MethodHandle pathTypes = LITHIUM_PATH_TYPES;
		if (pathTypes == null) return;

		for (BlockState state : states) {
			try {
				pathTypes.invoke(state);
			} catch (Throwable throwable) {
				FrozenLibConstants.LOGGER.warn("Could not update Lithium's path node type for {}", state, throwable);
			}
		}
	}

	/**
	 * Fills Moonrise's collision caches for a shape it wouldn't fill itself.
	 */
	static void cache(VoxelShape shape) {
		final MethodHandle cache = MOONRISE_SHAPE_CACHE;
		if (cache == null) return;

		try {
			cache.invoke(shape);
		} catch (Throwable throwable) {
			FrozenLibConstants.LOGGER.warn("Could not fill Moonrise's caches for {}", shape, throwable);
		}
	}

	private static @Nullable MethodHandle findShapeCache() {
		try {
			return MethodHandles.publicLookup().findVirtual(VoxelShape.class, "moonrise$initCache", MethodType.methodType(void.class));
		} catch (ReflectiveOperationException | LinkageError exception) {
			return null;
		}
	}

	private static @Nullable MethodHandle find(String owner, String method) {
		try {
			final Class<?> type = Class.forName(owner, false, BlockState.class.getClassLoader());
			if (!type.isAssignableFrom(BlockState.class)) return null;
			return MethodHandles.publicLookup().findVirtual(type, method, MethodType.methodType(void.class));
		} catch (ReflectiveOperationException | LinkageError exception) {
			return null;
		}
	}
}
