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
import net.frozenblock.lib.sound.impl.bound.BoundSoundServer;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * Sounds bound to an entity by the server, following it on clients that track it.
 * Playing under a key replaces the sound playing under it.
 * <p>
 * Call on the server thread. Nothing is saved; calls on a client level do nothing.
 */
@UtilityClass
public final class BoundSounds {

	public static void play(
		Entity emitter,
		Identifier key,
		Holder<SoundEvent> sound,
		SoundSource source,
		float volume,
		float pitch,
		BoundSoundSettings settings
	) {
		BoundSoundServer.play(emitter, key, sound, source, volume, pitch, settings, 0L);
	}

	/**
	 * Plays a sound as if it started {@code elapsedTicks} ago.
	 * A sound already past its length stops the one playing under the key instead.
	 */
	public static void play(
		Entity emitter,
		Identifier key,
		Holder<SoundEvent> sound,
		SoundSource source,
		float volume,
		float pitch,
		BoundSoundSettings settings,
		long elapsedTicks
	) {
		BoundSoundServer.play(emitter, key, sound, source, volume, pitch, settings, elapsedTicks);
	}

	public static void stop(Entity emitter, Identifier key) {
		BoundSoundServer.stop(emitter, key);
	}

	/**
	 * @return whether a sound plays under the key and has not reached its length
	 */
	public static boolean isPlaying(Entity emitter, Identifier key) {
		return BoundSoundServer.isPlaying(emitter, key);
	}
}
