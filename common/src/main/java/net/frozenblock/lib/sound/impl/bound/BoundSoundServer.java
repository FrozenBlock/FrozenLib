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

package net.frozenblock.lib.sound.impl.bound;

import it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.event.api.events.EntityTrackingEvents;
import net.frozenblock.lib.event.api.events.ServerEntityLevelChangeEvents;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.networking.mixin.ChunkMapAccessor;
import net.frozenblock.lib.networking.mixin.EntityTrackerAccessor;
import net.frozenblock.lib.sound.api.bound.BoundSoundSettings;
import net.frozenblock.lib.sound.impl.networking.BoundSoundPacket;
import net.frozenblock.lib.sound.impl.networking.BoundSoundStopPacket;
import net.frozenblock.lib.sound.impl.networking.BoundSoundTarget;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class BoundSoundServer {
	public static final float SONG_VOLUME = 4F;

	public static void init() {
		EntityTrackingEvents.START_TRACKING.register(BoundSoundServer::startTracking);
		ServerEntityLevelChangeEvents.AFTER_ENTITY_CHANGE_LEVEL.register((original, entity, origin, destination) -> moveSounds(original, entity));
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) -> startTracking(player, player));
	}

	public static void play(
		Entity emitter,
		Identifier key,
		Holder<SoundEvent> sound,
		SoundSource source,
		float volume,
		float pitch,
		BoundSoundSettings settings,
		long elapsedTicks
	) {
		if (!(emitter.level() instanceof ServerLevel level) || emitter.isRemoved()) return;

		final long elapsed = Math.max(elapsedTicks, 0L);
		if (settings.lengthTicks() > 0 && elapsed >= settings.lengthTicks()) {
			stop(emitter, key);
			return;
		}

		final Entry entry = new Entry(sound, source, volume, pitch, ThreadLocalRandom.current().nextLong(), settings, clock(level, emitter, settings) - elapsed);
		final BoundSoundHolder holder = (BoundSoundHolder) emitter;
		Map<Identifier, Entry> sounds = holder.frozenLib$boundSounds();
		if (sounds == null) {
			sounds = new Object2ObjectArrayMap<>();
			holder.frozenLib$setBoundSounds(sounds);
		}
		sounds.put(key, entry);
		sendToWatchers(level, emitter, entry.packet(BoundSoundTarget.of(emitter), key, elapsed));
	}

	public static void stop(Entity emitter, Identifier key) {
		if (!(emitter.level() instanceof ServerLevel level)) return;

		final BoundSoundHolder holder = (BoundSoundHolder) emitter;
		final Map<Identifier, Entry> sounds = holder.frozenLib$boundSounds();
		if (sounds == null || sounds.remove(key) == null) return;

		if (sounds.isEmpty()) holder.frozenLib$setBoundSounds(null);
		sendToWatchers(level, emitter, new BoundSoundStopPacket(BoundSoundTarget.of(emitter), key));
	}

	public static boolean isPlaying(Entity emitter, Identifier key) {
		if (!(emitter.level() instanceof ServerLevel level)) return false;

		final Map<Identifier, Entry> sounds = ((BoundSoundHolder) emitter).frozenLib$boundSounds();
		final Entry entry = sounds == null ? null : sounds.get(key);
		return entry != null && !entry.over(entry.elapsed(level, emitter));
	}

	public static boolean canReceive(ServerPlayer player) {
		return NetworkingHelper.canSendPlay(player, BoundSoundPacket.PACKET_TYPE);
	}

	private static void startTracking(Entity entity, ServerPlayer player) {
		final BoundSoundHolder holder = (BoundSoundHolder) entity;
		final Map<Identifier, Entry> sounds = holder.frozenLib$boundSounds();
		if (sounds == null || !(entity.level() instanceof ServerLevel level)) return;

		final boolean receives = canReceive(player);
		BoundSoundTarget target = null;
		for (Iterator<Map.Entry<Identifier, Entry>> iterator = sounds.entrySet().iterator(); iterator.hasNext(); ) {
			final Map.Entry<Identifier, Entry> sound = iterator.next();
			final Entry entry = sound.getValue();
			final long elapsed = entry.elapsed(level, entity);
			if (entry.over(elapsed)) {
				iterator.remove();
			} else if (receives && (elapsed <= 0L || entry.settings().lateJoin() != BoundSoundSettings.LateJoin.SKIP)) {
				if (target == null) target = BoundSoundTarget.of(entity);
				NetworkingHelper.sendToPlayer(player, entry.packet(target, sound.getKey(), elapsed));
			}
		}

		if (sounds.isEmpty()) holder.frozenLib$setBoundSounds(null);
	}

	private static void moveSounds(Entity original, Entity entity) {
		final BoundSoundHolder from = (BoundSoundHolder) original;
		final Map<Identifier, Entry> sounds = from.frozenLib$boundSounds();
		if (sounds == null) return;
		from.frozenLib$setBoundSounds(null);

		final BoundSoundHolder to = (BoundSoundHolder) entity;
		if (to.frozenLib$boundSounds() != null || !(entity.level() instanceof ServerLevel level)) return;

		final Map<Identifier, Entry> moved = new Object2ObjectArrayMap<>(sounds.size());
		final int shift = entity.tickCount - original.tickCount;
		sounds.forEach((key, entry) -> moved.put(key, ownClock(entry.settings()) ? entry.shifted(shift) : entry));
		to.frozenLib$setBoundSounds(moved);
		final Set<ServerPlayerConnection> seenBy = seenBy(level, entity);
		if (seenBy != null) {
			for (ServerPlayerConnection connection : seenBy) startTracking(entity, connection.getPlayer());
		}
	}

	private static void sendToWatchers(ServerLevel level, Entity emitter, CustomPacketPayload packet) {
		final Set<ServerPlayerConnection> seenBy = seenBy(level, emitter);
		if (seenBy != null) {
			for (ServerPlayerConnection connection : seenBy) send(connection.getPlayer(), packet);
		}
		if (emitter instanceof ServerPlayer player) send(player, packet);
	}

	private static void send(ServerPlayer player, CustomPacketPayload packet) {
		if (canReceive(player)) NetworkingHelper.sendToPlayer(player, packet);
	}

	private static @Nullable Set<ServerPlayerConnection> seenBy(ServerLevel level, Entity entity) {
		final EntityTrackerAccessor tracker = ((ChunkMapAccessor) level.getChunkSource().chunkMap).getEntityMap().get(entity.getId());
		return tracker == null ? null : tracker.getSeenBy();
	}

	private static long clock(ServerLevel level, Entity emitter, BoundSoundSettings settings) {
		return ownClock(settings) ? emitter.tickCount : level.getServer().getTickCount();
	}

	private static boolean ownClock(BoundSoundSettings settings) {
		return settings.lateJoin() == BoundSoundSettings.LateJoin.SEEK;
	}

	public record Entry(
		Holder<SoundEvent> sound,
		SoundSource source,
		float volume,
		float pitch,
		long seed,
		BoundSoundSettings settings,
		long start
	) {
		long elapsed(ServerLevel level, Entity emitter) {
			return clock(level, emitter, this.settings) - this.start;
		}

		Entry shifted(long ticks) {
			return new Entry(this.sound, this.source, this.volume, this.pitch, this.seed, this.settings, this.start + ticks);
		}

		boolean over(long elapsed) {
			return this.settings.lengthTicks() > 0 && elapsed >= this.settings.lengthTicks();
		}

		BoundSoundPacket packet(BoundSoundTarget target, Identifier key, long elapsed) {
			return new BoundSoundPacket(target, key, this.sound, this.source, this.volume, this.pitch, this.seed, this.settings, elapsed);
		}
	}
}
