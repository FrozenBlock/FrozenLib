/*
 * Copyright (C) 2024-2026 FrozenBlock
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
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.frozenblock.lib.tag.api.FrozenLibBlockTags;
import net.frozenblock.lib.tag.api.FrozenLibEmbedBlockTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.tags.BlockItemTagAppender;
import net.minecraft.references.BlockIds;
import net.minecraft.references.BlockItemIds;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class FrozenLibBlockTagsProvider extends FabricTagsProvider.BlockTagsProvider {

	public FrozenLibBlockTagsProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void addTags(HolderLookup.Provider arg) {
		this.builder(FrozenLibBlockTags.BLOWING_CAN_PASS_THROUGH)
			.addOptionalTag(BlockTags.FENCES)
			.addOptionalTag(BlockTags.FENCE_GATES)
			.addOptionalTag(BlockTags.TRAPDOORS)
			.addOptionalTag(BlockTags.LEAVES)
			.add(BlockItemIds.COPPER_GRATE.asList().stream().map(id -> id.block()).toList().toArray(new ResourceKey[0]));

		this.builder(FrozenLibBlockTags.BLOWING_CANNOT_PASS_THROUGH)
			.addOptionalTag(ConventionalBlockTags.GLASS_BLOCKS);

		this.builder(FrozenLibBlockTags.DEFAULT_FIRE_BLOCKS)
			.add(BlockIds.FIRE)
			.add(BlockItemIds.CAMPFIRE)
			.add(BlockItemIds.TORCH)
			.add(BlockIds.WALL_TORCH);

		this.builder(FrozenLibBlockTags.SOUL_FIRE_BLOCKS);

		// EMBEDDING
		this.builder(FrozenLibEmbedBlockTags.EMBEDS_WATER)
			.addTag(FrozenLibEmbedBlockTags.DIVIDES_FLUIDS);

		this.builder(FrozenLibEmbedBlockTags.WATER_FLOWS_THROUGH)
			.forceAddTag(BlockTags.BARS)
			.forceAddTag(BlockTags.FENCES);

		this.builder(FrozenLibEmbedBlockTags.EMBEDS_LAVA);

		this.builder(FrozenLibEmbedBlockTags.LAVA_FLOWS_THROUGH);

		this.builder(FrozenLibEmbedBlockTags.EMBEDS_ICHOR);

		this.builder(FrozenLibEmbedBlockTags.ICHOR_FLOWS_THROUGH);

		final BlockItemTagAppender<Block> waterloggableBuilder = this.builder(FrozenLibEmbedBlockTags.WATERLOGGABLE);
		for (Block block : BuiltInRegistries.BLOCK) {
			if (block.defaultBlockState().hasProperty(BlockStateProperties.WATERLOGGED)) waterloggableBuilder.add(block.builtInRegistryHolder().key());
		}

		this.builder(FrozenLibEmbedBlockTags.SNOWLOGGABLE);

		this.builder(FrozenLibEmbedBlockTags.SNOW_SITS_ATOP)
			.forceAddTag(BlockItemTags.STAIRS.block())
			.forceAddTag(BlockItemTags.SLABS.block())
			.forceAddTag(BlockItemTags.WALLS.block())
			.forceAddTag(BlockItemTags.FENCES.block())
			.forceAddTag(BlockItemTags.WALLS.block());

		this.builder(FrozenLibEmbedBlockTags.TORCH_FAMILIES)
			.addTag(FrozenLibEmbedBlockTags.TORCH_FAMILY)
			.addTag(FrozenLibEmbedBlockTags.REDSTONE_TORCH_FAMILY);

		this.builder(FrozenLibEmbedBlockTags.SUPPORTS_TORCH_ON_SIDE)
			.forceAddTag(BlockItemTags.FENCES.block())
			.forceAddTag(BlockItemTags.WALLS.block());

		this.builder(FrozenLibEmbedBlockTags.SUPPORTS_BUTTON_ON_SIDE)
			.forceAddTag(BlockItemTags.FENCES.block())
			.forceAddTag(BlockItemTags.WALLS.block());

		this.builder(FrozenLibEmbedBlockTags.SUPPORTS_LEVER_ON_SIDE)
			.forceAddTag(BlockItemTags.FENCES.block())
			.forceAddTag(BlockItemTags.WALLS.block());

		this.builder(FrozenLibEmbedBlockTags.CARPET_LAYERS_ATOP)
			.forceAddTag(BlockItemTags.FENCES.block())
			.forceAddTag(BlockItemTags.WALLS.block());

		this.builder(FrozenLibEmbedBlockTags.CARPET_SITS_ATOP)
			.forceAddTag(BlockItemTags.SLABS.block())
			.forceAddTag(BlockItemTags.STAIRS.block());

		this.builder(FrozenLibEmbedBlockTags.CANDLE_SITS_ATOP)
			.forceAddTag(BlockItemTags.SLABS.block())
			.addTag(FrozenLibEmbedBlockTags.SKULL_FAMILY);

		this.builder(FrozenLibEmbedBlockTags.SKULL_SITS_ATOP)
			.forceAddTag(BlockItemTags.SLABS.block())
			.addTag(FrozenLibEmbedBlockTags.SKULL_FAMILY);

		this.builder(FrozenLibEmbedBlockTags.SEES_THROUGH_CASING)
			.forceAddTag(BlockTags.STAIRS)
			.forceAddTag(BlockTags.SPELEOTHEMS)
			.add(
				BlockItemIds.KELP.block(),
				BlockIds.KELP_PLANT,
				BlockIds.TALL_SEAGRASS,
				BlockItemIds.SMALL_DRIPLEAF.block(),
				BlockItemIds.BIG_DRIPLEAF.block(),
				BlockIds.BIG_DRIPLEAF_STEM,
				BlockItemIds.MANGROVE_PROPAGULE.block(),
				BlockItemIds.HANGING_ROOTS.block()
			);

		this.builder(FrozenLibEmbedBlockTags.DIVIDES_FLUIDS)
			.forceAddTag(BlockTags.WALLS)
			.forceAddTag(BlockTags.DOORS)
			.forceAddTag(BlockTags.TRAPDOORS)
			.addOptionalTag(ConventionalBlockTags.GLASS_PANES);

		this.tag(FrozenLibEmbedBlockTags.CANNOT_SUPPORT_EMBEDDING);

		// EMBED FAMILIES
		this.builder(FrozenLibEmbedBlockTags.SNOW_LAYER_FAMILY)
			.add(BlockItemIds.SNOW);

		this.builder(FrozenLibEmbedBlockTags.SLAB_FAMILY)
			.forceAddTag(BlockItemTags.SLABS.block());

		// TODO: is this correct?
		this.builder(FrozenLibEmbedBlockTags.TORCH_FAMILY)
			.add(BlockItemIds.TORCH, BlockItemIds.COPPER_TORCH, BlockItemIds.SOUL_TORCH)
			.add(BlockIds.WALL_TORCH, BlockIds.COPPER_WALL_TORCH, BlockIds.SOUL_WALL_TORCH);

		this.builder(FrozenLibEmbedBlockTags.REDSTONE_TORCH_FAMILY)
			.add(BlockItemIds.REDSTONE_TORCH)
			.add(BlockIds.REDSTONE_WALL_TORCH);

		this.builder(FrozenLibEmbedBlockTags.LANTERN_FAMILY)
			.forceAddTag(BlockItemTags.LANTERNS.block());

		this.builder(FrozenLibEmbedBlockTags.CANDLE_FAMILY)
			.forceAddTag(BlockItemTags.CANDLES.block());

		// TODO: is this correct?
		this.builder(FrozenLibEmbedBlockTags.CARPET_FAMILY)
			.add(BlockItemIds.MOSS_CARPET, BlockItemIds.PALE_MOSS_CARPET)
			.forceAddTag(BlockItemTags.WOOL_CARPETS.block());

		this.builder(FrozenLibEmbedBlockTags.BUTTON_FAMILY)
			.forceAddTag(BlockItemTags.BUTTONS.block());

		this.builder(FrozenLibEmbedBlockTags.LEVER_FAMILY)
			.add(BlockItemIds.LEVER);

		this.builder(FrozenLibEmbedBlockTags.PRESSURE_PLATE_FAMILY)
			.forceAddTag(BlockItemTags.WOODEN_PRESSURE_PLATES.block());

		this.builder(FrozenLibEmbedBlockTags.REDSTONE_DUST_FAMILY)
			.add(BlockItemIds.REDSTONE_DUST);

		this.builder(FrozenLibEmbedBlockTags.RAIL_FAMILY)
			.forceAddTag(BlockItemTags.RAILS.block());

		this.builder(FrozenLibEmbedBlockTags.SKULL_FAMILY)
			.forceAddTag(BlockItemTags.SKULLS.block());
	}
}
