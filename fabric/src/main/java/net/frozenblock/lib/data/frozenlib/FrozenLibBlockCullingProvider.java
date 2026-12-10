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

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.data.api.BlockCullingProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.references.BlockItemId;
import net.minecraft.references.BlockItemIds;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.ColorCollection;

public final class FrozenLibBlockCullingProvider extends BlockCullingProvider {

	public FrozenLibBlockCullingProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void addRules(HolderLookup.Provider registries) {
		final Rule panes = this.rule(FrozenLibConstants.id("glass_panes"))
			.blocks(ConventionalBlockTags.GLASS_PANES)
			.blocks(BlockItemIds.GLASS_PANE.block())
			.merge(Merge.SAME_BLOCK);
		BlockItemIds.STAINED_GLASS_PANE.forEach(pane -> panes.blocks(pane.block()));
		this.rule(FrozenLibConstants.id("bars"))
			.blocks(BlockTags.BARS)
			.merge(Merge.SAME_BLOCK);

		this.group(BlockItemIds.GLASS, BlockItemIds.GLASS_PANE);
		ColorCollection.zipApply(BlockItemIds.STAINED_GLASS, BlockItemIds.STAINED_GLASS_PANE, this::group);
		BlockItemIds.COPPER_BARS.zipUnwaxedWaxed(this::group);
		BlockItemIds.COPPER_GRATE.zipUnwaxedWaxed(this::group);
	}

	private void group(BlockItemId first, BlockItemId second) {
		this.rule(FrozenLibConstants.id(first.block().identifier().getPath()))
			.blocks(first.block())
			.blocks(second.block())
			.merge(Merge.GROUP);
	}
}
