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

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public final class ChunkSectionContents {
	@Nullable
	public PalettedContainer<FluidState> loggedFluids;
	public int loggedFluidCount;
	public int tickingLoggedFluidCount;
	@Nullable
	public Short2ObjectMap<EncasedTile> encased;
	@Nullable
	public Short2ObjectMap<List<Embed>> parts;
	@Nullable
	public Short2ObjectMap<FluidState[]> sides;
	public int tickingParts;
	public boolean fluidChanged;
	/**
	 * Loaded block entity data of the embeds, by tile and the embed's place in the tile, until the chunk is in its level.
	 */
	@Nullable
	public Short2ObjectMap<List<CompoundTag>> pendingBlockEntities;
	/**
	 * On a save copy, the embeds' block entity data taken on the main thread, laid out as {@link #pendingBlockEntities}.
	 */
	@Nullable
	public Short2ObjectMap<List<CompoundTag>> savedBlockEntities;

	public void setLoggedFluids(@Nullable PalettedContainer<FluidState> fluids) {
		this.loggedFluids = fluids;
		this.loggedFluidCount = 0;
		this.tickingLoggedFluidCount = 0;
		if (fluids == null) return;

		fluids.count((fluid, count) -> {
			if (fluid.isEmpty()) return;
			this.loggedFluidCount += count;
			if (fluid.isRandomlyTicking()) this.tickingLoggedFluidCount += count;
		});
		if (this.loggedFluidCount == 0) this.loggedFluids = null;
	}

	public void countTickingParts() {
		this.tickingParts = 0;
		final Short2ObjectMap<List<Embed>> parts = this.parts;
		if (parts == null) return;
		for (List<Embed> cell : parts.values()) {
			if (ticks(cell)) this.tickingParts++;
		}
	}

	public boolean holds(short key) {
		final Short2ObjectMap<List<Embed>> parts = this.parts;
		final Short2ObjectMap<EncasedTile> encased = this.encased;
		return parts != null && parts.containsKey(key) || encased != null && encased.containsKey(key);
	}

	public static boolean ticks(@Nullable List<Embed> parts) {
		if (parts == null) return false;
		for (Embed part : parts) {
			if (part.state().isRandomlyTicking()) return true;
		}
		return false;
	}
}
