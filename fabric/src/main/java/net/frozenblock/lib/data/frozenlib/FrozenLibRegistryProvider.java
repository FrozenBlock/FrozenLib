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

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
final class FrozenLibRegistryProvider extends FabricDynamicRegistryProvider {

	FrozenLibRegistryProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registriesFuture) {
		super(output, registriesFuture);
	}

	@Override
	protected void configure(HolderLookup.Provider registries, Entries entries) {
		entries.addAll(asLookup(entries.getLookup(Registries.MATERIAL_CONDITION)));
		entries.addAll(asLookup(entries.getLookup(FrozenLibRegistries.CONFIG_PREDICATE)));
		entries.addAll(asLookup(entries.getLookup(FrozenLibRegistries.EMBED_FAMILY)));
		entries.addAll(asLookup(entries.getLookup(FrozenLibRegistries.BLOCK_SHAPE_OVERRIDE)));
		entries.addAll(asLookup(entries.getLookup(FrozenLibRegistries.FIRE_TYPE)));
		entries.addAll(asLookup(entries.getLookup(FrozenLibRegistries.VARIANT_SPAWN_INJECTION)));
		entries.addAll(asLookup(entries.getLookup(FrozenLibRegistries.SUFFOCATION_TYPE)));
		entries.addAll(asLookup(entries.getLookup(FrozenLibRegistries.BIOME_SELECTOR)));
	}

	public static <T> HolderLookup.RegistryLookup<T> asLookup(HolderGetter<T> getter) {
		return (HolderLookup.RegistryLookup<T>) getter;
	}

	@Override
	public String getName() {
		return "FrozenLib Dynamic Registries";
	}
}
