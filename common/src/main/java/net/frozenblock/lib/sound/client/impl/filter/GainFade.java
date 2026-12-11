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

import java.util.Arrays;
import net.frozenblock.lib.sound.api.filter.AudioFilter;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public final class GainFade {
	public static final float NEAR_NEUTRAL = (float) Math.pow(10D, -0.4D / 20D);
	public static final int STEPS = 1024;
	private static final float[] CAPS = {0.5F, 0.2F, 0.2F};
	private final float[] current = {1F, 1F, 1F};
	private final float[] destination = {1F, 1F, 1F};
	private final float[] step = new float[3];
	private boolean filtered;
	private boolean clearing;

	public void set(float[] gains) {
		this.filtered = !neutral(gains);
		if (this.filtered) {
			System.arraycopy(gains, 0, this.current, 0, 3);
		} else {
			Arrays.fill(this.current, 1F);
		}
		System.arraycopy(this.current, 0, this.destination, 0, 3);
		this.clearing = false;
	}

	public void retarget(float[] target, int ticks) {
		this.clearing = neutral(target);
		if (this.clearing && !this.filtered) {
			this.clearing = false;
			return;
		}

		final int length = Math.max(ticks, 1);
		for (int i = 0; i < 3; i++) {
			this.destination[i] = this.clearing ? Math.max(this.current[i], NEAR_NEUTRAL) : target[i];
			this.step[i] = Math.min(Math.abs(this.destination[i] - this.current[i]) / length, CAPS[i]);
		}

		if (!this.clearing) this.filtered = true;
	}

	public boolean step() {
		boolean moved = false;
		for (int i = 0; i < 3; i++) {
			final float distance = this.destination[i] - this.current[i];
			if (distance == 0F) continue;

			this.current[i] = Math.abs(distance) <= this.step[i] + 1.0E-6F ? this.destination[i] : this.current[i] + Math.copySign(this.step[i], distance);
			moved = true;
		}

		if (moved || !this.clearing) return moved;

		this.clearing = false;
		this.filtered = false;
		Arrays.fill(this.current, 1F);
		Arrays.fill(this.destination, 1F);
		return true;
	}

	public boolean settled() {
		return !this.clearing && Arrays.equals(this.current, this.destination);
	}

	public int remaining() {
		int ticks = 0;
		for (int i = 0; i < 3; i++) {
			final float distance = Math.abs(this.destination[i] - this.current[i]);
			if (distance > 0F) ticks = Math.max(ticks, this.step[i] > 0F ? Mth.ceil(distance / this.step[i] - 1.0E-4F) : 1);
		}
		return ticks;
	}

	public void current(float[] out) {
		System.arraycopy(this.current, 0, out, 0, 3);
	}

	public long packed() {
		return this.filtered ? pack(this.current[0], this.current[1], this.current[2]) : 0L;
	}

	public static boolean neutral(float[] gains) {
		return gains[0] >= NEAR_NEUTRAL && gains[1] >= NEAR_NEUTRAL && gains[2] >= NEAR_NEUTRAL;
	}

	public static long pack(float gain, float gainLf, float gainHf) {
		return (long) quantize(gain) << 32 | (long) quantize(gainLf) << 16 | quantize(gainHf);
	}

	public static float unpack(long packed, int shift) {
		return Math.max((int) (packed >>> shift & 0xFFFFL) / (float) STEPS, AudioFilter.MIN_GAIN);
	}

	private static int quantize(float gain) {
		return Math.clamp(Math.round(gain * STEPS), 1, STEPS);
	}
}
