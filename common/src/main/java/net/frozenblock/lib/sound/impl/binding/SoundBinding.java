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

package net.frozenblock.lib.sound.impl.binding;

import java.util.Arrays;
import java.util.Set;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.networking.mixin.ChunkMapAccessor;
import net.frozenblock.lib.networking.mixin.EntityTrackerAccessor;
import net.frozenblock.lib.sound.impl.networking.SoundBindingPacket;
import net.frozenblock.lib.tag.api.FrozenLibEntityTypeTags;
import net.frozenblock.lib.tag.api.FrozenLibSoundEventTags;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class SoundBinding {
	private static Entity[] emitters = new Entity[8];
	private static Entity[] targets = new Entity[8];
	private static int depth;
	@Nullable
	private static Broadcast broadcast;

	public static boolean enter(Level level, Entity emitter, @Nullable Entity target) {
		if (!(level instanceof ServerLevel serverLevel) || !serverLevel.getServer().isSameThread()) return false;
		if (depth == emitters.length) {
			emitters = Arrays.copyOf(emitters, depth * 2);
			targets = Arrays.copyOf(targets, depth * 2);
		}
		emitters[depth] = emitter;
		targets[depth] = target;
		depth++;
		return true;
	}

	public static void exit() {
		depth--;
		emitters[depth] = null;
		targets[depth] = null;
	}

	public static boolean bindPositional(ServerLevel level, double x, double y, double z, Packet<?> packet) {
		if (depth == 0 || !(packet instanceof ClientboundSoundPacket sound) || !level.getServer().isSameThread()) return false;
		final Entity emitter = emitterAt(level, x, y, z);
		if (emitter == null || sound.getSound().is(FrozenLibSoundEventTags.UNBOUND_SOUNDS)) return false;
		broadcast = new Broadcast(broadcast, packet, emitter, seenBy(level, emitter), false);
		return true;
	}

	public static boolean fallBackToPosition(ServerLevel level, Entity emitter, Packet<?> packet) {
		if (emitter.level() != level || !level.getServer().isSameThread()) return false;
		broadcast = new Broadcast(broadcast, packet, emitter, seenBy(level, emitter), true);
		return true;
	}

	public static void endBroadcast() {
		final Broadcast current = broadcast;
		if (current != null) broadcast = current.outer;
	}

	public static Packet<?> packetFor(ServerGamePacketListenerImpl connection, Packet<?> packet) {
		final Broadcast current = broadcast;
		return current == null || current.original != packet ? packet : current.packetFor(connection);
	}

	@Nullable
	private static Entity emitterAt(ServerLevel level, double x, double y, double z) {
		final Entity emitter = emitters[depth - 1];
		if (emits(level, emitter, x, y, z)) return emitter;
		final Entity target = targets[depth - 1];
		return target != null && emits(level, target, x, y, z) ? target : null;
	}

	private static boolean emits(ServerLevel level, Entity entity, double x, double y, double z) {
		return entity.getX() == x && entity.getY() == y && entity.getZ() == z
			&& entity.level() == level
			&& !entity.isRemoved()
			&& !entity.isSilent()
			&& entity.is(FrozenLibEntityTypeTags.EMITS_BOUND_SOUNDS);
	}

	@Nullable
	private static Set<ServerPlayerConnection> seenBy(ServerLevel level, Entity emitter) {
		final EntityTrackerAccessor tracker = ((ChunkMapAccessor) level.getChunkSource().chunkMap).getEntityMap().get(emitter.getId());
		return tracker == null ? null : tracker.getSeenBy();
	}

	private static final class Broadcast {
		@Nullable
		private final Broadcast outer;
		private final Packet<?> original;
		private final Entity emitter;
		@Nullable
		private final Set<ServerPlayerConnection> seenBy;
		private final boolean entityBound;
		@Nullable
		private Packet<?> replacement;

		private Broadcast(@Nullable Broadcast outer, Packet<?> original, Entity emitter, @Nullable Set<ServerPlayerConnection> seenBy, boolean entityBound) {
			this.outer = outer;
			this.original = original;
			this.emitter = emitter;
			this.seenBy = seenBy;
			this.entityBound = entityBound;
		}

		private Packet<?> packetFor(ServerGamePacketListenerImpl connection) {
			final boolean known = connection.player == this.emitter || this.seenBy != null && this.seenBy.contains(connection);
			if (this.entityBound) return known ? this.original : this.replacement();
			return known && NetworkingHelper.canSendPlay(connection.player, SoundBindingPacket.PACKET_TYPE) ? this.replacement() : this.original;
		}

		private Packet<?> replacement() {
			if (this.replacement == null) {
				if (this.original instanceof ClientboundSoundPacket sound) {
					this.replacement = new ClientboundSoundEntityPacket(
						sound.getSound(),
						sound.getSource(),
						this.emitter,
						sound.getVolume(),
						sound.getPitch(),
						sound.getSeed()
					);
				} else if (this.original instanceof ClientboundSoundEntityPacket sound) {
					this.replacement = new ClientboundSoundPacket(
						sound.getSound(),
						sound.getSource(),
						this.emitter.getX(),
						this.emitter.getY(),
						this.emitter.getZ(),
						sound.getVolume(),
						sound.getPitch(),
						sound.getSeed()
					);
				} else {
					this.replacement = this.original;
				}
			}
			return this.replacement;
		}
	}
}
