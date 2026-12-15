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

package net.frozenblock.lib.embedding.impl.data;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.family.BlockEmbedFamily;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.embedding.api.family.EmbedGrant;
import net.frozenblock.lib.embedding.api.family.FluidEmbedFamily;
import net.frozenblock.lib.embedding.api.reference.EmbedFamilyIds;
import net.frozenblock.lib.tag.api.FrozenLibEmbedBlockTags;
import net.frozenblock.lib.tag.api.FrozenLibEmbedFluidTags;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class FrozenLibEmbedFamilies {

	public static void bootstrap(BootstrapContext<EmbedFamily> context) {
		final HolderGetter<Block> blocks = context.lookup(Registries.BLOCK);
		final HolderGetter<Fluid> fluids = context.lookup(Registries.FLUID);

		registerFluid(context, EmbedFamilyIds.WATER, FrozenLibEmbedFluidTags.WATER_FAMILY, FrozenLibEmbedBlockTags.EMBEDS_WATER, FrozenLibEmbedBlockTags.WATER_FLOWS_THROUGH);
		registerFluid(context, EmbedFamilyIds.LAVA, FrozenLibEmbedFluidTags.LAVA_FAMILY, FrozenLibEmbedBlockTags.EMBEDS_LAVA, FrozenLibEmbedBlockTags.LAVA_FLOWS_THROUGH);
		registerFluid(context, EmbedFamilyIds.ICHOR, FrozenLibEmbedFluidTags.ICHOR_FAMILY, FrozenLibEmbedBlockTags.EMBEDS_ICHOR, FrozenLibEmbedBlockTags.ICHOR_FLOWS_THROUGH);

		context.register(
			EmbedFamilyIds.SNOW_LAYER,
			EmbedFamily.createBlock(blocks.getOrThrow(FrozenLibEmbedBlockTags.SNOW_LAYER_FAMILY))
				.embeds(EmbedRole.LAYER, blocks.getOrThrow(FrozenLibEmbedBlockTags.SNOWLOGGABLE))
				.embeds(EmbedRole.ON_TOP, blocks.getOrThrow(FrozenLibEmbedBlockTags.SNOW_SITS_ATOP))
				.openTopLayers(1)
		);

		context.register(
			EmbedFamilyIds.SLAB,
			EmbedFamily.createBlock(blocks.getOrThrow(FrozenLibEmbedBlockTags.SLAB_FAMILY))
				.embeds(EmbedRole.INSIDE, blocks.getOrThrow(FrozenLibEmbedBlockTags.SLAB_FAMILY))
		);

		registerTorch(context, EmbedFamilyIds.TORCH, FrozenLibEmbedBlockTags.TORCH_FAMILY);
		registerTorch(context, EmbedFamilyIds.REDSTONE_TORCH, FrozenLibEmbedBlockTags.REDSTONE_TORCH_FAMILY);

		registerEmbeddedOnTopAndSide(
			context,
			EmbedFamilyIds.BUTTON,
			FrozenLibEmbedBlockTags.BUTTON_FAMILY,
			BlockItemTags.SLABS.block(),
			FrozenLibEmbedBlockTags.SUPPORTS_BUTTON_ON_SIDE)
		;
		registerEmbeddedOnTopAndSide(
			context,
			EmbedFamilyIds.LEVER,
			FrozenLibEmbedBlockTags.LEVER_FAMILY,
			BlockItemTags.SLABS.block(),
			FrozenLibEmbedBlockTags.SUPPORTS_LEVER_ON_SIDE
		);

		context.register(
			EmbedFamilyIds.CARPET,
			EmbedFamily.createBlock(blocks.getOrThrow(FrozenLibEmbedBlockTags.CARPET_FAMILY))
				.embeds(EmbedRole.LAYER, blocks.getOrThrow(FrozenLibEmbedBlockTags.CARPET_LAYERS_ATOP))
				.embeds(EmbedRole.ON_TOP, blocks.getOrThrow(FrozenLibEmbedBlockTags.CARPET_SITS_ATOP))
		);

		context.register(
			EmbedFamilyIds.LANTERN,
			EmbedFamily.createBlock(blocks.getOrThrow(FrozenLibEmbedBlockTags.LANTERN_FAMILY))
				.embeds(EmbedRole.ON_TOP, blocks.getOrThrow(BlockItemTags.SLABS.block()))
				.embeds(EmbedRole.UNDER, blocks.getOrThrow(BlockItemTags.SLABS.block()))
		);

		context.register(
			EmbedFamilyIds.CANDLE,
			EmbedFamily.createBlock(blocks.getOrThrow(FrozenLibEmbedBlockTags.CANDLE_FAMILY))
				.embeds(EmbedRole.ON_TOP, blocks.getOrThrow(FrozenLibEmbedBlockTags.CANDLE_SITS_ATOP))
				.whenUnsupported(BlockEmbedFamily.WhenUnsupported.KEEP)
				.mixes(BlockStateProperties.CANDLES)
		);

		registerOnTopOfSlabs(context, EmbedFamilyIds.PRESSURE_PLATE, FrozenLibEmbedBlockTags.PRESSURE_PLATE_FAMILY);
		registerOnTopOfSlabs(context, EmbedFamilyIds.REDSTONE_DUST, FrozenLibEmbedBlockTags.REDSTONE_DUST_FAMILY);
		registerOnTopOfSlabs(context, EmbedFamilyIds.RAIL, FrozenLibEmbedBlockTags.RAIL_FAMILY);

		context.register(
			EmbedFamilyIds.SKULL,
			EmbedFamily.createBlock(blocks.getOrThrow(FrozenLibEmbedBlockTags.SKULL_FAMILY))
				.embeds(EmbedRole.ON_TOP, blocks.getOrThrow(FrozenLibEmbedBlockTags.SKULL_SITS_ATOP))
		);
	}

	private static void registerFluid(
		BootstrapContext<EmbedFamily> context,
		ResourceKey<EmbedFamily> family,
		TagKey<Fluid> members,
		TagKey<Block> embeds,
		TagKey<Block> flowsThrough
	) {
		final HolderGetter<Block> blocks = context.lookup(Registries.BLOCK);
		final HolderGetter<Fluid> fluids = context.lookup(Registries.FLUID);

		context.register(
			family,
			new FluidEmbedFamily(
				fluids.getOrThrow(members),
				new FluidEmbedFamily.Embeds(
					blocks.getOrThrow(embeds),
					blocks.getOrThrow(flowsThrough),
					HolderSet.empty()
				),
				EmbedGrant.ALLOWS_NONE
			)
		);
	}

	private static void registerTorch(
		BootstrapContext<EmbedFamily> context,
		ResourceKey<EmbedFamily> family,
		TagKey<Block> familyTag
	) {
		final HolderGetter<Block> blocks = context.lookup(Registries.BLOCK);

		context.register(
			family,
			EmbedFamily.createBlock(blocks.getOrThrow(familyTag))
				.embeds(EmbedRole.INSIDE, blocks.getOrThrow(FrozenLibEmbedBlockTags.TORCH_FAMILIES))
				.embeds(EmbedRole.ON_TOP, blocks.getOrThrow(BlockItemTags.SLABS.block()))
				.embeds(EmbedRole.ON_SIDE, blocks.getOrThrow(FrozenLibEmbedBlockTags.SUPPORTS_TORCH_ON_SIDE))
		);
	}

	private static void registerEmbeddedOnTopAndSide(
		BootstrapContext<EmbedFamily> context,
		ResourceKey<EmbedFamily> family,
		TagKey<Block> familyTag,
		TagKey<Block> onTop,
		TagKey<Block> onSide
	) {
		final HolderGetter<Block> blocks = context.lookup(Registries.BLOCK);

		context.register(
			family,
			EmbedFamily.createBlock(blocks.getOrThrow(familyTag))
				.embeds(EmbedRole.ON_TOP, blocks.getOrThrow(onTop))
				.embeds(EmbedRole.ON_SIDE, blocks.getOrThrow(onSide))
		);
	}

	private static void registerOnTopOfSlabs(
		BootstrapContext<EmbedFamily> context,
		ResourceKey<EmbedFamily> family,
		TagKey<Block> familyTag
	) {
		final HolderGetter<Block> blocks = context.lookup(Registries.BLOCK);

		context.register(
			family,
			EmbedFamily.createBlock(blocks.getOrThrow(familyTag))
				.embeds(EmbedRole.ON_TOP, blocks.getOrThrow(BlockItemTags.SLABS.block()))
		);
	}
}
