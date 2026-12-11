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
import net.frozenblock.lib.sound.api.binding.SoundBindingFile;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;

/**
 * Writes sound binding files to {@code assets/<namespace>/frozenlib/sound_binding/}.
 */
public abstract class SoundBindingProvider extends FrozenLibCodecProvider<SoundBindingFile> {

	protected SoundBindingProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries, PackOutput.Target.RESOURCE_PACK, "frozenlib/sound_binding", SoundBindingFile.CODEC);
	}

	@Override
	public String getName() {
		return "Sound binding";
	}
}
