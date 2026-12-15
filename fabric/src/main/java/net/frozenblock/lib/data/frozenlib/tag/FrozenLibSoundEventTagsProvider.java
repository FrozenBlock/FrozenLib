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

package net.frozenblock.lib.data.frozenlib.tag;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Comparator;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.frozenblock.lib.tag.api.FrozenLibSoundEventTags;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.sounds.BlockSoundCollection;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class FrozenLibSoundEventTagsProvider extends FabricTagsProvider<SoundEvent> {

	public FrozenLibSoundEventTagsProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.SOUND_EVENT, registries);
	}

	@Override
	protected void addTags(HolderLookup.Provider registries) {
		this.builder(FrozenLibSoundEventTags.UNBOUND_SOUNDS).addAll(stepSounds());
	}

	public static TreeSet<ResourceKey<SoundEvent>> stepSounds() {
		final TreeSet<ResourceKey<SoundEvent>> sounds = new TreeSet<>(Comparator.comparing(key -> key.identifier().toString()));
		for (Field field : SoundEvents.class.getFields()) {
			if (!Modifier.isStatic(field.getModifiers()) || field.getType() != BlockSoundCollection.class) continue;
			try {
				@SuppressWarnings("unchecked")
				final BlockSoundCollection<Optional<Holder<SoundEvent>>> collection = (BlockSoundCollection<Optional<Holder<SoundEvent>>>) field.get(null);
				collection.stepSound().flatMap(Holder::unwrapKey).ifPresent(sounds::add);
			} catch (IllegalAccessException exception) {
				throw new IllegalStateException("Could not read the block sound collection " + field.getName(), exception);
			}
		}
		return sounds;
	}
}
