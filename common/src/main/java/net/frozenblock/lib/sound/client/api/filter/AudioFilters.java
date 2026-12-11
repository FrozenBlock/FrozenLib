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

import java.util.Map;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.sound.api.filter.AudioFilter;
import net.frozenblock.lib.sound.client.impl.filter.AudioFilterEngine;
import net.frozenblock.lib.sound.client.impl.filter.FilterUploader;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.resources.Identifier;

/**
 * The filters resource packs put on world sounds from {@code frozenlib/audio_filter} files, as heard at the camera.
 */
@ClientOnly
@UtilityClass
public final class AudioFilters {

	/**
	 * @return whether the sound device can filter sounds and no other mod filters them
	 */
	public static boolean isAvailable() {
		return FilterUploader.available();
	}

	/**
	 * @return the combined gains of the filters active at the camera, applied only while {@link #isAvailable()}
	 */
	public static AudioFilter current() {
		return AudioFilterEngine.current();
	}

	/**
	 * @return the id of the filter that wins at the camera in each slot, by slot name
	 */
	public static Map<String, Identifier> activeIds() {
		return AudioFilterEngine.activeIds();
	}
}
