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
import java.util.function.BooleanSupplier;
import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.ApiStatus;

/**
 * Marks a freeze or snow test whose caller places the result through FrozenLib, letting the test accept held water and hosts.
 */
@ApiStatus.Internal
@UtilityClass
public final class HeldFluidScope {
	private static final AtomicInteger OPEN = new AtomicInteger();
	private static final EmbedThreadLocal<int[]> DEPTH = EmbedThreadLocal.withInitial(() -> new int[1]);

	public static boolean test(BooleanSupplier test) {
		final int[] depth = DEPTH.get();
		depth[0]++;
		OPEN.incrementAndGet();
		try {
			return test.getAsBoolean();
		} finally {
			OPEN.decrementAndGet();
			depth[0]--;
		}
	}

	public static boolean isOpen() {
		return OPEN.getPlain() != 0 && DEPTH.get()[0] > 0;
	}
}
