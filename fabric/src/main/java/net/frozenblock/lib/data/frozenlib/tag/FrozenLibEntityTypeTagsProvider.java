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
import net.frozenblock.lib.tag.api.FrozenLibEntityTypeTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EntityTypeIds;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class FrozenLibEntityTypeTagsProvider extends FabricTagsProvider.EntityTypeTagsProvider {

	public FrozenLibEntityTypeTagsProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void addTags(HolderLookup.Provider arg) {
		this.tag(FrozenLibEntityTypeTags.SCARES_PIGLIN)
			.add(EntityTypeIds.ZOMBIFIED_PIGLIN)
			.add(EntityTypeIds.ZOGLIN);

		this.tag(FrozenLibEntityTypeTags.ALWAYS_BURNS_WITH_DEFAULT_FIRE)
			.add(EntityTypeIds.BLAZE);

		this.tag(FrozenLibEntityTypeTags.BLAZES)
			.add(EntityTypeIds.BLAZE);

		this.tag(FrozenLibEntityTypeTags.HOGLINS)
			.add(EntityTypeIds.HOGLIN, EntityTypeIds.ZOGLIN);

		this.tag(FrozenLibEntityTypeTags.GHOST_LIKE)
			.add(EntityTypeIds.VEX);

		this.tag(FrozenLibEntityTypeTags.SPIDERS)
			.add(EntityTypeIds.SPIDER, EntityTypeIds.CAVE_SPIDER);

		this.tag(FrozenLibEntityTypeTags.HORSES)
			.add(EntityTypeIds.HORSE, EntityTypeIds.ZOMBIE_HORSE, EntityTypeIds.SKELETON_HORSE);

		this.tag(FrozenLibEntityTypeTags.EQUINES)
			.add(EntityTypeIds.DONKEY, EntityTypeIds.MULE)
			.addOptionalTag(FrozenLibEntityTypeTags.HORSES);

		this.tag(FrozenLibEntityTypeTags.CAMELS)
			.add(EntityTypeIds.CAMEL, EntityTypeIds.CAMEL_HUSK);

		this.tag(FrozenLibEntityTypeTags.NAUTILI)
			.add(EntityTypeIds.NAUTILUS, EntityTypeIds.ZOMBIE_NAUTILUS);

		this.tag(FrozenLibEntityTypeTags.GOLEMS)
			.add(EntityTypeIds.SNOW_GOLEM, EntityTypeIds.IRON_GOLEM, EntityTypeIds.COPPER_GOLEM);

		this.tag(FrozenLibEntityTypeTags.ON_FIRE)
			.add(EntityTypeIds.FIREBALL, EntityTypeIds.SMALL_FIREBALL)
			.addOptionalTag(FrozenLibEntityTypeTags.BLAZES);

		this.tag(EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)
			.addOptionalTag(FrozenLibEntityTypeTags.BLAZES);

		this.tag(EntityTypeTags.FALL_DAMAGE_IMMUNE)
			.addOptionalTag(FrozenLibEntityTypeTags.BLAZES);

		this.tag(FrozenLibEntityTypeTags.EMITS_BOUND_SOUNDS);
	}
}
