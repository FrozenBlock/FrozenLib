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

import net.frozenblock.lib.sound.api.bound.BoundSoundSettings;
import net.frozenblock.lib.sound.impl.networking.BoundSoundPacket;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public abstract class BoundBlockSoundInstance extends AbstractSoundInstance {
	private final long seekTicks;
	private final boolean lasting;

	protected BoundBlockSoundInstance(BoundSoundPacket sound, BlockPos pos, long seekTicks) {
		super(sound.sound().value(), sound.source(), RandomSource.create(sound.seed()));
		final BoundSoundSettings settings = sound.settings();
		this.seekTicks = seekTicks;
		this.lasting = settings.looping() || settings.lateJoin() == BoundSoundSettings.LateJoin.SEEK;
		this.volume = sound.volume();
		this.pitch = sound.pitch();
		this.looping = settings.looping();
		this.x = pos.getX() + 0.5D;
		this.y = pos.getY() + 0.5D;
		this.z = pos.getZ() + 0.5D;
	}

	public long seekTicks() {
		return this.seekTicks;
	}

	@Override
	public boolean resolveAndSelectSound(SoundManager soundManager) {
		if (!super.resolveAndSelectSound(soundManager)) return false;
		this.sound = SeekingStreams.streamed(this.sound, this.seekTicks);
		return true;
	}

	@Override
	public boolean canStartSilent() {
		return this.lasting;
	}
}
