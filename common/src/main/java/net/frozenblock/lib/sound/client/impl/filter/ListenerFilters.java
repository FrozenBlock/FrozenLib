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
import java.util.HashMap;
import java.util.Map;
import net.frozenblock.lib.sound.api.filter.AudioFilter;
import net.frozenblock.lib.sound.api.filter.AudioFilterFile;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public final class ListenerFilters {
	public static final int HOLD = 4;
	private static final float[] NEUTRAL = {1F, 1F, 1F};
	private final FilterPoint point = new FilterPoint();
	private final float[] gains = new float[3];
	private AudioFilterLoader.Loaded files = AudioFilterLoader.Loaded.EMPTY;
	private int[][] matched = new int[0][];
	private int[][] effective = new int[0][];
	private int[] effectiveCount = new int[0];
	private int[] hold = new int[0];
	private int[] top = new int[0];
	private int[] leaving = new int[0];
	private GainFade[] fades = new GainFade[0];
	private int version;
	private boolean ahead;
	private volatile AudioFilter current = AudioFilter.NEUTRAL;
	private volatile Map<String, Identifier> activeIds = Map.of();

	public void sync(AudioFilterLoader.Loaded files) {
		if (files.entries() == this.files.entries()) {
			this.files = files;
			return;
		}
		this.files = files;
		final int slots = files.slots();
		this.matched = new int[slots][];
		this.effective = new int[slots][];
		for (int slot = 0; slot < slots; slot++) {
			this.matched[slot] = new int[files.end(slot) - files.start(slot)];
			this.effective[slot] = new int[files.end(slot) - files.start(slot)];
		}
		this.effectiveCount = new int[slots];
		this.hold = new int[slots];
		this.top = new int[slots];
		Arrays.fill(this.top, -1);
		this.leaving = new int[slots];
		Arrays.fill(this.leaving, -1);
		this.fades = new GainFade[slots];
		for (int slot = 0; slot < slots; slot++) this.fades[slot] = new GainFade();
		this.version++;
		this.current = AudioFilter.NEUTRAL;
		this.activeIds = Map.of();
	}

	public void tick(AudioFilterLoader.Loaded files, @Nullable Level level, BlockPos pos, Vec3 position, boolean initialized) {
		this.sync(files);
		this.ahead = true;
		if (this.files.isEmpty()) return;
		final boolean sample = initialized && level != null;
		if (sample) this.point.atListener(level, pos, position);
		boolean changed = false;
		for (int slot = 0; slot < this.files.slots(); slot++) {
			int count = 0;
			if (sample) {
				for (int file = this.files.start(slot); file < this.files.end(slot); file++) {
					final AudioFilterFile data = this.files.file(file);
					if (data.testedAt().atListener() && this.point.matches(data.condition())) this.matched[slot][count++] = file;
				}
			}
			if (count > 0) {
				this.hold[slot] = 0;
				if (count != this.effectiveCount[slot] || !Arrays.equals(this.matched[slot], 0, count, this.effective[slot], 0, count)) {
					System.arraycopy(this.matched[slot], 0, this.effective[slot], 0, count);
					this.effectiveCount[slot] = count;
					changed = true;
				}
			} else if (this.effectiveCount[slot] > 0) {
				if (this.hold[slot] == 0) this.hold[slot] = HOLD;
				if (--this.hold[slot] == 0) {
					this.effectiveCount[slot] = 0;
					changed = true;
				}
			}
		}
		if (changed) this.version++;
		this.fade();
	}

	public void reset(AudioFilterLoader.Loaded files) {
		this.sync(files);
		boolean changed = false;
		for (int slot = 0; slot < this.files.slots(); slot++) {
			changed |= this.effectiveCount[slot] > 0;
			this.effectiveCount[slot] = 0;
			this.hold[slot] = 0;
			this.top[slot] = -1;
			this.leaving[slot] = -1;
			this.fades[slot].set(NEUTRAL);
		}
		if (changed) this.version++;
		this.current = AudioFilter.NEUTRAL;
		this.activeIds = Map.of();
	}

	private void fade() {
		boolean moved = false;
		boolean retargeted = false;
		for (int slot = 0; slot < this.files.slots(); slot++) {
			final int next = this.effectiveCount[slot] > 0 ? this.effective[slot][0] : -1;
			final int previous = this.top[slot];
			if (next != previous) {
				gains(this.files, next, this.gains);
				this.fades[slot].retarget(this.gains, fadeTicks(this.files, previous, next));
				this.leaving[slot] = previous;
				this.top[slot] = next;
				retargeted = true;
			}
			moved |= this.fades[slot].step();
			if (this.fades[slot].settled()) this.leaving[slot] = next;
		}
		if (moved) this.publishCurrent();
		if (retargeted) this.publishIds();
	}

	private void publishCurrent() {
		float gain = 1F;
		float gainLf = 1F;
		float gainHf = 1F;
		for (GainFade fade : this.fades) {
			fade.current(this.gains);
			gain *= this.gains[0];
			gainLf *= this.gains[1];
			gainHf *= this.gains[2];
		}
		this.current = gain >= 1F && gainLf >= 1F && gainHf >= 1F
			? AudioFilter.NEUTRAL
			: new AudioFilter(Math.max(gain, AudioFilter.MIN_GAIN), Math.max(gainLf, AudioFilter.MIN_GAIN), Math.max(gainHf, AudioFilter.MIN_GAIN));
	}

	private void publishIds() {
		final Map<String, Identifier> ids = new HashMap<>();
		for (int slot = 0; slot < this.files.slots(); slot++) {
			if (this.top[slot] >= 0) ids.put(this.files.slot(slot), this.files.id(this.top[slot]));
		}
		this.activeIds = Map.copyOf(ids);
	}

	public int winner(int slot, SoundSource category, Identifier sound) {
		for (int i = 0; i < this.effectiveCount[slot]; i++) {
			final int file = this.effective[slot][i];
			if (this.files.affects(file, category, sound)) return file;
		}
		return -1;
	}

	public int top(int slot) {
		return this.top[slot];
	}

	public int leaving(int slot) {
		return this.leaving[slot];
	}

	public GainFade fade(int slot) {
		return this.fades[slot];
	}

	public int version() {
		return this.version;
	}

	public void clearAhead() {
		this.ahead = false;
	}

	public boolean ahead() {
		return this.ahead;
	}

	public AudioFilter current() {
		return this.current;
	}

	public Map<String, Identifier> activeIds() {
		return this.activeIds;
	}

	public static void gains(AudioFilterLoader.Loaded files, int file, float[] out) {
		if (file < 0) {
			Arrays.fill(out, 1F);
			return;
		}
		final AudioFilter gains = files.file(file).gains();
		out[0] = gains.gain();
		out[1] = gains.gainLf();
		out[2] = gains.gainHf();
	}

	public static int fadeTicks(AudioFilterLoader.Loaded files, int previous, int next) {
		if (next >= 0) return Math.max(files.file(next).fadeIn(), 1);
		return previous >= 0 ? Math.max(files.file(previous).fadeOut(), 1) : 1;
	}
}
