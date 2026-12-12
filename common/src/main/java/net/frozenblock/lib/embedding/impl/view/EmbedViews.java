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
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.event.api.events.TickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class EmbedViews {
	private static final AtomicInteger OPEN_COUNT = new AtomicInteger();

	public static boolean anyOpen() {
		return OPEN_COUNT.getPlain() != 0;
	}

	public static BlockState seen(Level level, BlockPos pos, BlockState original) {
		final BlockState state = CellPartContext.isOpen() ? CellPartContext.stateAt(level, pos, original) : original;
		return HeldWaterView.seen(level, pos, SupportView.seen(level, pos, RailView.seen(level, pos, EncasedView.seen(level, pos, state))));
	}

	public static void init() {
		TickEvents.START_SERVER_TICK.register(server -> closeLeaked());
	}

	public static void closeLeaked() {
		if (!anyOpen()) return;

		final int closed = CellPartContext.closeLeaked() + EncasedView.closeLeaked();
		if (closed > 0) FrozenLibConstants.LOGGER.warn("FrozenLib embedding: closed {} view(s) of embedded content left open", closed);
	}

	public static void onOpened() {
		OPEN_COUNT.incrementAndGet();
	}

	public static void onClosed() {
		OPEN_COUNT.decrementAndGet();
	}
}
