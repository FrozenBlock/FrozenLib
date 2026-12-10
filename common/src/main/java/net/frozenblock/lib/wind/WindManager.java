/*
 * Copyright (C) 2024-2026 FrozenBlock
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

package net.frozenblock.lib.wind;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.event.api.events.TickEvents;
import net.frozenblock.lib.math.api.EasyNoiseSampler;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.networking.api.PlayerLookup;
import net.frozenblock.lib.platform.ModLoader;
import net.frozenblock.lib.platform.api.attachment.DataAttachmentTarget;
import net.frozenblock.lib.platform.api.attachment.DataAttachmentType;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.frozenblock.lib.wind.client.ClientWindUtil;
import net.frozenblock.lib.wind.disturbance.WindDisturbance;
import net.frozenblock.lib.wind.disturbance.WindDisturbanceResult;
import net.frozenblock.lib.wind.disturbance.WindDisturbanceType;
import net.frozenblock.lib.wind.disturbance.holder.WindDisturbanceHolder;
import net.frozenblock.lib.wind.extension.WindManagerExtension;
import net.frozenblock.lib.wind.extension.WindManagerExtensionType;
import net.frozenblock.lib.wind.impl.networking.WindAccessPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Handles wind.
 *
 * <p> One instance is created per {@link Level}.
 */
public class WindManager {
	@ApiStatus.Internal
	public static final WindManager INSTANCE = new WindManager();
	public static final Codec<WindManager> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Vec3.CODEC.optionalFieldOf("wind_override").forGetter(windManager -> windManager.windOverride),
		Codec.DOUBLE.fieldOf("x").forGetter(windManager -> windManager.windX),
		Codec.DOUBLE.fieldOf("y").forGetter(windManager -> windManager.windY),
		Codec.DOUBLE.fieldOf("z").forGetter(windManager -> windManager.windZ),
		Codec.DOUBLE.fieldOf("lagged_x").forGetter(windManager -> windManager.laggedWindX),
		Codec.DOUBLE.fieldOf("lagged_y").forGetter(windManager -> windManager.laggedWindY),
		Codec.DOUBLE.fieldOf("lagged_z").forGetter(windManager -> windManager.laggedWindZ),
		WindManagerExtension.LIST_CODEC.fieldOf("extensions").forGetter(windManager -> windManager.extensions)
	).apply(instance, WindManager::createFromCodec));
	public static final StreamCodec<RegistryFriendlyByteBuf, WindManager> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.optional(Vec3.STREAM_CODEC), windManager -> windManager.windOverride,
		ByteBufCodecs.DOUBLE, windManager -> windManager.windX,
		ByteBufCodecs.DOUBLE, windManager -> windManager.windY,
		ByteBufCodecs.DOUBLE, windManager -> windManager.windZ,
		ByteBufCodecs.DOUBLE, windManager -> windManager.laggedWindX,
		ByteBufCodecs.DOUBLE, windManager -> windManager.laggedWindY,
		ByteBufCodecs.DOUBLE, windManager -> windManager.laggedWindZ,
		WindManagerExtension.LIST_STREAM_CODEC, windManager -> windManager.extensions,
		ByteBufCodecs.optional(ByteBufCodecs.LONG), windManager -> windManager.seed,
		WindManager::applyFromStreamCodec
	);
	public static final DataAttachmentType<WindManager> ATTACHMENT_TYPE = DataAttachmentType.create(
		FrozenLibConstants.id("wind"),
		builder -> builder.persistent(CODEC).syncWith(STREAM_CODEC)
	);
	private static final Pair<Double, Vec3> NO_DISTURBANCE = Pair.of(0D, Vec3.ZERO);

	private Level level;
	public final List<WindManagerExtension> extensions = new CopyOnWriteArrayList<>();
	private final Map<DataAttachmentTarget, WindDisturbanceHolder<?>> windDisturbanceSourcesAndHolders = new Reference2ReferenceOpenHashMap<>();
	private boolean loadedExtensions;
	public Optional<Vec3> windOverride = Optional.empty();
	public double windX;
	public double windY;
	public double windZ;
	public double laggedWindX;
	public double laggedWindY;
	public double laggedWindZ;
	private Optional<Long> seed = Optional.empty();
	public PerlinNoise noise;

	private WindManager() {
		this.level = null;
	}

	private WindManager(ServerLevel level) {
		this.level = level;
		this.seed = Optional.of(RandomSource.create(level.getSeed()).nextLong());
	}

	private WindManager(Level level) {
		this.level = level;
	}

	public void setLevel(Level level) {
		this.level = level;
		if (level instanceof ServerLevel serverLevel && (this.seed.isEmpty() || this.noise == null)) {
			this.seed = Optional.of(RandomSource.create(serverLevel.getSeed()).nextLong());
			this.trySync(serverLevel);
		}
	}

	@ApiStatus.Internal
	public static void init() {
		TickEvents.START_LEVEL_TICK.register(serverLevel -> getOrCreate(serverLevel).tick(serverLevel));
	}

	/**
	 * Returns the {@link WindManager} used for a given {@link Level}.
	 *
	 * @param level The {@link Level} to obtain the {@link WindManager} for.
	 * @return the {@link WindManager} used for the given {@link Level}.
	 */
	public static WindManager getOrCreate(Level level) {
		WindManager windManager = level instanceof ServerLevel
			? ATTACHMENT_TYPE.get(level)
			: INSTANCE;

		if (windManager == null) {
			assert level instanceof ServerLevel;
			windManager = new WindManager((ServerLevel) level);
			ATTACHMENT_TYPE.set(level, windManager);
		} else {
			windManager.setLevel(level);
		}

		windManager.tryCreateAndSortExtensions(level);
		return windManager;
	}

	@ApiStatus.Internal
	private static WindManager createFromCodec(
		Optional<Vec3> windOverride,
		double windX, double windY, double windZ,
		double laggedWindX, double laggedWindY, double laggedWindZ,
		List<WindManagerExtension> extensions
	) {
		final WindManager windManager = new WindManager();
		windManager.windOverride = windOverride;
		windManager.windX = windX;
		windManager.windY = windY;
		windManager.windZ = windZ;
		windManager.laggedWindX = laggedWindX;
		windManager.laggedWindY = laggedWindY;
		windManager.laggedWindZ = laggedWindZ;
		windManager.extensions.addAll(extensions);
		return windManager;
	}

	@ApiStatus.Internal
	private static WindManager applyFromStreamCodec(
		Optional<Vec3> windOverride,
		double windX, double windY, double windZ,
		double laggedWindX, double laggedWindY, double laggedWindZ,
		List<WindManagerExtension> extensions,
		Optional<Long> seed
	) {
		INSTANCE.windOverride = windOverride;
		INSTANCE.windX = windX;
		INSTANCE.windY = windY;
		INSTANCE.windZ = windZ;
		INSTANCE.laggedWindX = laggedWindX;
		INSTANCE.laggedWindY = laggedWindY;
		INSTANCE.laggedWindZ = laggedWindZ;
		for (WindManagerExtension syncedExtension : extensions) {
			final WindManagerExtension existingExtension = INSTANCE.extensions.stream()
				.filter(existing -> existing.type() == syncedExtension.type())
				.findFirst()
				.orElse(null);

			if (existingExtension == null) {
				INSTANCE.extensions.add(syncedExtension);
			} else {
				existingExtension.applyFromSyncedInstance(syncedExtension);
			}
		}
		INSTANCE.seed = seed;
		return INSTANCE;
	}

	@ApiStatus.Internal
	private void tryCreateAndSortExtensions(Level level) {
		if (this.loadedExtensions) return;

		final List<WindManagerExtension> extensions = new ArrayList<>(this.extensions);
		level.registryAccess().lookupOrThrow(FrozenLibRegistries.WIND_MANAGER_EXTENSION_TYPE).stream()
			.filter(type -> extensions.stream().noneMatch(extension -> extension.type() == type))
			.forEach(type -> extensions.add(type.supplier().get()));

		this.extensions.clear();
		extensions.stream()
			.sorted(Comparator.comparingInt(e -> e.type().priority()))
			.forEach(this.extensions::add);

		this.loadedExtensions = true;
	}

	/**
	 * @return if this has a seed present. If empty, this is expected to be on a client connected to a server without FrozenLib.
	 */
	public boolean usable() {
		return this.seed.isPresent();
	}

	/**
	 * Returns the {@link WindManagerExtension} of the given {@link WindManagerExtensionType}, if available.
	 * @param type The {@link WindManagerExtensionType} to get.
	 * @return the extension of the given type, if available.
	 */
	@SuppressWarnings("unchecked")
	public <T extends WindManagerExtension> Optional<T> getExtension(WindManagerExtensionType<T> type) {
		for (WindManagerExtension extension : this.extensions) {
			if (extension.type() == type) return Optional.of((T) extension);
		}
		return Optional.empty();
	}

	/**
	 * Returns the {@link WindManagerExtension} of the given {@link WindManagerExtensionType} used for a given {@link Level}, if available.
	 * @param level The {@link Level} to obtain the {@link WindManagerExtension} for.
	 * @param type The {@link WindManagerExtensionType} to get.
	 * @return the extension of the given type, if available.
	 */
	public static <T extends WindManagerExtension> Optional<T> getExtension(Level level, WindManagerExtensionType<T> type) {
		return WindManager.getOrCreate(level).getExtension(type);
	}

	/**
	 * @return the currently tracked {@link WindDisturbanceHolder}s, mapped to their respective sources.
	 */
	@SuppressWarnings("lombok")
	public Map<DataAttachmentTarget, WindDisturbanceHolder<?>> getWindDisturbanceSourcesAndHolders() {
		return this.windDisturbanceSourcesAndHolders;
	}

	/**
	 * Tracks a {@link WindDisturbanceHolder}'s source.
	 *
	 * @param target The {@link WindDisturbanceHolder}'s source to be tracked.
	 */
	@SuppressWarnings({"rawtypes", "unchecked"})
	public void trackDisturbanceSource(DataAttachmentTarget target, WindDisturbanceHolder disturbanceHolder) {
		disturbanceHolder.initializeIfNot(target, this.level, true);
		this.windDisturbanceSourcesAndHolders.put(target, disturbanceHolder);
	}

	/**
	 * Untracks a {@link WindDisturbanceHolder}'s source.
	 *
	 * @param target The {@link WindDisturbanceHolder}'s source to be untracked.
	 */
	public void untrackDisturbanceSource(DataAttachmentTarget target) {
		this.windDisturbanceSourcesAndHolders.remove(target);
	}

	/**
	 * Tracks a {@link WindDisturbanceHolder}'s source if present with an attached {@link WindDisturbanceHolder}, otherwise untracks it.
	 *
	 * @param target The {@link WindDisturbanceHolder}'s source to be tracked or untracked.
	 */
	public void trackOrUntrackDisturbanceSource(@Nullable DataAttachmentTarget target) {
		if (target == null) return;

		WindDisturbanceHolder.getOptional(target).ifPresentOrElse(
			holder -> this.trackDisturbanceSource(target, holder),
			() -> this.untrackDisturbanceSource(target)
		);
	}

	/**
	 * Resets all values to their default state.
	 * <p>
	 * Should only be used for {@link WindManager#INSTANCE} upon exiting a {@link Level}.
	 */
	public void reset() {
		this.level = null;
		this.extensions.clear();
		this.loadedExtensions = false;
		this.windDisturbanceSourcesAndHolders.clear();
		this.windOverride = Optional.empty();
		this.windX = 0D;
		this.windY = 0D;
		this.windZ = 0D;
		this.laggedWindX = 0D;
		this.laggedWindY = 0D;
		this.laggedWindZ = 0D;
		this.seed = Optional.empty();
		this.noise = null;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public void tick(Level level) {
		this.windDisturbanceSourcesAndHolders.keySet().removeIf(target -> {
			if (target == null) return true;

			final Optional<WindDisturbanceHolder> optionalHolder = WindDisturbanceHolder.getOptional(target);
			if (optionalHolder.isEmpty()) return true;

			final WindDisturbanceHolder holder = optionalHolder.get();
			if (!holder.isValidSource(target)) return true;

			holder.tick(target, level);
			return false;
		});

		if (!level.tickRateManager().runsNormally()) return;

		if (this.seed.isEmpty()) return;
		if (this.noise == null) this.noise = EasyNoiseSampler.createXoroNoise(this.seed.get());

		final long time = level.getGameTime();
		this.runResetsIfNeeded(level);

		// Tick wind
		final float thunderLevel = level.getThunderLevel(1F) * 0.03F;
		final double calcTime = time * 0.0005;
		final double calcTimeY = time * 0.00035;
		final Vec3 vec3 = sampleAt(calcTime, calcTimeY, calcTime);
		this.windX = vec3.x + (vec3.x * thunderLevel);
		this.windY = vec3.y + (vec3.y * thunderLevel);
		this.windZ = vec3.z + (vec3.z * thunderLevel);

		// Tick lagged wind
		final double calcLaggedTime = (time - 40) * 0.0005;
		final double calcLaggedTimeY = (time - 60) * 0.00035;
		final Vec3 laggedVec = sampleAt(calcLaggedTime, calcLaggedTimeY, calcLaggedTime);
		this.laggedWindX = laggedVec.x + (laggedVec.x * thunderLevel);
		this.laggedWindY = laggedVec.y + (laggedVec.y * thunderLevel);
		this.laggedWindZ = laggedVec.z + (laggedVec.z * thunderLevel);

		// Tick extensions
		for (WindManagerExtension extension : List.copyOf(this.extensions)) {
			extension.baseTick(this, level);
			extension.tick(this, level);
		}

		// Sync with clients every 40 ticks
		if (time % 40 == 0) this.trySync(level);
	}

	/**
	 * Resets values in the rare case of an overflow.
	 *
	 * @return whether any values were reset.
	 */
	@CanIgnoreReturnValue
	private boolean runResetsIfNeeded(Level level) {
		boolean needsReset = false;
		if (Math.abs(this.windX) == Double.MAX_VALUE) {
			needsReset = true;
			this.windX = 0D;
		}
		if (Math.abs(this.windY) == Double.MAX_VALUE) {
			needsReset = true;
			this.windY = 0D;
		}
		if (Math.abs(this.windZ) == Double.MAX_VALUE) {
			needsReset = true;
			this.windZ = 0D;
		}
		if (Math.abs(this.laggedWindX) == Double.MAX_VALUE) {
			needsReset = true;
			this.laggedWindX = 0D;
		}
		if (Math.abs(this.laggedWindY) == Double.MAX_VALUE) {
			needsReset = true;
			this.laggedWindY = 0D;
		}
		if (Math.abs(this.laggedWindZ) == Double.MAX_VALUE) {
			needsReset = true;
			this.laggedWindZ = 0D;
		}

		//EXTENSIONS
		for (WindManagerExtension extension : this.extensions) {
			if (extension.runResetsIfNeeded()) needsReset = true;
		}

		if (needsReset) this.trySync(level);
		return needsReset;
	}

	public void trySync(Level level) {
		if (!(level instanceof ServerLevel serverLevel)) return;
		ATTACHMENT_TYPE.sync(serverLevel);
	}

	/**
	 * Returns the wind movement at the bottom center of a given position.
	 *
	 * @param target The {@link BlockPos} to check.
	 * @return the wind movement at the center of a given position.
	 */
	public Vec3 getWindMovement(BlockPos target) {
		return this.getWindMovement(Vec3.atBottomCenterOf(target));
	}

	/**
	 * Returns the wind movement at the bottom center of a given position, multiplied.
	 *
	 * @param target The {@link BlockPos} to check.
	 * @param scale Multiplies the returned value.
	 * @return the wind movement at the bottom center of a given position, multiplied.
	 */
	public Vec3 getWindMovement(BlockPos target, double scale) {
		return this.getWindMovement(Vec3.atBottomCenterOf(target), scale);
	}

	/**
	 * Returns the wind movement at the bottom center of a given position, multiplied and clamped.
	 *
	 * @param target The {@link BlockPos} to check.
	 * @param scale Multiplies the returned value.
	 * @param clamp Clamps the returned value between the negative and positive versions of this value.
	 * @return the wind movement at the bottom center of a given position, multiplied and clamped.
	 */
	public Vec3 getWindMovement(BlockPos target, double scale, double clamp) {
		return this.getWindMovement(Vec3.atBottomCenterOf(target), scale, clamp);
	}

	/**
	 * Returns the wind movement at the center of a given position.
	 *
	 * @param target The {@link Vec3} to check.
	 * @return the wind movement at a given position.
	 */
	public Vec3 getWindMovement(Vec3 target) {
		return this.getWindMovement(target, 1D);
	}

	/**
	 * Returns the wind movement at a given position, multiplied.
	 *
	 * @param target The {@link Vec3} to check.
	 * @param scale Multiplies the returned value.
	 * @return the wind movement at a given position, multiplied.
	 */
	public Vec3 getWindMovement(Vec3 target, double scale) {
		return this.getWindMovement(target, scale, Double.MAX_VALUE);
	}

	/**
	 * Returns the wind movement at a given position, multiplied and clamped.
	 *
	 * @param target The {@link Vec3} to check.
	 * @param scale Multiplies the returned value.
	 * @param clamp Clamps the returned value between the negative and positive versions of this value.
	 * @return the wind movement at a given position, multiplied and clamped.
	 */
	public Vec3 getWindMovement(Vec3 target, double scale, double clamp) {
		return this.getWindMovement(target, scale, clamp, 1D);
	}

	/**
	 * Returns the wind movement at a given position, multiplied, clamped, and with a separately multiplied wind disturbance value.
	 *
	 * @param target The {@link Vec3} to check.
	 * @param scale Multiplies the returned value.
	 * @param clamp Clamps the returned value between the negative and positive versions of this value.
	 * @param windDisturbanceScale Multiplies the wind disturbance value.
	 * @return the wind movement at a given position, multiplied, clamped, and with a separately multiplied wind disturbance value.
	 */
	// TODO: data-driven "wind queries"
	public Vec3 getWindMovement(Vec3 target, double scale, double clamp, double windDisturbanceScale) {
		if (!this.usable()) return Vec3.ZERO;

		final double brightness = this.level.getBrightness(LightLayer.SKY, BlockPos.containing(target));
		final double windScale = (Math.max((brightness - (Math.max(15 - brightness, 0))), 0) * 0.0667D);

		final double windX;
		final double windY;
		final double windZ;
		if (windDisturbanceScale != 0D) {
			final Pair<Double, Vec3> disturbance = this.calculateWindDisturbance(target);
			final double disturbanceAmount = disturbance.getFirst();
			final Vec3 windDisturbance = disturbance.getSecond();

			windX = Mth.lerp(disturbanceAmount, this.windX * windScale, windDisturbance.x * windDisturbanceScale) * scale;
			windY = Mth.lerp(disturbanceAmount, this.windY * windScale, windDisturbance.y * windDisturbanceScale) * scale;
			windZ = Mth.lerp(disturbanceAmount, this.windZ * windScale, windDisturbance.z * windDisturbanceScale) * scale;
		} else {
			windX = (this.windX * windScale) * scale;
			windY = (this.windY * windScale) * scale;
			windZ = (this.windZ * windScale) * scale;
		}

		if (FrozenLibConstants.DEBUG_WIND) {
			if (this.level instanceof ServerLevel serverLevel) {
				// TODO: merge into single packet sent at end of tick
				final WindAccessPacket packet = new WindAccessPacket(target);
				PlayerLookup.around(serverLevel, target, 32D).forEach(player -> NetworkingHelper.sendToPlayer(player, packet));
			} else if (ModLoader.isClient() && windX != 0D && windY != 0D && windZ != 0D) {
				ClientWindUtil.Debug.addAccessedPosition(target);
			}
		}

		return new Vec3(
			Math.clamp(windX, -clamp, clamp),
			Math.clamp(windY, -clamp, clamp),
			Math.clamp(windZ, -clamp, clamp)
		);
	}

	private Vec3 sampleAt(double x, double y, double z) {
		if (!this.usable()) return Vec3.ZERO;
		if (this.windOverride.isPresent()) return this.windOverride.get();

		final double windX = this.noise.get(x, 0D, 0D);
		final double windY = this.noise.get(0D, y, 0D);
		final double windZ = this.noise.get(0D, 0D, z);
		return new Vec3(windX, windY, windZ);
	}

	/**
	 * Calculates the strength and movement of the currently-tracked {@link WindDisturbanceHolder}s at a given position.
	 *
	 * @param target The {@link Vec3 target position} to sample at.
	 * @return The strength and {@link Vec3 vector} of the currently-tracked {@link WindDisturbanceHolder}s at a given position.
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private Pair<Double, Vec3> calculateWindDisturbance(Vec3 target) {
		if (this.windDisturbanceSourcesAndHolders.isEmpty()) return NO_DISTURBANCE;
		final ArrayList<WindDisturbanceResult.Success> successes = new ArrayList<>();
		double maxStrength = 0D;

		for (Map.Entry<DataAttachmentTarget, WindDisturbanceHolder<?>> trackedPair : this.getWindDisturbanceSourcesAndHolders().entrySet()) {
			final Object source = trackedPair.getKey();
			final WindDisturbanceHolder<?> holder = trackedPair.getValue();

			((WindDisturbanceHolder) holder).initializeIfNot(source, this.level, true);

			for (WindDisturbance.Instance instance : holder.disturbances()) {
				instance.initializeIfNot(source, this.level);
				final WindDisturbanceResult result = instance.sample(this.level, source, target);
				if (!(result instanceof WindDisturbanceResult.Success success)) continue;
				if (success.strength() <= 0D || success.weight() <= 0D) continue;

				maxStrength = Math.max(maxStrength, success.strength());
				successes.add(success);
			}
		}

		double finalX = 0D;
		double finalY = 0D;
		double finalZ = 0D;
		if (!successes.isEmpty()) {
			double x = 0D;
			double y = 0D;
			double z = 0D;
			double sumOfWeights = 0D;
			for (WindDisturbanceResult.Success success : successes) {
				final double weight = success.weight();
				sumOfWeights += weight;
				final Vec3 vector = success.vector();
				x += weight * vector.x;
				y += weight * vector.y;
				z += weight * vector.z;
			}
			finalX = x / sumOfWeights;
			finalY = y / sumOfWeights;
			finalZ = z / sumOfWeights;
		}

		return Pair.of(maxStrength, new Vec3(finalX, finalY, finalZ));
	}

	/**
	 * Returns the wind disturbance contribution at a given position, ignoring the base wind.
	 *
	 * @param target The {@link Vec3} to check.
	 * @return the movement contributed by {@link WindDisturbanceType}s at the given position.
	 */
	public Vec3 getRawDisturbanceMovement(Vec3 target, boolean applyStrength) {
		if (!this.usable()) return Vec3.ZERO;

		final Pair<Double, Vec3> result = this.calculateWindDisturbance(target);
		if (!applyStrength) return result.getSecond();
		return result.getSecond().scale(result.getFirst());
	}
}
