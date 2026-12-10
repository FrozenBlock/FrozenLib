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

package net.frozenblock.lib.data.frozenlib.tag;

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.frozenblock.lib.embedding.api.BlockEmbedFamilies;
import net.minecraft.core.HolderLookup;
import net.minecraft.tags.FluidTags;

public final class FrozenLibFluidTagsProvider extends FabricTagsProvider.FluidTagsProvider {

	public FrozenLibFluidTagsProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void addTags(HolderLookup.Provider registries) {
		this.tag(BlockEmbedFamilies.WATER_MEMBERS)
			.forceAddTag(FluidTags.WATER);

		this.tag(BlockEmbedFamilies.LAVA_MEMBERS)
			.forceAddTag(FluidTags.LAVA);
	}
}
