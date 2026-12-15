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

package net.frozenblock.lib.data.frozenlib;

import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.block.api.fire.FireTypes;
import net.frozenblock.lib.config.v2.entry.predicates.FrozenLibConfigPredicates;
import net.frozenblock.lib.data.frozenlib.tag.FrozenLibBlockTagsProvider;
import net.frozenblock.lib.data.frozenlib.tag.FrozenLibDimensionTypeTagsProvider;
import net.frozenblock.lib.data.frozenlib.tag.FrozenLibEntityTypeTagsProvider;
import net.frozenblock.lib.data.frozenlib.tag.FrozenLibFireTypeTagsProvider;
import net.frozenblock.lib.data.frozenlib.tag.FrozenLibFluidTagsProvider;
import net.frozenblock.lib.data.frozenlib.tag.FrozenLibSoundEventTagsProvider;
import net.frozenblock.lib.embedding.impl.data.FrozenLibEmbedFamilies;
import net.frozenblock.lib.entity.api.suffocation.SuffocationTypes;
import net.frozenblock.lib.levelgen.biome.api.modifications.data.selector.FrozenLibBiomeSelectors;
import net.frozenblock.lib.levelgen.material.api.FrozenLibMaterialConditions;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class FrozenLibDataGenerator implements DataGeneratorEntrypoint {

	@Override
	public void onInitializeDataGenerator(FabricDataGenerator generator) {
		final FabricDataGenerator.Pack pack = generator.createPack();

		pack.addProvider(FrozenLibRegistryProvider::new);
		pack.addProvider(FrozenLibBlockTagsProvider::new);
		pack.addProvider(FrozenLibFluidTagsProvider::new);
		pack.addProvider(FrozenLibEntityTypeTagsProvider::new);
		pack.addProvider(FrozenLibDimensionTypeTagsProvider::new);
		pack.addProvider(FrozenLibFireTypeTagsProvider::new);
		pack.addProvider(FrozenLibSoundEventTagsProvider::new);
		pack.addProvider(FrozenLibSoundBindingProvider::new);
		pack.addProvider(FrozenLibBlockCullingProvider::new);
	}

	@Override
	public void buildRegistry(RegistrySetBuilder builder) {
		builder.add(Registries.MATERIAL_CONDITION, FrozenLibMaterialConditions::bootstrap);
		builder.add(FrozenLibRegistries.CONFIG_PREDICATE, FrozenLibConfigPredicates::bootstrap);
		builder.add(FrozenLibRegistries.EMBED_FAMILY, FrozenLibEmbedFamilies::bootstrap);
		builder.add(FrozenLibRegistries.FIRE_TYPE, FireTypes::bootstrap);
		builder.add(FrozenLibRegistries.SUFFOCATION_TYPE, SuffocationTypes::bootstrap);
		builder.add(FrozenLibRegistries.BIOME_SELECTOR, FrozenLibBiomeSelectors::bootstrap);
	}

	@Override
	public String getEffectiveModId() {
		return FrozenLibConstants.MOD_ID;
	}
}
