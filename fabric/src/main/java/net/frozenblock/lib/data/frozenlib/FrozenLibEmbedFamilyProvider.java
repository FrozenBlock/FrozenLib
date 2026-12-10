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

package net.frozenblock.lib.data.frozenlib;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.frozenblock.lib.data.api.EmbedFamilyProvider;
import net.frozenblock.lib.embedding.api.EmbedFamilies;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.EmbedTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class FrozenLibEmbedFamilyProvider extends EmbedFamilyProvider {

	public FrozenLibEmbedFamilyProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void addFamilies(HolderLookup.Provider registries) {
		final Entry slabs = Entry.tag(BlockTags.SLABS);
		final Entry fences = Entry.tag(BlockTags.FENCES);
		final Entry walls = Entry.tag(BlockTags.WALLS);

		this.fluidFamily(EmbedFamilies.WATER)
			.in(Entry.tag(EmbedTags.EMBEDS_WATER), Entry.tag(EmbedTags.DIVIDES_FLUIDS))
			.flowsThrough(Entry.tag(EmbedTags.WATER_FLOWS_THROUGH));
		this.fluidFamily(EmbedFamilies.LAVA)
			.in(Entry.tag(EmbedTags.EMBEDS_LAVA))
			.flowsThrough(Entry.tag(EmbedTags.LAVA_FLOWS_THROUGH));

		this.blockFamily(EmbedFamilies.SNOW_LAYER)
			.embeds(EmbedRole.LAYER, Entry.tag(EmbedTags.SNOWLOGGABLE))
			.embeds(EmbedRole.ON_TOP, slabs, Entry.tag(BlockTags.STAIRS), fences, Entry.tag(BlockTags.FENCE_GATES), walls)
			.openTopLayers(1);
		this.blockFamily(EmbedFamilies.SLAB)
			.embeds(EmbedRole.INSIDE, Entry.family(EmbedFamilies.SLAB));
		for (Identifier torch : List.of(EmbedFamilies.TORCH, EmbedFamilies.REDSTONE_TORCH)) {
			this.blockFamily(torch)
				.embeds(EmbedRole.INSIDE, Entry.family(EmbedFamilies.TORCH), Entry.family(EmbedFamilies.REDSTONE_TORCH))
				.embeds(EmbedRole.ON_TOP, slabs)
				.embeds(EmbedRole.ON_SIDE, fences, walls);
		}
		for (Identifier attached : List.of(EmbedFamilies.BUTTON, EmbedFamilies.LEVER)) {
			this.blockFamily(attached)
				.embeds(EmbedRole.ON_TOP, slabs)
				.embeds(EmbedRole.ON_SIDE, fences, walls);
		}
		this.blockFamily(EmbedFamilies.CARPET)
			.embeds(EmbedRole.LAYER, fences, walls)
			.embeds(EmbedRole.ON_TOP, slabs);
		this.blockFamily(EmbedFamilies.LANTERN)
			.embeds(EmbedRole.ON_TOP, slabs)
			.embeds(EmbedRole.UNDER, slabs);
		this.blockFamily(EmbedFamilies.CANDLE)
			.embeds(EmbedRole.ON_TOP, slabs, Entry.family(EmbedFamilies.SKULL))
			.whenUnsupported(WhenUnsupported.KEEP)
			.mixes(BlockStateProperties.CANDLES);
		for (Identifier resting : List.of(EmbedFamilies.PRESSURE_PLATE, EmbedFamilies.REDSTONE_WIRE, EmbedFamilies.RAIL)) {
			this.blockFamily(resting)
				.embeds(EmbedRole.ON_TOP, slabs);
		}
		this.blockFamily(EmbedFamilies.SKULL)
			.embeds(EmbedRole.ON_TOP, slabs, Entry.family(EmbedFamilies.SKULL));
	}
}
