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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.event.api.events.client.ClientChunkLifecycleEvents;
import net.frozenblock.lib.event.api.events.client.ClientEntityLifecycleEvents;
import net.frozenblock.lib.event.api.events.client.ClientTickEvents;
import net.frozenblock.lib.networking.api.ClientNetworkingHelper;
import net.frozenblock.lib.sound.api.bound.BoundSoundSettings;
import net.frozenblock.lib.sound.api.bound.EntitySongs;
import net.frozenblock.lib.sound.impl.bound.BoundSoundServer;
import net.frozenblock.lib.sound.impl.networking.BoundSoundPacket;
import net.frozenblock.lib.sound.impl.networking.BoundSoundStopPacket;
import net.frozenblock.lib.sound.impl.networking.BoundSoundTarget;
import net.frozenblock.lib.sound.impl.networking.SoundBindingPacket;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class BoundSoundsClient {
	private static final int SONG_LIMIT = 5;
	private static final double NOW_PLAYING_RANGE = 64D;
	private static final double SWAP_MARGIN = 8D;
	private static final int SWAP_INTERVAL = 20;
	private static final float ATTENUATION_DISTANCE = 16F;
	private static final List<Entry> ENTRIES = new ArrayList<>();
	private static final List<Entry> PLAYING = new ArrayList<>();
	private static final List<Entry> NEAREST = new ArrayList<>();
	private static long ticks;
	private static int waiting;
	private static int releasing;
	private static boolean restarting;

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(BoundSoundsClient::tick);
		ClientEntityLifecycleEvents.ENTITY_UNLOAD.register((entity, level) -> forgetEntity(entity));
		ClientChunkLifecycleEvents.CHUNK_LOAD.register((level, chunk) -> forgetChunk(chunk.getPos(), false));
		ClientChunkLifecycleEvents.CHUNK_UNLOAD.register((level, chunk) -> forgetChunk(chunk.getPos(), true));
	}

	public static void receive(BoundSoundPacket packet, Minecraft minecraft) {
		final ClientLevel level = minecraft.level;
		if (level == null) return;

		switch (packet.target()) {
			case BoundSoundTarget.OfEntity(int id) -> {
				final Entity emitter = level.getEntity(id);
				if (emitter != null) add(minecraft, new Entry(packet, emitter, null), true);
			}
			case BoundSoundTarget.OfBlock(BlockPos pos) -> add(minecraft, new Entry(packet, null, pos), true);
		}
	}

	public static void receiveStop(BoundSoundStopPacket packet, Minecraft minecraft) {
		final ClientLevel level = minecraft.level;
		if (level == null || ENTRIES.isEmpty()) return;

		switch (packet.target()) {
			case BoundSoundTarget.OfEntity(int id) -> {
				final Entity emitter = level.getEntity(id);
				if (emitter != null) remove(minecraft, find(emitter, null, packet.key()));
			}
			case BoundSoundTarget.OfBlock(BlockPos pos) -> remove(minecraft, find(null, pos, packet.key()));
		}
	}

	public static void playJukebox(BlockPos pos, Holder<JukeboxSong> song) {
		final JukeboxSong value = song.value();
		final BoundSoundPacket sound = new BoundSoundPacket(
			BoundSoundTarget.of(pos),
			EntitySongs.KEY,
			value.soundEvent(),
			SoundSource.RECORDS,
			BoundSoundServer.SONG_VOLUME,
			1F,
			pos.asLong(),
			BoundSoundSettings.song(value),
			0L
		);
		add(Minecraft.getInstance(), new Entry(sound, null, pos.immutable()), false);
	}

	public static void stopJukebox(BlockPos pos) {
		if (!ENTRIES.isEmpty()) remove(Minecraft.getInstance(), find(null, pos, EntitySongs.KEY));
	}

	public static void beforeEngineReload(SoundEngine engine) {
		for (Entry entry : ENTRIES) {
			if (entry.instance == null || !engine.isActive(entry.instance)) continue;

			entry.restart = true;
			restarting = true;
		}
	}

	public static void beforeStopSounds(@Nullable Identifier sound, @Nullable SoundSource source) {
		if (waiting == 0) return;

		for (Entry entry : ENTRIES) {
			if (!entry.waiting || source != null && entry.sound.source() != source) continue;
			if (sound != null && !sound.equals(entry.sound.sound().value().location())) continue;

			entry.waiting = false;
			waiting--;
		}
	}

	public static void clear() {
		final SoundManager sounds = Minecraft.getInstance().getSoundManager();
		for (Entry entry : ENTRIES) if (entry.instance != null) sounds.stop(entry.instance);
		ENTRIES.clear();
		waiting = 0;
		releasing = 0;
		restarting = false;
	}

	private static void tick(Minecraft minecraft) {
		releasing = 0;
		if (minecraft.isPaused()) return;

		ticks++;
		if (ENTRIES.isEmpty()) return;

		if (restarting) restart(minecraft);

		final boolean periodic = ticks % SWAP_INTERVAL == 0L;
		if (waiting > 0 || periodic) balance(minecraft, periodic);
	}

	private static void add(Minecraft minecraft, Entry entry, boolean announce) {
		remove(minecraft, find(entry.emitter, entry.pos, entry.sound.key()));
		if (entry.sound.settings().lateJoin() == BoundSoundSettings.LateJoin.SKIP && entry.sound.elapsedTicks() > 0L) return;

		ENTRIES.add(entry);
		entry.announce = announce && entry.sound.elapsedTicks() == 0L;
		if (entry.song && !claimSlot(minecraft, entry)) {
			entry.waiting = true;
			waiting++;
			return;
		}

		start(minecraft, entry);
	}

	private static void restart(Minecraft minecraft) {
		restarting = false;
		for (Entry entry : ENTRIES) {
			if (!entry.restart) continue;

			entry.restart = false;
			entry.instance = null;
			if (entry.song) {
				entry.waiting = true;
				waiting++;
			} else if (entry.sound.settings().looping() || entry.sound.settings().lateJoin() == BoundSoundSettings.LateJoin.FROM_START) {
				start(minecraft, entry);
			}
		}
	}

	private static boolean claimSlot(Minecraft minecraft, Entry entry) {
		final SoundManager sounds = minecraft.getSoundManager();
		final Vec3 listener = getListenerPosition(minecraft);
		if (entry.audible(sounds, listener)) {
			int playing = 0;
			Entry farthest = null;
			for (Entry other : ENTRIES) {
				if (!other.song || other.instance == null || !sounds.isActive(other.instance)) continue;

				playing++;
				if (farthest == null || other.distanceTo(listener) > farthest.distanceTo(listener)) farthest = other;
			}
			if (playing + releasing < SONG_LIMIT) return true;

			if (listener != null && farthest != null && entry.distanceTo(listener) + SWAP_MARGIN < farthest.distanceTo(listener)) {
				demote(sounds, farthest);
				return false;
			}
		}

		entry.announce = false;
		return false;
	}

	private static void balance(Minecraft minecraft, boolean periodic) {
		final SoundManager sounds = minecraft.getSoundManager();
		final Vec3 listener = getListenerPosition(minecraft);
		int playing = 0;
		for (Entry entry : ENTRIES) {
			if (!entry.song) continue;

			if (entry.waiting && entry.over()) {
				entry.waiting = false;
				waiting--;
			} else if (entry.instance != null) {
				if (sounds.isActive(entry.instance)) {
					playing++;
				} else {
					entry.instance = null;
				}
			}
		}
		while (waiting > 0 && playing < SONG_LIMIT) {
			final Entry next = nearestWaiting(sounds, listener);
			if (next == null) break;
			if (wake(minecraft, next)) playing++;
		}
		if (periodic && listener != null) swap(sounds, listener);
	}

	private static void swap(SoundManager sounds, Vec3 listener) {
		for (Entry entry : ENTRIES) {
			if (!entry.song) continue;
			if (entry.instance != null) {
				if (entry.distanceTo(listener) > entry.range(sounds) + SWAP_MARGIN) {
					demote(sounds, entry);
				} else {
					PLAYING.add(entry);
				}
			} else if (entry.waiting && entry.audible(sounds, listener)) {
				NEAREST.add(entry);
			}
		}

		PLAYING.sort(Comparator.comparingDouble(entry -> -entry.distanceTo(listener)));
		NEAREST.sort(Comparator.comparingDouble(entry -> entry.distanceTo(listener)));
		final int free = Math.max(SONG_LIMIT - PLAYING.size(), 0);
		for (int i = 0; i < PLAYING.size() && free + i < NEAREST.size(); i++) {
			if (NEAREST.get(free + i).distanceTo(listener) + SWAP_MARGIN >= PLAYING.get(i).distanceTo(listener)) break;
			demote(sounds, PLAYING.get(i));
		}

		PLAYING.clear();
		NEAREST.clear();
	}

	private static boolean wake(Minecraft minecraft, Entry entry) {
		entry.waiting = false;
		waiting--;
		return start(minecraft, entry);
	}

	private static void demote(SoundManager sounds, Entry entry) {
		release(sounds, entry);
		entry.instance = null;
		entry.waiting = true;
		waiting++;
	}

	private static void release(SoundManager sounds, Entry entry) {
		if (entry.instance == null) return;

		sounds.stop(entry.instance);
		if (entry.song) releasing++;
	}

	private static boolean start(Minecraft minecraft, Entry entry) {
		final boolean announce = entry.announce;
		entry.announce = false;
		if (entry.over()) return false;

		final long seekTicks = entry.song ? entry.seekTicks() : 0L;
		final SoundInstance instance = entry.emitter != null
			? BoundSoundInstances.entity(entry.sound, entry.emitter, seekTicks)
			: BoundSoundInstances.block(entry.sound, Objects.requireNonNull(entry.pos), seekTicks);
		if (minecraft.getSoundManager().play(instance) == SoundEngine.PlayResult.NOT_STARTED) return false;

		entry.instance = instance;
		if (announce) announce(minecraft, entry);
		return true;
	}

	private static void announce(Minecraft minecraft, Entry entry) {
		final Optional<Component> text = entry.sound.settings().nowPlayingAnnouncement();
		final Vec3 listener = getListenerPosition(minecraft);
		if (text.isPresent() && listener != null && entry.distanceTo(listener) < NOW_PLAYING_RANGE) minecraft.gui.hud.setNowPlaying(text.get());
	}

	private static @Nullable Entry nearestWaiting(SoundManager sounds, @Nullable Vec3 listener) {
		Entry nearest = null;
		for (Entry entry : ENTRIES) {
			if (!entry.waiting || !entry.audible(sounds, listener)) continue;
			if (nearest == null || entry.distanceTo(listener) < nearest.distanceTo(listener)) nearest = entry;
		}
		return nearest;
	}

	private static @Nullable Entry find(@Nullable Entity emitter, @Nullable BlockPos pos, Identifier key) {
		for (Entry entry : ENTRIES) {
			if (entry.emitter == emitter && Objects.equals(entry.pos, pos) && entry.sound.key().equals(key)) return entry;
		}
		return null;
	}

	private static void remove(Minecraft minecraft, @Nullable Entry entry) {
		if (entry == null) return;
		forget(minecraft.getSoundManager(), entry);
		ENTRIES.remove(entry);
	}

	private static void forget(SoundManager sounds, Entry entry) {
		release(sounds, entry);
		if (entry.waiting) waiting--;
	}

	private static void forgetEntity(Entity entity) {
		if (ENTRIES.isEmpty()) return;

		final SoundManager sounds = Minecraft.getInstance().getSoundManager();
		for (Iterator<Entry> iterator = ENTRIES.iterator(); iterator.hasNext();) {
			final Entry entry = iterator.next();
			if (entry.emitter != entity) continue;

			forget(sounds, entry);
			iterator.remove();
		}
	}

	private static void forgetChunk(ChunkPos chunk, boolean keepAudible) {
		if (ENTRIES.isEmpty() || !ClientNetworkingHelper.canSendPlay(SoundBindingPacket.PACKET_TYPE)) return;

		final Minecraft minecraft = Minecraft.getInstance();
		final SoundManager sounds = minecraft.getSoundManager();
		final Vec3 listenerPosition = keepAudible ? getListenerPosition(minecraft) : null;
		final long packed = chunk.pack();
		for (Iterator<Entry> iterator = ENTRIES.iterator(); iterator.hasNext(); ) {
			final Entry entry = iterator.next();
			if (entry.pos == null || ChunkPos.pack(entry.pos) != packed || listenerPosition != null && entry.audible(sounds, listenerPosition)) continue;

			forget(sounds, entry);
			iterator.remove();
		}
	}

	private static @Nullable Vec3 getListenerPosition(Minecraft minecraft) {
		final Camera camera = minecraft.gameRenderer == null ? null : minecraft.gameRenderer.mainCamera();
		if (camera != null && camera.isInitialized()) return camera.position();
		return minecraft.player == null ? null : minecraft.player.position();
	}

	private static final class Entry {
		private final BoundSoundPacket sound;
		@Nullable private final Entity emitter;
		@Nullable private final BlockPos pos;
		private final boolean song;
		private final long zero;
		@Nullable private SoundInstance instance;
		private boolean waiting;
		private boolean restart;
		private boolean announce;
		private double range = -1D;

		private Entry(BoundSoundPacket sound, @Nullable Entity emitter, @Nullable BlockPos pos) {
			this.sound = sound;
			this.emitter = emitter;
			this.pos = pos;
			this.song = sound.settings().lateJoin() == BoundSoundSettings.LateJoin.SEEK;
			this.zero = ticks - Math.max(sound.elapsedTicks(), 0L);
		}

		private boolean over() {
			final int length = this.sound.settings().lengthTicks();
			return length > 0 && ticks - this.zero >= length;
		}

		private long seekTicks() {
			return Math.round(Math.max(ticks - this.zero, 0L) * (double) Math.clamp(this.sound.pitch(), 0.5F, 2F));
		}

		private boolean audible(SoundManager sounds, @Nullable Vec3 listenerPosition) {
			return listenerPosition == null || this.distanceTo(listenerPosition) <= this.range(sounds);
		}

		private double range(SoundManager sounds) {
			if (this.range < 0D) {
				final WeighedSoundEvents events = sounds.getSoundEvent(this.sound.sound().value().location());
				final float attenuation = events == null ? ATTENUATION_DISTANCE : events.getSound(RandomSource.create(this.sound.seed())).getAttenuationDistance();
				this.range = Math.max(this.sound.volume(), 1F) * attenuation;
			}
			return this.range;
		}

		private double distanceTo(@Nullable Vec3 pos) {
			if (pos == null) return 0D;
			if (this.emitter != null) return this.emitter.position().distanceTo(pos);

			final BlockPos block = Objects.requireNonNull(this.pos);
			return Math.sqrt(pos.distanceToSqr(block.getX() + 0.5D, block.getY() + 0.5D, block.getZ() + 0.5D));
		}
	}
}
