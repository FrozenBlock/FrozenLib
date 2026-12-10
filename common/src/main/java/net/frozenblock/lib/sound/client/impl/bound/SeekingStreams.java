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

package net.frozenblock.lib.sound.client.impl.bound;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.sound.mixin.client.bound.SoundBufferLibraryAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.LoopingAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.Util;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class SeekingStreams {
	private static final Set<Identifier> FAILED = ConcurrentHashMap.newKeySet();

	public static CompletableFuture<AudioStream> open(SoundBufferLibrary library, Identifier path, boolean looping, long seekTicks) {
		if (seekTicks <= 0L) return library.getStream(path, looping);
		final ResourceProvider resources = ((SoundBufferLibraryAccessor) library).frozenLib$getResourceManager();
		return CompletableFuture.supplyAsync(() -> stream(resources, path, looping, seekTicks), Util.nonCriticalIoPool());
	}

	@Nullable
	public static Sound streamed(@Nullable Sound sound, long seekTicks) {
		if (seekTicks <= 0L || sound == null || sound.shouldStream()) {
			return sound;
		}
		return new Sound(
			sound.getLocation(),
			sound.getVolume(),
			sound.getPitch(),
			sound.getWeight(),
			sound.getType(),
			true,
			sound.shouldPreload(),
			sound.getAttenuationDistance()
		);
	}

	static AudioStream stream(ResourceProvider resources, Identifier path, boolean looping, long seekTicks) {
		try {
			return seek(resources.open(path), looping, seekTicks);
		} catch (IOException | RuntimeException exception) {
			if (FAILED.add(path)) FrozenLibConstants.LOGGER.warn("Could not start {} {} ticks in, playing it from the start", path, seekTicks, exception);
		}
		try {
			return seek(resources.open(path), looping, 0L);
		} catch (IOException exception) {
			throw new CompletionException(exception);
		}
	}

	private static AudioStream seek(InputStream input, boolean looping, long seekTicks) throws IOException {
		try {
			if (looping) return new LoopingAudioStream(new SeekOnce(seekTicks), input);
			return seekTicks > 0L ? new SeekingAudioStream(input, seekTicks) : new JOrbisAudioStream(input);
		} catch (IOException | RuntimeException exception) {
			input.close();
			throw exception;
		}
	}

	private static final class SeekOnce implements LoopingAudioStream.AudioStreamProvider {
		private long seekTicks;

		private SeekOnce(long seekTicks) {
			this.seekTicks = seekTicks;
		}

		@Override
		public AudioStream create(InputStream input) throws IOException {
			final long ticks = this.seekTicks;
			this.seekTicks = 0L;
			return ticks > 0L ? new SeekingAudioStream(input, ticks) : new JOrbisAudioStream(input);
		}
	}
}
