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

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class CellReplaceContext {
	private static final AtomicInteger ACTIVE = new AtomicInteger();
	private static final EmbedThreadLocal<int[]> DEPTH = EmbedThreadLocal.withInitial(() -> new int[1]);

	public static boolean isActive() {
		return ACTIVE.getPlain() != 0 && DEPTH.get()[0] > 0;
	}

	public static <T> T replacing(Supplier<T> action) {
		final int[] depth = DEPTH.get();
		depth[0]++;
		ACTIVE.incrementAndGet();
		try {
			return action.get();
		} finally {
			ACTIVE.decrementAndGet();
			depth[0]--;
		}
	}
}
