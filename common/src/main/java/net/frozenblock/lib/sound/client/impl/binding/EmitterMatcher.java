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

import com.google.common.collect.Sets;
import java.util.Set;
import lombok.experimental.UtilityClass;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class EmitterMatcher {
	private static final Set<SoundSource> SOURCES = Sets.immutableEnumSet(SoundSource.HOSTILE, SoundSource.NEUTRAL, SoundSource.PLAYERS);
	private static final double STEP = 1D / ClientboundSoundPacket.LOCATION_ACCURACY;
	private static final double EXACT_DECODE_LIMIT = (1 << 24) / ClientboundSoundPacket.LOCATION_ACCURACY;
	private static final double SEARCH = 8D;
	private static final double STILL = 1.0E-8D;
	private static final double EXACT = 0.02D;
	private static final double CAPSULE = 0.12D;
	private static final double NEAR = 0.6D;
	private static final double TRAIL_MATCH = 0.05D;
	private static final int MAX_UPDATE_INTERVAL = 20;
	private static final int TRAIL_LENGTH = 40;
	private static final int TRAIL_MARGIN = 3;
	private static final int EXACT_TIER = 0;
	private static final int TRAIL_TIER = 1;
	private static final int CAPSULE_TIER = 2;
	private static final int OLD_TRAIL_TIER = 3;
	private static final int NEAR_TIER = 4;
	private static final double[] TRAIL = new double[TRAIL_LENGTH * 3];
	@Nullable
	private static Entity trailOwner;
	private static int trailSize;
	private static int trailNext;
	private static int trailWindow;

	public static void tick(Minecraft minecraft) {
		final LocalPlayer player = minecraft.player;
		final Entity root = player == null ? null : player.getRootVehicle();
		if (root == null || !root.isLocalInstanceAuthoritative() || !SoundBindingLoader.rules().binds() || ClientSoundBinding.serverBindsSounds()) {
			reset();
		} else {
			final PlayerInfo info = player.connection.getPlayerInfo(player.getUUID());
			record(root, info == null ? 0 : info.getLatency());
		}
	}

	public static void reset() {
		trailOwner = null;
		trailSize = 0;
		trailNext = 0;
	}

	static void record(Entity root, int latency) {
		if (root != trailOwner) {
			reset();
			trailOwner = root;
		}
		trailWindow = Math.ceilDiv(Math.max(latency, 0), SharedConstants.MILLIS_PER_TICK) + TRAIL_MARGIN;
		final int index = trailNext * 3;
		TRAIL[index] = root.getX();
		TRAIL[index + 1] = root.getY();
		TRAIL[index + 2] = root.getZ();
		trailNext = (trailNext + 1) % TRAIL_LENGTH;
		trailSize = Math.min(trailSize + 1, TRAIL_LENGTH);
	}

	static SoundInstance bind(@Nullable ClientLevel level, SoundInstance instance, SoundEvent sound, float volume, float pitch, long seed, int tickingSounds) {
		final SoundBindingLoader.Rules rules = SoundBindingLoader.rules();
		if (level == null || !matches(instance, sound, rules, tickingSounds) || ClientSoundBinding.serverBindsSounds()) return instance;
		final SoundSource source = instance.getSource();
		final AABB area = AABB.ofSize(new Vec3(instance.getX(), instance.getY(), instance.getZ()), SEARCH, SEARCH, SEARCH);
		return bind(instance, sound, volume, pitch, seed, rules, level.getEntities((Entity) null, area, entity -> entity.getSoundSource() == source));
	}

	static boolean matches(SoundInstance instance, SoundEvent sound, SoundBindingLoader.Rules rules, int tickingSounds) {
		return rules.binds() && SOURCES.contains(instance.getSource()) && tickingSounds < ClientSoundBinding.TICKING_SOUND_CAP && !rules.unbound(sound);
	}

	static SoundInstance bind(
		SoundInstance instance,
		SoundEvent sound,
		float volume,
		float pitch,
		long seed,
		BindingRules rules,
		Iterable<? extends Entity> candidates
	) {
		final Entity emitter = match(candidates, instance.getX(), instance.getY(), instance.getZ());
		if (emitter == null || !ClientSoundBinding.emits(emitter, rules)) return instance;
		return new EmitterSoundInstance(sound, instance.getSource(), volume, pitch, emitter, seed, emitter.getX(), emitter.getY(), emitter.getZ());
	}

	@Nullable
	static Entity match(Iterable<? extends Entity> candidates, double x, double y, double z) {
		final Cell cell = Cell.of(x, y, z);
		Entity best = null;
		int bestTier = Integer.MAX_VALUE;
		double bestRank = Double.POSITIVE_INFINITY;
		for (Entity entity : candidates) {
			final Entity root = entity.getRootVehicle();
			final double offsetX = entity.getX() - root.getX();
			final double offsetY = entity.getY() - root.getY();
			final double offsetZ = entity.getZ() - root.getZ();
			final int tier;
			final double rank;
			if (root.isLocalInstanceAuthoritative()) {
				if (root != trailOwner) continue;
				final double recent = trailRank(cell, offsetX, offsetY, offsetZ, 0, trailWindow);
				if (recent < Double.POSITIVE_INFINITY) {
					tier = TRAIL_TIER;
					rank = recent;
				} else {
					final double older = trailRank(cell, offsetX, offsetY, offsetZ, trailWindow + 1, TRAIL_LENGTH);
					if (older == Double.POSITIVE_INFINITY) continue;
					tier = OLD_TRAIL_TIER;
					rank = older;
				}
			} else {
				final Vec3 base = root.getPositionCodec().getBase();
				final double baseX = base.x + offsetX;
				final double baseY = base.y + offsetY;
				final double baseZ = base.z + offsetZ;
				final double near = cell.distance(baseX, baseY, baseZ);
				final double motionX = root.getX() - root.xo;
				final double motionY = root.getY() - root.yo;
				final double motionZ = root.getZ() - root.zo;
				final double path;
				if (motionX * motionX + motionY * motionY + motionZ * motionZ < STILL) {
					path = Double.POSITIVE_INFINITY;
				} else {
					final int ticks = Math.min(root.getType().updateInterval(), MAX_UPDATE_INTERVAL) + 1;
					path = cell.segmentDistance(baseX, baseY, baseZ, motionX * ticks, motionY * ticks, motionZ * ticks);
				}
				if (path == Double.POSITIVE_INFINITY && near <= EXACT) {
					tier = EXACT_TIER;
					rank = cell.centerDistance(baseX, baseY, baseZ);
				} else if (path - cell.halfDiagonal() <= CAPSULE) {
					tier = CAPSULE_TIER;
					rank = path;
				} else if (near <= NEAR) {
					tier = NEAR_TIER;
					rank = cell.centerDistance(baseX, baseY, baseZ);
				} else {
					continue;
				}
			}
			if (tier < bestTier || tier == bestTier && rank < bestRank) {
				best = entity;
				bestTier = tier;
				bestRank = rank;
			}
		}
		return best;
	}

	private static double trailRank(Cell cell, double offsetX, double offsetY, double offsetZ, int fromAge, int toAge) {
		double rank = Double.POSITIVE_INFINITY;
		for (int age = fromAge; age <= toAge && age < trailSize; age++) {
			final int index = (trailNext - 1 - age + TRAIL_LENGTH) % TRAIL_LENGTH * 3;
			final double x = TRAIL[index] + offsetX;
			final double y = TRAIL[index + 1] + offsetY;
			final double z = TRAIL[index + 2] + offsetZ;
			if (cell.distance(x, y, z) <= TRAIL_MATCH) rank = Math.min(rank, cell.centerDistance(x, y, z));
		}
		return rank;
	}

	private record Cell(double minX, double maxX, double minY, double maxY, double minZ, double maxZ) {
		private static Cell of(double x, double y, double z) {
			return new Cell(low(x), high(x), low(y), high(y), low(z), high(z));
		}

		private static double low(double coordinate) {
			return (coordinate > 0D ? coordinate : coordinate - STEP) - slack(coordinate);
		}

		private static double high(double coordinate) {
			return (coordinate < 0D ? coordinate : coordinate + STEP) + slack(coordinate);
		}

		private static double slack(double coordinate) {
			return Math.abs(coordinate) < EXACT_DECODE_LIMIT ? 0D : Math.ulp((float) coordinate) * 0.5D;
		}

		private double distance(double x, double y, double z) {
			final double dx = Math.max(0D, Math.max(this.minX - x, x - this.maxX));
			final double dy = Math.max(0D, Math.max(this.minY - y, y - this.maxY));
			final double dz = Math.max(0D, Math.max(this.minZ - z, z - this.maxZ));
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}

		private double centerDistance(double x, double y, double z) {
			final double dx = x - (this.minX + this.maxX) * 0.5D;
			final double dy = y - (this.minY + this.maxY) * 0.5D;
			final double dz = z - (this.minZ + this.maxZ) * 0.5D;
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}

		private double segmentDistance(double x, double y, double z, double dx, double dy, double dz) {
			final double centerX = (this.minX + this.maxX) * 0.5D;
			final double centerY = (this.minY + this.maxY) * 0.5D;
			final double centerZ = (this.minZ + this.maxZ) * 0.5D;
			final double along = Math.clamp(((centerX - x) * dx + (centerY - y) * dy + (centerZ - z) * dz) / (dx * dx + dy * dy + dz * dz), 0D, 1D);
			return this.centerDistance(x + dx * along, y + dy * along, z + dz * along);
		}

		private double halfDiagonal() {
			final double halfX = (this.maxX - this.minX) * 0.5D;
			final double halfY = (this.maxY - this.minY) * 0.5D;
			final double halfZ = (this.maxZ - this.minZ) * 0.5D;
			return Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ);
		}
	}
}
