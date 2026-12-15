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

package net.frozenblock.lib.embedding.api.reference;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.jetbrains.annotations.ApiStatus;

/**
 * The embed families FrozenLib ships. A Block joins a family through the family's {@link TagKey member tag},
 * found in {@link net.frozenblock.lib.tag.api.FrozenLibEmbedBlockTags} and {@link net.frozenblock.lib.tag.api.FrozenLibEmbedFluidTags}.
 */
@UtilityClass
public final class EmbedFamilyIds {
	public static final ResourceKey<EmbedFamily> WATER = createKey("water");
	public static final ResourceKey<EmbedFamily> LAVA = createKey("lava");
	public static final ResourceKey<EmbedFamily> ICHOR = createKey("ichor");
	public static final ResourceKey<EmbedFamily> SNOW_LAYER = createKey("snow_layer");
	public static final ResourceKey<EmbedFamily> SLAB = createKey("slab");
	public static final ResourceKey<EmbedFamily> TORCH = createKey("torch");
	public static final ResourceKey<EmbedFamily> REDSTONE_TORCH = createKey("redstone_torch");
	public static final ResourceKey<EmbedFamily> LANTERN = createKey("lantern");
	public static final ResourceKey<EmbedFamily> CANDLE = createKey("candle");
	public static final ResourceKey<EmbedFamily> CARPET = createKey("carpet");
	public static final ResourceKey<EmbedFamily> BUTTON = createKey("button");
	public static final ResourceKey<EmbedFamily> LEVER = createKey("lever");
	public static final ResourceKey<EmbedFamily> PRESSURE_PLATE = createKey("pressure_plate");
	public static final ResourceKey<EmbedFamily> REDSTONE_DUST = createKey("redstone_dust");
	public static final ResourceKey<EmbedFamily> RAIL = createKey("rail");
	public static final ResourceKey<EmbedFamily> SKULL = createKey("skull");


	@ApiStatus.Internal
	private static ResourceKey<EmbedFamily> createKey(String name) {
		return ResourceKey.create(FrozenLibRegistries.EMBED_FAMILY, FrozenLibConstants.id(name));
	}
}
