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

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class OverlayCasters {
	public static final long[] NONE = new long[0];

	/**
	 * @return the tiles holding a caster as bits by {@link LoggedFluidStorage#pack}, or {@link #NONE}
	 */
	public static long[] find(@Nullable PalettedContainerRO<BlockState> blocks, @Nullable SectionContents contents) {
		if (!BlockOverlays.active()) return NONE;

		final boolean fromBlocks = blocks != null && blocks.maybeHas(OverlayCasters::casts);
		final Short2ObjectMap<List<Embed>> parts = contents == null ? null : contents.partMap();
		boolean fromParts = false;
		if (parts != null) {
			for (List<Embed> tile : parts.values()) {
				for (Embed part : tile) fromParts |= casts(part.state());
			}
		}

		if (!fromBlocks && !fromParts) return NONE;

		final long[] bits = new long[64];
		if (fromBlocks) {
			for (int x = 0; x < 16; x++) {
				for (int y = 0; y < 16; y++) {
					for (int z = 0; z < 16; z++) {
						if (casts(blocks.get(x, y, z))) mark(bits, LoggedFluidStorage.pack(x, y, z));
					}
				}
			}
		}

		if (fromParts) {
			for (Short2ObjectMap.Entry<List<Embed>> tile : parts.short2ObjectEntrySet()) {
				for (Embed part : tile.getValue()) {
					if (casts(part.state())) mark(bits, tile.getShortKey() & 0xFFF);
				}
			}
		}
		return bits;
	}

	public static boolean casts(BlockState state) {
		final BlockOverlays.Overlay overlay = BlockOverlays.overlay(state);
		return overlay != null && overlay.casting();
	}

	public static boolean holds(long[] bits, int x, int y, int z) {
		if (bits.length == 0) return false;
		final int index = LoggedFluidStorage.pack(x & 15, y & 15, z & 15);
		return (bits[index >>> 6] & 1L << index) != 0L;
	}

	private static void mark(long[] bits, int index) {
		bits[index >>> 6] |= 1L << index;
	}

	public interface Holder {
		long[] frozenLib$casters();
	}
}
