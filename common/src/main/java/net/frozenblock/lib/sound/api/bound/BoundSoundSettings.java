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

import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.JukeboxSong;

/**
 * How a bound sound plays. A {@code lengthTicks} of 0 means unknown.
 */
public record BoundSoundSettings(boolean looping, int lengthTicks, LateJoin lateJoin, Identifier keepWhile, Optional<Component> nowPlaying) {

	public BoundSoundSettings {
		Objects.requireNonNull(lateJoin);
		Objects.requireNonNull(keepWhile);
		Objects.requireNonNull(nowPlaying);
		lengthTicks = Math.max(lengthTicks, 0);
	}

	public static BoundSoundSettings oneShot() {
		return new BoundSoundSettings(false, 0, LateJoin.SKIP, BoundSoundConditions.NOT_SILENT, Optional.empty());
	}

	public static BoundSoundSettings loop() {
		return new BoundSoundSettings(true, 0, LateJoin.FROM_START, BoundSoundConditions.NOT_SILENT, Optional.empty());
	}

	public static BoundSoundSettings song(JukeboxSong song) {
		return new BoundSoundSettings(false, song.lengthInTicks(), LateJoin.SEEK, BoundSoundConditions.NOT_SILENT, Optional.of(song.description()));
	}

	public BoundSoundSettings keepWhile(Identifier condition) {
		return new BoundSoundSettings(this.looping, this.lengthTicks, this.lateJoin, condition, this.nowPlaying);
	}

	public BoundSoundSettings lateJoin(LateJoin lateJoin) {
		return new BoundSoundSettings(this.looping, this.lengthTicks, lateJoin, this.keepWhile, this.nowPlaying);
	}

	/**
	 * What a player who starts tracking the emitter after a sound started hears.
	 */
	public enum LateJoin {
		SKIP,
		FROM_START,
		/**
		 * From where the sound is now, counted in the emitter's own ticks.
		 */
		SEEK
	}
}
