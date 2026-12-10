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

package net.frozenblock.lib.sound.client.impl.filter;

import com.mojang.blaze3d.audio.Channel;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.platform.ModLoader;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALCapabilities;
import org.lwjgl.openal.EXTEfx;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class FilterUploader {
	private static final List<String> FILTERING_MODS = List.of("sound_physics_remastered", "dsurround", "sound_physics_perfected", "acousticsystem");
	private static volatile boolean available;
	private static volatile int filter;
	private static int filterGain;
	private static int filterGainLf;
	private static int filterGainHf;
	@Nullable private static String filteringMod;
	private static boolean checkedMods;
	private static boolean reportedError;

	public static boolean available() {
		return available;
	}

	public static void start(long device) {
		filter = 0;
		if (filteringMod() != null) return;

		final ALCapabilities capabilities = AL.getCapabilities();
		if (!ALC10.alcIsExtensionPresent(device, "ALC_EXT_EFX")
			|| capabilities.alGenFilters == 0L
			|| capabilities.alDeleteFilters == 0L
			|| capabilities.alFilteri == 0L
			|| capabilities.alFilterf == 0L
		) {
			FrozenLibConstants.LOGGER.info("Audio filters are disabled: this sound device has no OpenAL effects extension");
			return;
		}

		available = true;
	}

	public static void stop() {
		available = false;
		final int created = filter;
		filter = 0;
		if (created != 0) {
			EXTEfx.alDeleteFilters(created);
			AL10.alGetError();
		}
	}

	private static @Nullable String filteringMod() {
		if (!checkedMods) {
			checkedMods = true;
			for (String mod : FILTERING_MODS) {
				if (!ModLoader.isModLoaded(mod)) continue;
				filteringMod = mod;
				FrozenLibConstants.LOGGER.info("Audio filters are disabled: mod {} filters sounds itself", mod);
				break;
			}
		}

		return filteringMod;
	}

	public static void syncChannels() {
		Minecraft.getInstance().getSoundManager().soundEngine.channelAccess.executeOnChannels(FilterUploader::sync);
	}

	private static void sync(Stream<Channel> channels) {
		if (!available) return;

		boolean uploaded = false;
		final Iterator<Channel> iterator = channels.iterator();
		while (iterator.hasNext()) uploaded |= ((FilteredChannel) iterator.next()).frozenLib$sync();
		if (uploaded) drain();
	}

	public static void upload(int source, long packed) {
		if (packed == 0L) {
			AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, EXTEfx.AL_FILTER_NULL);
			return;
		}

		int id = filter;
		if (id == 0) {
			id = EXTEfx.alGenFilters();
			if (id == 0) return;

			EXTEfx.alFilteri(id, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_BANDPASS);
			filterGain = GainFade.STEPS;
			filterGainLf = GainFade.STEPS;
			filterGainHf = GainFade.STEPS;
			filter = id;
		}

		final int gain = (int) (packed >>> 32 & 0xFFFFL);
		if (gain != filterGain) {
			EXTEfx.alFilterf(id, EXTEfx.AL_BANDPASS_GAIN, GainFade.unpack(packed, 32));
			filterGain = gain;
		}

		final int gainLf = (int) (packed >>> 16 & 0xFFFFL);
		if (gainLf != filterGainLf) {
			EXTEfx.alFilterf(id, EXTEfx.AL_BANDPASS_GAINLF, GainFade.unpack(packed, 16));
			filterGainLf = gainLf;
		}

		final int gainHf = (int) (packed & 0xFFFFL);
		if (gainHf != filterGainHf) {
			EXTEfx.alFilterf(id, EXTEfx.AL_BANDPASS_GAINHF, GainFade.unpack(packed, 0));
			filterGainHf = gainHf;
		}

		AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, id);
	}

	public static void drain() {
		final int error = AL10.alGetError();
		if (error == AL10.AL_NO_ERROR || reportedError) return;
		reportedError = true;
		FrozenLibConstants.LOGGER.warn("OpenAL error {} while filtering sounds", error);
	}
}
