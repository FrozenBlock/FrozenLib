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
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.ApiStatus;

@UtilityClass
public final class FrozenLibEmbedFluidTags {
	public static final TagKey<Fluid> WATER_FAMILY = family(EmbedFamilyIds.WATER);
	public static final TagKey<Fluid> LAVA_FAMILY = family(EmbedFamilyIds.LAVA);
	public static final TagKey<Fluid> ICHOR_FAMILY = family(EmbedFamilyIds.ICHOR);

	public static TagKey<Fluid> family(ResourceKey<EmbedFamily> family) {
		return TagKey.create(Registries.FLUID, family.identifier().withPrefix("embed_family/"));
	}

	@ApiStatus.Internal
	private static TagKey<Fluid> bind(String name) {
		return TagKey.create(Registries.FLUID, FrozenLibConstants.id("embed/" + name));
	}
}
