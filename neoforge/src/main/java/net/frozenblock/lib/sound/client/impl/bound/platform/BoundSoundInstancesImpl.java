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

package net.frozenblock.lib.sound.client.impl.bound.platform;

import java.util.concurrent.CompletableFuture;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.sound.client.impl.bound.BoundBlockSoundInstance;
import net.frozenblock.lib.sound.client.impl.bound.BoundSoundInstance;
import net.frozenblock.lib.sound.client.impl.bound.SeekingStreams;
import net.frozenblock.lib.sound.impl.networking.BoundSoundPacket;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class BoundSoundInstancesImpl {

	public static BoundSoundInstance entity(BoundSoundPacket sound, Entity emitter, long seekTicks) {
		return new EntitySound(sound, emitter, seekTicks);
	}

	public static BoundBlockSoundInstance block(BoundSoundPacket sound, BlockPos pos, long seekTicks) {
		return new BlockSound(sound, pos, seekTicks);
	}

	private static final class EntitySound extends BoundSoundInstance {
		private EntitySound(BoundSoundPacket sound, Entity emitter, long seekTicks) {
			super(sound, emitter, seekTicks);
		}

		@Override
		public CompletableFuture<AudioStream> getStream(SoundBufferLibrary soundBuffers, Sound sound, boolean looping) {
			return SeekingStreams.open(soundBuffers, sound.getPath(), looping, this.seekTicks());
		}
	}

	private static final class BlockSound extends BoundBlockSoundInstance {
		private BlockSound(BoundSoundPacket sound, BlockPos pos, long seekTicks) {
			super(sound, pos, seekTicks);
		}

		@Override
		public CompletableFuture<AudioStream> getStream(SoundBufferLibrary soundBuffers, Sound sound, boolean looping) {
			return SeekingStreams.open(soundBuffers, sound.getPath(), looping, this.seekTicks());
		}
	}
}
