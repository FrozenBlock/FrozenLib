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
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.frozenblock.lib.data.api.EmbedFamilyProvider;
import net.frozenblock.lib.embedding.api.BlockEmbedFamilies;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.tag.api.FrozenLibEmbedBlockTags;
import net.frozenblock.lib.embedding.api.family_old.EmbedEntry;
import net.frozenblock.lib.embedding.api.family_old.EmbedFamilyFile;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class FrozenLibEmbedFamilyProvider extends EmbedFamilyProvider {

	public FrozenLibEmbedFamilyProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void generate(HolderLookup.Provider registries, BiConsumer<Identifier, EmbedFamilyFile> files) {
		final EmbedEntry slabs = EmbedEntry.tag(BlockTags.SLABS);
		final EmbedEntry fences = EmbedEntry.tag(BlockTags.FENCES);
		final EmbedEntry walls = EmbedEntry.tag(BlockTags.WALLS);

		files.accept(BlockEmbedFamilies.WATER, EmbedFamilyFile.fluid()
			.in(EmbedEntry.tag(FrozenLibEmbedBlockTags.EMBEDS_WATER), EmbedEntry.tag(FrozenLibEmbedBlockTags.DIVIDES_FLUIDS))
			.flowsThrough(EmbedEntry.tag(FrozenLibEmbedBlockTags.WATER_FLOWS_THROUGH)));

		files.accept(BlockEmbedFamilies.LAVA, EmbedFamilyFile.fluid()
			.in(EmbedEntry.tag(FrozenLibEmbedBlockTags.EMBEDS_LAVA))
			.flowsThrough(EmbedEntry.tag(FrozenLibEmbedBlockTags.LAVA_FLOWS_THROUGH)));

		files.accept(BlockEmbedFamilies.SNOW_LAYER, EmbedFamilyFile.block()
			.embeds(EmbedRole.LAYER, EmbedEntry.tag(FrozenLibEmbedBlockTags.SNOWLOGGABLE))
			.embeds(EmbedRole.ON_TOP, slabs, EmbedEntry.tag(BlockTags.STAIRS), fences, EmbedEntry.tag(BlockTags.FENCE_GATES), walls)
			.openTopLayers(1));

		files.accept(BlockEmbedFamilies.SLAB, EmbedFamilyFile.block()
			.embeds(EmbedRole.INSIDE, EmbedEntry.family(BlockEmbedFamilies.SLAB)));

		for (Identifier torch : List.of(BlockEmbedFamilies.TORCH, BlockEmbedFamilies.REDSTONE_TORCH)) {
			files.accept(torch, EmbedFamilyFile.block()
				.embeds(EmbedRole.INSIDE, EmbedEntry.family(BlockEmbedFamilies.TORCH), EmbedEntry.family(BlockEmbedFamilies.REDSTONE_TORCH))
				.embeds(EmbedRole.ON_TOP, slabs)
				.embeds(EmbedRole.ON_SIDE, fences, walls));
		}

		for (Identifier attached : List.of(BlockEmbedFamilies.BUTTON, BlockEmbedFamilies.LEVER)) {
			files.accept(attached, EmbedFamilyFile.block()
				.embeds(EmbedRole.ON_TOP, slabs)
				.embeds(EmbedRole.ON_SIDE, fences, walls));
		}

		files.accept(BlockEmbedFamilies.CARPET, EmbedFamilyFile.block()
			.embeds(EmbedRole.LAYER, fences, walls)
			.embeds(EmbedRole.ON_TOP, slabs));

		files.accept(BlockEmbedFamilies.LANTERN, EmbedFamilyFile.block()
			.embeds(EmbedRole.ON_TOP, slabs)
			.embeds(EmbedRole.UNDER, slabs));

		files.accept(BlockEmbedFamilies.CANDLE, EmbedFamilyFile.block()
			.embeds(EmbedRole.ON_TOP, slabs, EmbedEntry.family(BlockEmbedFamilies.SKULL))
			.whenUnsupported(EmbedFamilyFile.WhenUnsupported.KEEP)
			.mixes(BlockStateProperties.CANDLES));

		for (Identifier restsOn : List.of(BlockEmbedFamilies.PRESSURE_PLATE, BlockEmbedFamilies.REDSTONE_WIRE, BlockEmbedFamilies.RAIL)) {
			files.accept(restsOn, EmbedFamilyFile.block()
				.embeds(EmbedRole.ON_TOP, slabs));
		}

		files.accept(BlockEmbedFamilies.SKULL, EmbedFamilyFile.block()
			.embeds(EmbedRole.ON_TOP, slabs, EmbedEntry.family(BlockEmbedFamilies.SKULL)));
	}
}
