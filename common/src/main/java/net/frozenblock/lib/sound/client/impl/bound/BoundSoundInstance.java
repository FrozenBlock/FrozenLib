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

import java.util.function.Predicate;
import net.frozenblock.lib.sound.api.bound.BoundSoundConditions;
import net.frozenblock.lib.sound.api.bound.BoundSoundSettings;
import net.frozenblock.lib.sound.client.api.EmitterSound;
import net.frozenblock.lib.sound.impl.networking.BoundSoundPacket;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public abstract class BoundSoundInstance extends AbstractTickableSoundInstance implements EmitterSound {
	private static final int KEEP_WHILE_FROM_TICK = 3;
	private final Entity emitter;
	private final Predicate<Entity> keepWhile;
	private final long seekTicks;
	private final boolean lasting;
	private int age;

	protected BoundSoundInstance(BoundSoundPacket sound, Entity emitter, long seekTicks) {
		super(sound.sound().value(), sound.source(), RandomSource.create(sound.seed()));
		final BoundSoundSettings settings = sound.settings();
		this.emitter = emitter;
		this.keepWhile = BoundSoundConditions.get(settings.keepWhile());
		this.seekTicks = seekTicks;
		this.lasting = settings.looping() || settings.lateJoin() == BoundSoundSettings.LateJoin.SEEK;
		this.volume = sound.volume();
		this.pitch = sound.pitch();
		this.looping = settings.looping();
		this.x = emitter.getX();
		this.y = emitter.getY();
		this.z = emitter.getZ();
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
	public boolean canPlaySound() {
		return !this.emitter.isSilent();
	}

	@Override
	public boolean canStartSilent() {
		return this.lasting;
	}

	@Override
	public void tick() {
		if (this.emitter.isRemoved() || ++this.age >= KEEP_WHILE_FROM_TICK && !this.keepWhile.test(this.emitter)) {
			this.stop();
			return;
		}
		this.x = this.emitter.getX();
		this.y = this.emitter.getY();
		this.z = this.emitter.getZ();
	}

	@Override
	public Entity emitter() {
		return this.emitter;
	}
}
