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

package net.frozenblock.lib.tag.api;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.embedding.api.reference.EmbedFamilyIds;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.ApiStatus;

@UtilityClass
public final class FrozenLibEmbedBlockTags {
	public static final TagKey<Block> EMBEDS_WATER = bind("embeds_water");
	/**
	 * Water flows through the block as if it were empty. Wins over {@link #EMBEDS_WATER}.
	 */
	public static final TagKey<Block> WATER_FLOWS_THROUGH = bind("water_flows_through");
	public static final TagKey<Block> EMBEDS_LAVA = bind("embeds_lava");
	/**
	 * Lava flows through the block as if it were empty. Wins over {@link #EMBEDS_LAVA}.
	 */
	public static final TagKey<Block> LAVA_FLOWS_THROUGH = bind("lava_flows_through");
	public static final TagKey<Block> EMBEDS_ICHOR = bind("embeds_ichor");
	/**
	 * Ichor flows through the block as if it were empty. Wins over {@link #EMBEDS_ICHOR}.
	 */
	public static final TagKey<Block> ICHOR_FLOWS_THROUGH = bind("ichor_flows_through");
	/**
	 * Blocks that split their tile into sides that each hold their own fluid.
	 */
	public static final TagKey<Block> DIVIDES_FLUIDS = bind("divides_fluids");
	public static final TagKey<Block> WATERLOGGABLE = bind("waterloggable");
	public static final TagKey<Block> SNOWLOGGABLE = bind("snowloggable");
	public static final TagKey<Block> SNOW_SITS_ATOP = bind("snow_sits_atop");
	public static final TagKey<Block> SUPPORTS_TORCH_ON_SIDE = bind("supports_torch_on_side");
	public static final TagKey<Block> SUPPORTS_BUTTON_ON_SIDE = bind("supports_button_on_side");
	public static final TagKey<Block> SUPPORTS_LEVER_ON_SIDE = bind("supports_lever_on_side");
	public static final TagKey<Block> CARPET_LAYERS_ATOP = bind("carpet_layers_atop");
	public static final TagKey<Block> CARPET_SITS_ATOP = bind("carpet_sits_atop");
	public static final TagKey<Block> CANDLE_SITS_ATOP = bind("candle_sits_atop");
	public static final TagKey<Block> SKULL_SITS_ATOP = bind("skull_sits_atop");

	/**
	 * Blocks that are never embedded, never host embeds and never hold an embedded fluid.
	 */
	public static final TagKey<Block> CANNOT_SUPPORT_EMBEDDING = bind("cannot_support_embedding");
	/**
	 * Blocks that see through a neighboring casing to the block inside it.
	 */
	public static final TagKey<Block> SEES_THROUGH_CASING = bind("sees_through_casing");

	@ApiStatus.Internal
	private static TagKey<Block> bind(String name) {
		return TagKey.create(Registries.BLOCK, FrozenLibConstants.id("embed/" + name));
	}

	// FAMILY
	public static final TagKey<Block> SNOW_LAYER_FAMILY = family(EmbedFamilyIds.SNOW_LAYER);
	public static final TagKey<Block> SLAB_FAMILY = family(EmbedFamilyIds.SLAB);
	public static final TagKey<Block> TORCH_FAMILIES = family(FrozenLibConstants.id("torch_families"));
	public static final TagKey<Block> TORCH_FAMILY = family(EmbedFamilyIds.TORCH);
	public static final TagKey<Block> REDSTONE_TORCH_FAMILY = family(EmbedFamilyIds.REDSTONE_TORCH);
	public static final TagKey<Block> LANTERN_FAMILY = family(EmbedFamilyIds.LANTERN);
	public static final TagKey<Block> CANDLE_FAMILY = family(EmbedFamilyIds.CANDLE);
	public static final TagKey<Block> CARPET_FAMILY = family(EmbedFamilyIds.CARPET);
	public static final TagKey<Block> BUTTON_FAMILY = family(EmbedFamilyIds.BUTTON);
	public static final TagKey<Block> LEVER_FAMILY = family(EmbedFamilyIds.LEVER);
	public static final TagKey<Block> PRESSURE_PLATE_FAMILY = family(EmbedFamilyIds.PRESSURE_PLATE);
	public static final TagKey<Block> REDSTONE_DUST_FAMILY = family(EmbedFamilyIds.REDSTONE_DUST);
	public static final TagKey<Block> RAIL_FAMILY = family(EmbedFamilyIds.RAIL);
	public static final TagKey<Block> SKULL_FAMILY = family(EmbedFamilyIds.SKULL);

	public static TagKey<Block> family(ResourceKey<EmbedFamily> family) {
		return TagKey.create(Registries.BLOCK, family.identifier().withPrefix("embed_family/"));
	}

	public static TagKey<Block> family(Identifier id) {
		return TagKey.create(Registries.BLOCK, id.withPrefix("embed_family/"));
	}
}
