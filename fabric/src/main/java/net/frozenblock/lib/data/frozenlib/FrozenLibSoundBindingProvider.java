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

package net.frozenblock.lib.data.frozenlib;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.data.api.SoundBindingProvider;
import net.frozenblock.lib.data.frozenlib.tag.FrozenLibSoundEventTagsProvider;
import net.frozenblock.lib.sound.api.binding.SoundBindingFile;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagEntry;

public final class FrozenLibSoundBindingProvider extends SoundBindingProvider {

	public FrozenLibSoundBindingProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void generate(HolderLookup.Provider registries, BiConsumer<Identifier, SoundBindingFile> files) {
		final List<TagEntry> sounds = FrozenLibSoundEventTagsProvider.stepSounds().stream().map(sound -> TagEntry.element(sound.identifier())).toList();
		files.accept(FrozenLibConstants.id("step_sounds"), new SoundBindingFile(List.of(), sounds));
	}
}
