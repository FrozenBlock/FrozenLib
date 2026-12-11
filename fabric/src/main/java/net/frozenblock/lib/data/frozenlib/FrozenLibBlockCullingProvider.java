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
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.block.api.BlockList;
import net.frozenblock.lib.data.api.BlockCullingProvider;
import net.frozenblock.lib.embedding.api.culling.BlockCullingFile;
import net.minecraft.core.HolderLookup;
import net.minecraft.references.BlockItemId;
import net.minecraft.references.BlockItemIds;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.ColorCollection;

public final class FrozenLibBlockCullingProvider extends BlockCullingProvider {

	public FrozenLibBlockCullingProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void generate(HolderLookup.Provider registries, BiConsumer<Identifier, BlockCullingFile> files) {
		BlockList panes = BlockList.of(ConventionalBlockTags.GLASS_PANES).and(BlockList.of(BlockItemIds.GLASS_PANE.block()));
		for (BlockItemId pane : BlockItemIds.STAINED_GLASS_PANE.asList()) panes = panes.and(BlockList.of(pane.block()));
		files.accept(FrozenLibConstants.id("glass_panes"), BlockCullingFile.of(panes).merge(BlockCullingFile.Merge.SAME_BLOCK));
		files.accept(FrozenLibConstants.id("bars"), BlockCullingFile.of(BlockList.of(BlockTags.BARS)).merge(BlockCullingFile.Merge.SAME_BLOCK));

		final BiConsumer<BlockItemId, BlockItemId> group = (first, second) -> files.accept(
			FrozenLibConstants.id(first.block().identifier().getPath()),
			BlockCullingFile.of(BlockList.of(first.block(), second.block())).merge(BlockCullingFile.Merge.GROUP)
		);
		group.accept(BlockItemIds.GLASS, BlockItemIds.GLASS_PANE);
		ColorCollection.zipApply(BlockItemIds.STAINED_GLASS, BlockItemIds.STAINED_GLASS_PANE, group);
		BlockItemIds.COPPER_BARS.zipUnwaxedWaxed(group);
		BlockItemIds.COPPER_GRATE.zipUnwaxedWaxed(group);
	}
}
