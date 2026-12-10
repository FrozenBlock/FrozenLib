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

package net.frozenblock.lib.sound.api.bound;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.sound.impl.bound.BoundSoundServer;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.JukeboxSong;

/**
 * Jukebox songs played by entities, bound to them under {@link #KEY}.
 */
@UtilityClass
public final class EntitySongs {
	/**
	 * The key songs play under, for entities and for vanilla jukebox blocks.
	 */
	public static final Identifier KEY = FrozenLibConstants.id("song");

	public static void play(Entity entity, Holder<JukeboxSong> song, long elapsedTicks) {
		final JukeboxSong value = song.value();
		BoundSounds.play(
			entity,
			KEY,
			value.soundEvent(),
			SoundSource.RECORDS,
			BoundSoundServer.SONG_VOLUME,
			1F,
			BoundSoundSettings.song(value),
			elapsedTicks
		);
	}

	public static void stop(Entity entity) {
		BoundSounds.stop(entity, KEY);
	}
}
