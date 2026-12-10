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
import net.frozenblock.lib.embedding.api.BlockEmbedFamilies;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.FrozenLibEmbedBlockTags;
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

		this.fluidFamily(BlockEmbedFamilies.WATER)
			.in(Entry.tag(FrozenLibEmbedBlockTags.EMBEDS_WATER), Entry.tag(FrozenLibEmbedBlockTags.DIVIDES_FLUIDS))
			.flowsThrough(Entry.tag(FrozenLibEmbedBlockTags.WATER_FLOWS_THROUGH));

		this.fluidFamily(BlockEmbedFamilies.LAVA)
			.in(Entry.tag(FrozenLibEmbedBlockTags.EMBEDS_LAVA))
			.flowsThrough(Entry.tag(FrozenLibEmbedBlockTags.LAVA_FLOWS_THROUGH));

		this.blockFamily(BlockEmbedFamilies.SNOW_LAYER)
			.embeds(EmbedRole.LAYER, Entry.tag(FrozenLibEmbedBlockTags.SNOWLOGGABLE))
			.embeds(EmbedRole.ON_TOP, slabs, Entry.tag(BlockTags.STAIRS), fences, Entry.tag(BlockTags.FENCE_GATES), walls)
			.openTopLayers(1);

		this.blockFamily(BlockEmbedFamilies.SLAB)
			.embeds(EmbedRole.INSIDE, Entry.family(BlockEmbedFamilies.SLAB));

		for (Identifier torch : List.of(BlockEmbedFamilies.TORCH, BlockEmbedFamilies.REDSTONE_TORCH)) {
			this.blockFamily(torch)
				.embeds(EmbedRole.INSIDE, Entry.family(BlockEmbedFamilies.TORCH), Entry.family(BlockEmbedFamilies.REDSTONE_TORCH))
				.embeds(EmbedRole.ON_TOP, slabs)
				.embeds(EmbedRole.ON_SIDE, fences, walls);
		}

		for (Identifier attached : List.of(BlockEmbedFamilies.BUTTON, BlockEmbedFamilies.LEVER)) {
			this.blockFamily(attached)
				.embeds(EmbedRole.ON_TOP, slabs)
				.embeds(EmbedRole.ON_SIDE, fences, walls);
		}

		this.blockFamily(BlockEmbedFamilies.CARPET)
			.embeds(EmbedRole.LAYER, fences, walls)
			.embeds(EmbedRole.ON_TOP, slabs);

		this.blockFamily(BlockEmbedFamilies.LANTERN)
			.embeds(EmbedRole.ON_TOP, slabs)
			.embeds(EmbedRole.UNDER, slabs);

		this.blockFamily(BlockEmbedFamilies.CANDLE)
			.embeds(EmbedRole.ON_TOP, slabs, Entry.family(BlockEmbedFamilies.SKULL))
			.whenUnsupported(WhenUnsupported.KEEP)
			.mixes(BlockStateProperties.CANDLES);

		for (Identifier restsOn : List.of(BlockEmbedFamilies.PRESSURE_PLATE, BlockEmbedFamilies.REDSTONE_WIRE, BlockEmbedFamilies.RAIL)) {
			this.blockFamily(restsOn)
				.embeds(EmbedRole.ON_TOP, slabs);
		}

		this.blockFamily(BlockEmbedFamilies.SKULL)
			.embeds(EmbedRole.ON_TOP, slabs, Entry.family(BlockEmbedFamilies.SKULL));
	}
}
