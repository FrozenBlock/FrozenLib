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

package net.frozenblock.lib.sound.client.impl.binding;

import net.frozenblock.lib.sound.client.api.EmitterSound;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public final class EmitterSoundInstance extends EntityBoundSoundInstance implements EmitterSound {
	private final Entity emitter;
	private final boolean fromPosition;
	private final double offsetX;
	private final double offsetY;
	private final double offsetZ;
	private boolean released;

	public EmitterSoundInstance(SoundEvent sound, SoundSource source, float volume, float pitch, Entity emitter, long seed) {
		this(sound, source, volume, pitch, emitter, seed, false, emitter.getX(), emitter.getY(), emitter.getZ());
	}

	public EmitterSoundInstance(SoundEvent sound, SoundSource source, float volume, float pitch, Entity emitter, long seed, double x, double y, double z) {
		this(sound, source, volume, pitch, emitter, seed, true, x, y, z);
	}

	private EmitterSoundInstance(
		SoundEvent sound,
		SoundSource source,
		float volume,
		float pitch,
		Entity emitter,
		long seed,
		boolean fromPosition,
		double x,
		double y,
		double z
	) {
		super(sound, source, volume, pitch, emitter, seed);
		this.emitter = emitter;
		this.fromPosition = fromPosition;
		this.offsetX = x - emitter.getX();
		this.offsetY = y - emitter.getY();
		this.offsetZ = z - emitter.getZ();
		this.x = x;
		this.y = y;
		this.z = z;
	}

	@Override
	public boolean canPlaySound() {
		return this.fromPosition || super.canPlaySound();
	}

	@Override
	public void tick() {
		if (this.released) return;

		if (this.emitter.isRemoved()) {
			this.released = true;
		} else {
			this.follow();
		}
	}

	@Override
	public @Nullable Entity emitter() {
		return this.released ? null : this.emitter;
	}

	public SoundInstance fixed() {
		return new SimpleSoundInstance(
			this.identifier,
			this.source,
			this.volume,
			this.pitch,
			this.random,
			false,
			0,
			this.attenuation,
			this.x,
			this.y,
			this.z,
			this.relative
		);
	}

	private void follow() {
		this.x = this.emitter.getX() + this.offsetX;
		this.y = this.emitter.getY() + this.offsetY;
		this.z = this.emitter.getZ() + this.offsetZ;
	}
}
