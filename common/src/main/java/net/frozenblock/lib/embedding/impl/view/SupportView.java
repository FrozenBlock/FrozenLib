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
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class SupportView {
	private static final AtomicInteger OPEN = new AtomicInteger();
	private static final EmbedThreadLocal<Scope> SCOPE = EmbedThreadLocal.create();

	public static boolean check(Level level, BlockPos support, BooleanSupplier check) {
		return check(new Scope(level, support.immutable(), false), check);
	}

	public static boolean alone(Level level, BlockPos pos, BooleanSupplier check) {
		return check(new Scope(level, pos.immutable(), true), check);
	}

	private static boolean check(Scope scope, BooleanSupplier check) {
		final Scope outer = SCOPE.get();
		SCOPE.set(scope);
		OPEN.incrementAndGet();
		EmbedViews.onOpened();
		try {
			return check.getAsBoolean();
		} finally {
			OPEN.decrementAndGet();
			EmbedViews.onClosed();
			SCOPE.set(outer);
		}
	}

	public static <T> T view(Level level, BlockPos support, Supplier<T> action) {
		final Scope outer = SCOPE.get();
		SCOPE.set(new Scope(level, support.immutable(), false));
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

	public static boolean isActive() {
		return OPEN.getPlain() != 0 && SCOPE.get() != null;
	}

	public static BlockState seen(Level level, BlockPos pos, BlockState original) {
		if (OPEN.getPlain() == 0) return original;

		final Scope scope = SCOPE.get();
		if (scope == null || scope.level != level) return original;
		if (scope.alone) return Blocks.AIR.defaultBlockState();

		return scope.pos.equals(pos) ? CellPartRules.occluder() : original;
	}

	private record Scope(Level level, BlockPos pos, boolean alone) {}
}
