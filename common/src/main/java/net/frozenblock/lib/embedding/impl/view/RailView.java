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
import java.util.function.Supplier;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class RailView {
	private static final AtomicInteger OPEN = new AtomicInteger();
	private static final EmbedThreadLocal<int[]> DEPTH = EmbedThreadLocal.withInitial(() -> new int[1]);

	public static <T> T call(Supplier<T> action) {
		final int[] depth = DEPTH.get();
		depth[0]++;
		OPEN.incrementAndGet();
		EmbedViews.onOpened();

		try {
			return action.get();
		} finally {
			OPEN.decrementAndGet();
			EmbedViews.onClosed();
			depth[0]--;
		}
	}

	public static void run(Runnable action) {
		call(() -> {
			action.run();
			return null;
		});
	}

	public static void outside(Runnable action) {
		final int[] depth = DEPTH.get();
		final int outer = depth[0];
		depth[0] = 0;
		try {
			action.run();
		} finally {
			depth[0] = outer;
		}
	}

	public static boolean isOpen() {
		return OPEN.getPlain() != 0 && DEPTH.get()[0] > 0;
	}

	public static BlockState seen(Level level, BlockPos pos, BlockState original) {
		if (OPEN.getPlain() == 0 || original.is(BlockTags.RAILS) || !EmbedRulesImpl.mayHoldContent(original) || DEPTH.get()[0] == 0) return original;

		final Embed rail = rail(level, pos);
		return rail == null ? original : rail.state();
	}

	public static double raise(Level level, BlockPos pos) {
		if (level.getChunkAt(pos).getBlockState(pos).is(BlockTags.RAILS)) return 0D;

		final Embed rail = rail(level, pos);
		return rail == null ? 0D : rail.offset().y;
	}

	public static double rise(Level level, BlockPos pos) {
		BlockState state = level.getChunkAt(pos).getBlockState(pos);
		double height = 0D;
		if (!state.is(BlockTags.RAILS)) {
			final Embed rail = rail(level, pos);
			if (rail == null) return 1D;
			state = rail.state();
			height = rail.offset().y;
		}
		if (!(state.getBlock() instanceof BaseRailBlock block)) return 1D;

		final Direction up = CellLines.ascending(state.getValue(block.getShapeProperty()));
		return up == null ? 1D : CellLines.climb(CellLines.reader(level), level, pos, pos.getY() + height, state, up);
	}

	private static @Nullable Embed rail(Level level, BlockPos pos) {
		for (Embed part : EmbeddedBlocksImpl.get(level, pos)) {
			if (CellPartRules.isResting(part) && part.state().is(BlockTags.RAILS)) return part;
		}
		return null;
	}
}
