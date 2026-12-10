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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.data.frozenlib.tag.FrozenLibSoundEventTagsProvider;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;

public final class FrozenLibSoundBindingProvider implements DataProvider {
	private final PackOutput.PathProvider paths;

	public FrozenLibSoundBindingProvider(FabricPackOutput output) {
		this.paths = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "frozenlib/sound_binding");
	}

	@Override
	public CompletableFuture<?> run(CachedOutput output) {
		final JsonArray sounds = new JsonArray();
		for (ResourceKey<SoundEvent> sound : FrozenLibSoundEventTagsProvider.stepSounds()) sounds.add(sound.identifier().toString());
		final JsonObject file = new JsonObject();
		file.add("unbound_sounds", sounds);
		return DataProvider.saveStable(output, file, this.paths.json(FrozenLibConstants.id("step_sounds")));
	}

	@Override
	public String getName() {
		return "Sound binding";
	}
}
