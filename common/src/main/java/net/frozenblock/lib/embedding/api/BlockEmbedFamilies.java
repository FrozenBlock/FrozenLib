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

package net.frozenblock.lib.embedding.api;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

/**
 * The embed families FrozenLib ships. A block joins a family through the family's member tag,
 * {@code data/<namespace>/tags/block/embed_family/<name>.json} ({@code tags/fluid/} for fluids).
 */
@UtilityClass
public final class BlockEmbedFamilies {
	public static final Identifier WATER = FrozenLibConstants.id("water");
	public static final Identifier LAVA = FrozenLibConstants.id("lava");
	public static final Identifier SNOW_LAYER = FrozenLibConstants.id("snow_layer");
	public static final Identifier SLAB = FrozenLibConstants.id("slab");
	public static final Identifier TORCH = FrozenLibConstants.id("torch");
	public static final Identifier REDSTONE_TORCH = FrozenLibConstants.id("redstone_torch");
	public static final Identifier LANTERN = FrozenLibConstants.id("lantern");
	public static final Identifier CANDLE = FrozenLibConstants.id("candle");
	public static final Identifier CARPET = FrozenLibConstants.id("carpet");
	public static final Identifier BUTTON = FrozenLibConstants.id("button");
	public static final Identifier LEVER = FrozenLibConstants.id("lever");
	public static final Identifier PRESSURE_PLATE = FrozenLibConstants.id("pressure_plate");
	public static final Identifier REDSTONE_WIRE = FrozenLibConstants.id("redstone_wire");
	public static final Identifier RAIL = FrozenLibConstants.id("rail");
	public static final Identifier SKULL = FrozenLibConstants.id("skull");
	public static final TagKey<Fluid> WATER_MEMBERS = fluidMembers(WATER);
	public static final TagKey<Fluid> LAVA_MEMBERS = fluidMembers(LAVA);
	public static final TagKey<Block> SNOW_LAYER_MEMBERS = blockMembers(SNOW_LAYER);
	public static final TagKey<Block> SLAB_MEMBERS = blockMembers(SLAB);
	public static final TagKey<Block> TORCH_MEMBERS = blockMembers(TORCH);
	public static final TagKey<Block> REDSTONE_TORCH_MEMBERS = blockMembers(REDSTONE_TORCH);
	public static final TagKey<Block> LANTERN_MEMBERS = blockMembers(LANTERN);
	public static final TagKey<Block> CANDLE_MEMBERS = blockMembers(CANDLE);
	public static final TagKey<Block> CARPET_MEMBERS = blockMembers(CARPET);
	public static final TagKey<Block> BUTTON_MEMBERS = blockMembers(BUTTON);
	public static final TagKey<Block> LEVER_MEMBERS = blockMembers(LEVER);
	public static final TagKey<Block> PRESSURE_PLATE_MEMBERS = blockMembers(PRESSURE_PLATE);
	public static final TagKey<Block> REDSTONE_WIRE_MEMBERS = blockMembers(REDSTONE_WIRE);
	public static final TagKey<Block> RAIL_MEMBERS = blockMembers(RAIL);
	public static final TagKey<Block> SKULL_MEMBERS = blockMembers(SKULL);

	public static TagKey<Block> blockMembers(Identifier family) {
		return TagKey.create(Registries.BLOCK, family.withPrefix("embed_family/"));
	}

	public static TagKey<Fluid> fluidMembers(Identifier family) {
		return TagKey.create(Registries.FLUID, family.withPrefix("embed_family/"));
	}
}
