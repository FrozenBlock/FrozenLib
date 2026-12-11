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
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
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
	public static final TagKey<Block> SNOWLOGGABLE = bind("snowloggable");
	/**
	 * Blocks that are never embedded, never host embeds and never hold an embedded fluid.
	 */
	public static final TagKey<Block> CANNOT_SUPPORT_EMBEDDING = bind("cannot_support_embedding");
	/**
	 * Blocks that see through a neighboring casing to the block inside it.
	 */
	public static final TagKey<Block> SEES_THROUGH_CASING = bind("sees_through_casing");
	/**
	 * Blocks that split their tile into sides that each hold their own fluid.
	 */
	public static final TagKey<Block> DIVIDES_FLUIDS = bind("divides_fluids");

	@ApiStatus.Internal
	private static TagKey<Block> bind(String path) {
		return TagKey.create(Registries.BLOCK, FrozenLibConstants.id("embed/" + path));
	}

	// FAMILY
	public static final TagKey<Block> SNOW_LAYER_FAMILY = bindFamily("snow_layer");
	public static final TagKey<Block> SLAB_FAMILY = bindFamily("slab");
	public static final TagKey<Block> TORCH_FAMILY = bindFamily("torch");
	public static final TagKey<Block> REDSTONE_TORCH_FAMILY = bindFamily("redstone_torch");
	public static final TagKey<Block> LANTERN_FAMILY = bindFamily("lantern");
	public static final TagKey<Block> CANDLE_FAMILY = bindFamily("candle");
	public static final TagKey<Block> CARPET_FAMILY = bindFamily("carpet");
	public static final TagKey<Block> BUTTON_FAMILY = bindFamily("button");
	public static final TagKey<Block> LEVER_FAMILY = bindFamily("layer");
	public static final TagKey<Block> PRESSURE_PLATE_FAMILY = bindFamily("pressure_plate");
	public static final TagKey<Block> REDSTONE_WIRE_FAMILY = bindFamily("redstone_wire");
	public static final TagKey<Block> RAIL_FAMILY = bindFamily("rail");
	public static final TagKey<Block> SKULL_FAMILY = bindFamily("skull");

	public static TagKey<Block> bindFamily(Identifier id) {
		return TagKey.create(Registries.BLOCK, id.withPrefix("embed_family/"));
	}

	@ApiStatus.Internal
	private static TagKey<Block> bindFamily(String name) {
		return bindFamily(FrozenLibConstants.id(name));
	}
}
