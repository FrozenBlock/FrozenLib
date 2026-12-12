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
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class HeldWaterView {
	private static final EmbedThreadLocal<Scope> SCOPE = EmbedThreadLocal.create();
	private static final AtomicInteger OPEN = new AtomicInteger();
	private static final EmbedThreadLocal<BlockPos> ENCASING = EmbedThreadLocal.create();

	public static <T> T view(Level level, BlockPos pos, Supplier<T> action) {
		final Scope outer = SCOPE.get();
		SCOPE.set(new Scope(level, pos.immutable()));
		OPEN.incrementAndGet();
		EmbedViews.onOpened();

		try {
			return action.get();
		} finally {
			OPEN.decrementAndGet();
			EmbedViews.onClosed();
			SCOPE.set(outer);
		}
	}

	public static BlockState seen(Level level, BlockPos pos, BlockState original) {
		if (OPEN.getPlain() == 0) return original;
		final Scope scope = SCOPE.get();
		return scope != null && scope.level == level && scope.pos.equals(pos) ? Blocks.WATER.defaultBlockState() : original;
	}

	public static @Nullable BlockPos encasing() {
		return ENCASING.get();
	}

	public static void encaseNext(@Nullable BlockPos pos) {
		ENCASING.set(pos == null ? null : pos.immutable());
	}

	private record Scope(Level level, BlockPos pos) {}
}
