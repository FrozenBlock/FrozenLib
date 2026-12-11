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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.sound.api.filter.AudioFilter;
import net.frozenblock.lib.sound.api.filter.AudioFilterFile;
import net.frozenblock.lib.sound.client.api.EmitterSound;
import net.frozenblock.lib.sound.mixin.client.EntityBoundSoundInstanceAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class AudioFilterEngine {
	public static final double NEAR_LISTENER = 2.5D;
	static final ListenerFilters LISTENER = new ListenerFilters();
	static final List<SourceFilter> SOUNDS = new ArrayList<>();
	private static final FilterPoint POINT = new FilterPoint();
	private static final float[] START = new float[3];
	private static final float[] TARGET = new float[3];
	private static final float[] PART = new float[3];
	private static int[] measured = new int[0];
	private static int seenVersion;
	private static long cameraBlock = Long.MIN_VALUE;

	public static AudioFilter current() {
		return LISTENER.current();
	}

	public static Map<String, Identifier> activeIds() {
		return LISTENER.activeIds();
	}

	public static void tickListener(@Nullable Level level, BlockPos pos, Vec3 position, boolean initialized) {
		LISTENER.tick(AudioFilterLoader.loaded(), level, pos, position, initialized);
	}

	public static void resetListener() {
		LISTENER.reset(AudioFilterLoader.loaded());
	}

	public static @Nullable SourceFilter play(SoundInstance instance, ChannelAccess.ChannelHandle handle) {
		if (!FilterUploader.available() || instance.isRelative()) return null;

		final Minecraft minecraft = Minecraft.getInstance();
		if (!minecraft.isSameThread()) return null;

		final Camera camera = camera(minecraft);
		return open(instance, handle, AudioFilterLoader.loaded(), minecraft.level, listener(camera), camera == null ? null : camera.entity());
	}

	public static void tickSounds() {
		final Minecraft minecraft = Minecraft.getInstance();
		final Camera camera = camera(minecraft);
		if (tick(AudioFilterLoader.loaded(), minecraft.level, listener(camera), camera == null ? null : camera.entity())) FilterUploader.syncChannels();
	}

	static @Nullable SourceFilter open(
		SoundInstance instance,
		ChannelAccess.ChannelHandle handle,
		AudioFilterLoader.Loaded files,
		@Nullable Level level,
		@Nullable Vec3 listener,
		@Nullable Entity viewer
	) {
		if (instance.isRelative() || files.isEmpty() || !files.affectsAny(instance.getSource(), instance.getIdentifier())) return null;

		LISTENER.sync(files);
		final SourceFilter filter = new SourceFilter(instance, handle, files);
		if (level != null && instance.getAttenuation() == SoundInstance.Attenuation.LINEAR && files.testsSounds()) {
			final Entity emitter = emitter(instance);
			final boolean raise = emitter == null;
			final double x = raise ? instance.getX() : emitter.getX();
			final double y = raise ? instance.getY() : emitter.getEyeY();
			final double z = raise ? instance.getZ() : emitter.getZ();
			filter.tested = true;
			filter.moving = instance instanceof TickableSoundInstance && files.testsMovingSounds();
			filter.block = BlockPos.asLong(Mth.floor(x), Mth.floor(y), Mth.floor(z));
			filter.fromViewer = fromViewer(instance, emitter, viewer);
			filter.near = filter.fromViewer || close(instance, listener);
			if (!filter.fromViewer) {
				POINT.atSound(level, x, y, z, raise, false);
				measure(files, filter, filter.source);
				filter.inFluid = POINT.inFluid();
			}
		}

		for (int slot = 0; slot < files.slots(); slot++) filter.listener[slot] = LISTENER.winner(slot, filter.category, filter.sound);
		final int ticks = start(files, filter, START);
		target(files, filter, TARGET);
		filter.fade.set(START);
		filter.fade.retarget(TARGET, ticks);
		filter.fresh = LISTENER.ahead();
		filter.publish();
		SOUNDS.add(filter);
		return filter;
	}

	static boolean tick(AudioFilterLoader.Loaded files, @Nullable Level level, @Nullable Vec3 listener, @Nullable Entity viewer) {
		LISTENER.clearAhead();
		if (SOUNDS.isEmpty()) return false;

		LISTENER.sync(files);
		final boolean relisten = LISTENER.version() != seenVersion;
		seenVersion = LISTENER.version();
		final boolean cameraMoved = moveCamera(listener);
		boolean dirty = false;
		int kept = 0;
		for (int i = 0; i < SOUNDS.size(); i++) {
			final SourceFilter filter = SOUNDS.get(i);
			if (filter.handle.isStopped()) continue;

			SOUNDS.set(kept++, filter);
			int ticks = 0;
			if (filter.entries == files.entries()) {
				if (relisten) ticks = relisten(files, filter);
				if (filter.tested && level != null) ticks = Math.max(ticks, retest(files, filter, level, listener, viewer, cameraMoved));
				if (ticks > 0) {
					target(files, filter, TARGET);
					filter.fade.retarget(TARGET, ticks);
				}
			}

			final boolean moved = !filter.fresh && filter.fade.step();
			filter.fresh = false;
			if (moved || ticks > 0) dirty |= filter.publish();
		}

		SOUNDS.subList(kept, SOUNDS.size()).clear();
		return dirty;
	}

	public static void stopAll() {
		SOUNDS.clear();
	}

	private static int relisten(AudioFilterLoader.Loaded files, SourceFilter filter) {
		int ticks = 0;
		for (int slot = 0; slot < files.slots(); slot++) {
			final int next = LISTENER.winner(slot, filter.category, filter.sound);
			final int previous = filter.listener[slot];
			if (next == previous) continue;
			ticks = Math.max(ticks, ListenerFilters.fadeTicks(files, previous, next));
			filter.listener[slot] = next;
		}
		return ticks;
	}

	private static boolean moveCamera(@Nullable Vec3 listener) {
		if (listener == null) return false;
		final long block = BlockPos.asLong(Mth.floor(listener.x), Mth.floor(listener.y), Mth.floor(listener.z));
		if (block == cameraBlock) return false;
		cameraBlock = block;
		return true;
	}

	private static int retest(
		AudioFilterLoader.Loaded files,
		SourceFilter filter,
		Level level,
		@Nullable Vec3 listener,
		@Nullable Entity viewer,
		boolean cameraMoved
	) {
		final SoundInstance instance = filter.instance;
		if (filter.moving) {
			final Entity emitter = emitter(instance);
			if (emitter != null || !(instance instanceof EmitterSound)) return follow(files, filter, level, emitter, listener, viewer, cameraMoved);
			filter.moving = false;
		}
		if (filter.fromViewer || !cameraMoved && !filter.waiting) return 0;
		return settle(files, filter, close(instance, listener), filter.source, filter.inFluid);
	}

	private static int follow(
		AudioFilterLoader.Loaded files,
		SourceFilter filter,
		Level level,
		@Nullable Entity emitter,
		@Nullable Vec3 listener,
		@Nullable Entity viewer,
		boolean cameraMoved
	) {
		final SoundInstance instance = filter.instance;
		final boolean raise = emitter == null;
		final double x = raise ? instance.getX() : emitter.getX();
		final double y = raise ? instance.getY() : emitter.getEyeY();
		final double z = raise ? instance.getZ() : emitter.getZ();
		final long block = BlockPos.asLong(Mth.floor(x), Mth.floor(y), Mth.floor(z));
		final boolean entered = block != filter.block;
		if (!entered && !filter.waiting && (filter.fromViewer || !cameraMoved)) return 0;
		filter.block = block;
		final int slots = files.slots();
		if (measured.length < slots) measured = new int[slots];
		final boolean wasFromViewer = filter.fromViewer;
		filter.fromViewer = fromViewer(instance, emitter, viewer);
		boolean inFluid = filter.inFluid;
		if (filter.fromViewer) {
			Arrays.fill(measured, 0, slots, -1);
		} else if (entered || filter.waiting || wasFromViewer) {
			POINT.atSound(level, x, y, z, raise, filter.inFluid);
			measure(files, filter, measured);
			inFluid = POINT.inFluid();
		} else {
			System.arraycopy(filter.source, 0, measured, 0, slots);
		}
		return settle(files, filter, filter.fromViewer || close(instance, listener), measured, inFluid);
	}

	private static int settle(AudioFilterLoader.Loaded files, SourceFilter filter, boolean near, int[] winners, boolean inFluid) {
		final int slots = files.slots();
		if (near == filter.near && Arrays.equals(winners, 0, slots, filter.source, 0, slots)) {
			filter.inFluid = inFluid;
			filter.waiting = false;
			return 0;
		}
		if (!filter.waiting || near != filter.pendingNear || !Arrays.equals(winners, 0, slots, filter.pending, 0, slots)) {
			System.arraycopy(winners, 0, filter.pending, 0, slots);
			filter.pendingNear = near;
			filter.waiting = true;
			return 0;
		}
		int ticks = 0;
		for (int slot = 0; slot < slots; slot++) {
			final int previous = filter.near ? -1 : filter.source[slot];
			final int next = near ? -1 : winners[slot];
			if (previous != next) ticks = Math.max(ticks, ListenerFilters.fadeTicks(files, previous, next));
		}
		System.arraycopy(winners, 0, filter.source, 0, slots);
		filter.near = near;
		filter.inFluid = inFluid;
		filter.waiting = false;
		return ticks;
	}

	private static void measure(AudioFilterLoader.Loaded files, SourceFilter filter, int[] out) {
		for (int slot = 0; slot < files.slots(); slot++) {
			out[slot] = -1;
			for (int file = files.start(slot); file < files.end(slot); file++) {
				final AudioFilterFile data = files.file(file);
				if (data.testedAt().atSound() && files.affects(file, filter.category, filter.sound) && POINT.matches(data.condition())) {
					out[slot] = file;
					break;
				}
			}
		}
	}

	private static int start(AudioFilterLoader.Loaded files, SourceFilter filter, float[] out) {
		Arrays.fill(out, 1F);
		int ticks = 0;
		for (int slot = 0; slot < files.slots(); slot++) {
			final int heard = filter.listener[slot];
			final int own = filter.near ? -1 : filter.source[slot];
			final int leaving = LISTENER.leaving(slot);
			final boolean joins = heard == LISTENER.top(slot) && (leaving < 0 || files.affects(leaving, filter.category, filter.sound));
			if (joins) {
				final GainFade fade = LISTENER.fade(slot);
				fade.current(PART);
				ticks = Math.max(ticks, fade.remaining());
			} else {
				ListenerFilters.gains(files, heard, PART);
			}
			if (own >= 0) {
				final AudioFilter gains = files.file(own).gains();
				if (own == heard || joins && own == leaving) {
					PART[0] = Math.min(PART[0], gains.gain());
					PART[1] = Math.min(PART[1], gains.gainLf());
					PART[2] = Math.min(PART[2], gains.gainHf());
				} else {
					PART[0] *= gains.gain();
					PART[1] *= gains.gainLf();
					PART[2] *= gains.gainHf();
				}
			}
			for (int i = 0; i < 3; i++) out[i] *= PART[i];
		}
		floor(out);
		return ticks;
	}

	private static void target(AudioFilterLoader.Loaded files, SourceFilter filter, float[] out) {
		Arrays.fill(out, 1F);
		for (int slot = 0; slot < files.slots(); slot++) {
			final int heard = filter.listener[slot];
			final int own = filter.near ? -1 : filter.source[slot];
			if (heard >= 0) multiply(out, files.file(heard).gains());
			if (own >= 0 && own != heard) multiply(out, files.file(own).gains());
		}
		floor(out);
	}

	private static void multiply(float[] out, AudioFilter gains) {
		out[0] *= gains.gain();
		out[1] *= gains.gainLf();
		out[2] *= gains.gainHf();
	}

	private static void floor(float[] gains) {
		for (int i = 0; i < 3; i++) gains[i] = Math.max(gains[i], AudioFilter.MIN_GAIN);
	}

	private static boolean fromViewer(SoundInstance instance, @Nullable Entity emitter, @Nullable Entity viewer) {
		return viewer != null && (emitter == viewer || instance.getX() == viewer.getX() && instance.getY() == viewer.getY() && instance.getZ() == viewer.getZ());
	}

	private static boolean close(SoundInstance instance, @Nullable Vec3 listener) {
		return listener != null && listener.distanceToSqr(instance.getX(), instance.getY(), instance.getZ()) <= NEAR_LISTENER * NEAR_LISTENER;
	}

	@Nullable
	private static Entity emitter(SoundInstance instance) {
		if (instance instanceof EmitterSound sound) return sound.emitter();
		if (!(instance instanceof EntityBoundSoundInstance)) return null;
		final Entity entity = ((EntityBoundSoundInstanceAccessor) instance).frozenLib$getEntity();
		return entity.isRemoved() ? null : entity;
	}

	@Nullable
	private static Camera camera(Minecraft minecraft) {
		final GameRenderer renderer = minecraft.gameRenderer;
		return renderer == null ? null : renderer.mainCamera();
	}

	@Nullable
	private static Vec3 listener(@Nullable Camera camera) {
		return camera != null && camera.isInitialized() ? camera.position() : null;
	}
}
