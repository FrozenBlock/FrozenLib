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

package net.frozenblock.lib.embedding.impl.view;

import java.util.concurrent.atomic.AtomicInteger;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class EncasedView {
	private static final AtomicInteger OPEN_COUNT = new AtomicInteger();
	private static final EmbedThreadLocal<int[]> DEPTH = EmbedThreadLocal.withInitial(() -> new int[1]);

	public static void open() {
		DEPTH.get()[0]++;
		OPEN_COUNT.incrementAndGet();
		EmbedViews.onOpened();
	}

	public static void close() {
		final int[] depth = DEPTH.get();
		if (depth[0] <= 0) return;
		depth[0]--;
		OPEN_COUNT.decrementAndGet();
		EmbedViews.onClosed();
	}

	static int closeLeaked() {
		final int[] depth = DEPTH.get();
		final int leaked = depth[0];
		while (depth[0] > 0) close();
		return leaked;
	}

	public static BlockState seen(Level level, BlockPos pos, BlockState original) {
		if (OPEN_COUNT.getPlain() == 0 || !EmbedRulesImpl.mayHoldContent(original) || DEPTH.get()[0] == 0) return original;
		return EmbeddedBlocksImpl.throughCasing(level, pos, original);
	}
}
