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

package net.frozenblock.lib.data.api;

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;

/**
 * Runs a provider into a folder of the mod's pack, for its {@code subpacks} section to mount.
 * Tags written here replace the same tags at the pack's root while mounted.
 */
public record SubPackProvider(String folder, DataProvider provider) implements DataProvider {
	public static <T extends DataProvider> SubPackProvider of(
		String folder,
		FabricPackOutput output,
		CompletableFuture<HolderLookup.Provider> registries,
		FabricDataGenerator.Pack.RegistryDependentFactory<T> factory
	) {
		final FabricPackOutput inFolder = new FabricPackOutput(output.getModContainer(), output.getOutputFolder().resolve(folder), output.isStrictValidationEnabled());
		return new SubPackProvider(folder, factory.create(inFolder, registries));
	}

	@Override
	public CompletableFuture<?> run(CachedOutput output) {
		return this.provider.run(output);
	}

	@Override
	public String getName() {
		return this.provider.getName() + " in " + this.folder;
	}
}
