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

package net.frozenblock.lib.sound.api.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.tags.TagEntry;

/**
 * A file in {@code assets/<namespace>/frozenlib/sound_binding/}, which binds sounds on the client when the server doesn't: the
 * entity types whose sounds follow them, and the sounds that never do.
 */
public record SoundBindingFile(List<TagEntry> entities, List<TagEntry> unboundSounds) {
	public static final Codec<SoundBindingFile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		TagEntry.CODEC.listOf().optionalFieldOf("entities", List.of()).forGetter(SoundBindingFile::entities),
		TagEntry.CODEC.listOf().optionalFieldOf("unbound_sounds", List.of()).forGetter(SoundBindingFile::unboundSounds)
	).apply(instance, SoundBindingFile::new));

	public SoundBindingFile {
		entities = List.copyOf(entities);
		unboundSounds = List.copyOf(unboundSounds);
	}
}
