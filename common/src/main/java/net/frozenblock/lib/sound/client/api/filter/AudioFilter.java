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

package net.frozenblock.lib.sound.client.api.filter;

import net.mehvahdjukaar.candlelight.api.ClientOnly;

/**
 * The gains a filter puts on world sounds, each from 0.001 to 1: overall, at 250 Hz, and at 5 kHz.
 *
 * Controls the gain of certain frequencies in audio.
 *
 * @param gain The overall gain.
 * @param gainLf The gain at 5kHz
 */
@ClientOnly
public record AudioFilter(float gain, float gainLf, float gainHf) {
	public static final AudioFilter NEUTRAL = new AudioFilter(1F, 1F, 1F);

	public boolean neutral() {
		return this.gain >= 1F && this.gainLf >= 1F && this.gainHf >= 1F;
	}
}
