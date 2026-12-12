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
import it.unimi.dsi.fastutil.shorts.ShortIterator;
import java.util.List;
import java.util.function.BiConsumer;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellLights;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public final class SectionContents {
	@Nullable private final PalettedContainer<FluidState> fluids;
	@Nullable private final Short2ObjectMap<List<Embed>> parts;
	@Nullable private final Short2ObjectMap<EncasedTile> encased;
	private final Short2ObjectMap<FluidState[]> sides;
	private final Primaries primaries;
	private volatile long @Nullable [] filled;
	private volatile long @Nullable [] tiles;

	private SectionContents(
		@Nullable PalettedContainer<FluidState> fluids,
		@Nullable Short2ObjectMap<List<Embed>> parts,
		@Nullable Short2ObjectMap<EncasedTile> encased,
		Short2ObjectMap<FluidState[]> sides,
		Primaries primaries
	) {
		this.fluids = fluids;
		this.parts = parts;
		this.encased = encased;
		this.sides = sides;
		this.primaries = primaries;
	}

	public static @Nullable SectionContents copy(LevelChunkSection section, Primaries primaries) {
		final Short2ObjectMap<List<Embed>> parts = CellPartStorage.of(section).frozenLib$getParts();
		final LoggedFluidSection logged = LoggedFluidStorage.of(section);
		final Short2ObjectMap<EncasedTile> encased = logged.frozenLib$getEncased();
		final PalettedContainer<FluidState> fluids = logged.frozenLib$getLoggedFluids();
		final Short2ObjectMap<FluidState[]> sides = logged.frozenLib$getSides();
		if (fluids == null && (parts == null || parts.isEmpty()) && (encased == null || encased.isEmpty())) return null;

		return new SectionContents(fluids == null ? null : fluids.copy(), parts, encased, sides, primaries);
	}

	public FluidState @Nullable [] fluidSides(int x, int y, int z) {
		return this.sides.isEmpty() ? null : this.sides.get(LoggedFluidStorage.pack(x & 15, y & 15, z & 15));
	}

	public FluidState loggedFluid(int x, int y, int z) {
		final PalettedContainer<FluidState> fluids = this.fluids;
		return fluids == null ? LoggedFluidStorage.getEmptyState() : fluids.get(x & 15, y & 15, z & 15);
	}

	public List<Embed> parts(int x, int y, int z) {
		final Short2ObjectMap<List<Embed>> cells = this.parts;
		if (cells == null) return List.of();

		final List<Embed> parts = cells.get(LoggedFluidStorage.pack(x & 15, y & 15, z & 15));
		return parts == null ? List.of() : parts;
	}

	public @Nullable EncasedTile encased(int x, int y, int z) {
		final Short2ObjectMap<EncasedTile> encased = this.encased;
		return encased == null ? null : encased.get(LoggedFluidStorage.pack(x & 15, y & 15, z & 15));
	}

	public @Nullable Short2ObjectMap<List<Embed>> partMap() {
		return this.parts;
	}

	public boolean hasFluids() {
		return this.fluids != null;
	}

	public boolean hasContents() {
		return (this.parts != null && !this.parts.isEmpty()) || (this.encased != null && !this.encased.isEmpty());
	}

	public boolean isFilled(int x, int y, int z) {
		if (!this.hasContents()) return false;

		long[] filled = this.filled;
		if (filled == null) {
			filled = this.findFilled();
			this.filled = filled;
		}
		final int index = LoggedFluidStorage.pack(x & 15, y & 15, z & 15);
		return (filled[index >>> 6] & 1L << index) != 0L;
	}

	/**
	 * @return the tiles holding embeds or an encased block, as {@link OverlayCasters} bits
	 */
	public long[] tiles() {
		long[] tiles = this.tiles;
		if (tiles == null) {
			tiles = new long[64];
			if (this.parts != null) mark(tiles, this.parts.keySet().iterator());
			if (this.encased != null) mark(tiles, this.encased.keySet().iterator());
			this.tiles = tiles;
		}
		return tiles;
	}

	private static void mark(long[] tiles, ShortIterator cells) {
		while (cells.hasNext()) {
			final int index = cells.nextShort() & 0xFFF;
			tiles[index >>> 6] |= 1L << index;
		}
	}

	public void forEachLight(BiConsumer<BlockPos, BlockState> consumer) {
		CellLights.forEach(this.parts, this.encased, this.fluids, consumer);
	}

	private long[] findFilled() {
		final long[] filled = new long[64];
		if (this.parts != null) this.markFilled(filled, this.parts.keySet().iterator());
		if (this.encased != null) this.markFilled(filled, this.encased.keySet().iterator());
		return filled;
	}

	private void markFilled(long[] filled, ShortIterator cells) {
		while (cells.hasNext()) {
			final int index = cells.nextShort() & 0xFFF;
			final int x = index >>> 8 & 15;
			final int y = index & 15;
			final int z = index >>> 4 & 15;
			final BlockState primary = this.primaries.get(x, y, z);
			final EncasedTile cell = this.encased(x, y, z);
			final BlockState encased = cell == null ? null : cell.state();
			if (CellPartRules.fillsCell(primary, EmbedRulesImpl.showsContents(primary) ? encased : null, this.parts(x, y, z))) filled[index >>> 6] |= 1L << index;
		}
	}

	public interface Primaries {
		BlockState get(int x, int y, int z);
	}

	public interface Holder {
		@Nullable SectionContents frozenLib$contents();
	}
}
