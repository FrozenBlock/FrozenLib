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

package net.frozenblock.lib.block.api.fire;

import it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.block.impl.fire.FireData;
import net.frozenblock.lib.block.impl.fire.FireType;
import net.frozenblock.lib.item.api.loot.parameters.FrozenLibLootContextParamSets;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.frozenblock.lib.tag.api.FrozenLibBlockTags;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.TriState;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.Nullable;

@UtilityClass
public final class FireTypes {
	public static final ResourceKey<FireType> FIRE = createKey(FrozenLibConstants.id("fire"));
	public static final ResourceKey<FireType> DEFAULT = FIRE;

	/**
	 * @return the {@link FireType} (in {@link Holder} form) with the given {@link ResourceKey}, if available.
	 */
	public static Optional<? extends Holder<FireType>> get(RegistryAccess registryAccess, ResourceKey<FireType> id) {
		return registryAccess.lookup(FrozenLibRegistries.FIRE_TYPE).flatMap(registry -> registry.get(id));
	}

	/**
	 * @param ignoreEnabled whether to ignore the result of {@link FireType#isEnabled()} for this search.
	 * @return the {@link FireType} (in {@link Holder} form) for the given {@link Block}, if available.
	 * <p>
	 * Determined by {@link FireType.SourceSettings#fireSourceBlocks()}.
	 */
	public static Optional<Holder<FireType>> getTypeHolderForBlock(RegistryAccess registryAccess, Block block, boolean ignoreEnabled) {
		return registryAccess.lookup(FrozenLibRegistries.FIRE_TYPE)
			.flatMap(registry -> registry.stream()
				.filter(fireType -> (ignoreEnabled || fireType.isEnabled()) && fireType.sourceSettings().fireSourceBlocks().contains(block.builtInRegistryHolder()))
				.findFirst()
				.map(registry::wrapAsHolder)
			);
	}

	/**
	 * @param ignoreEnabled whether to ignore the result of {@link FireType#isEnabled()} for this search.
	 * @return the {@link FireType} (in {@link ResourceKey} form) for the given {@link Block}, if available.
	 * <p>
	 * Determined by {@link FireType.SourceSettings#fireSourceBlocks()}.
	 */
	public static Optional<ResourceKey<FireType>> getTypeKeyForBlock(RegistryAccess registryAccess, Block block, boolean ignoreEnabled) {
		return getTypeHolderForBlock(registryAccess, block, ignoreEnabled).flatMap(Holder::unwrapKey);
	}

	/**
	 * @return the {@link FireType} (in {@link Holder} form) to select for the given {@link Entity}, if available and not on the logical client.
	 */
	public static Optional<Holder<FireType>> getTypeHolderForEntity(Entity entity) {
		if (!(entity.level() instanceof ServerLevel level)) return Optional.empty();

		final Optional<Registry<FireType>> registry = entity.registryAccess().lookup(FrozenLibRegistries.FIRE_TYPE);
		if (registry.isEmpty()) return Optional.empty();

		final List<FireType> availableTypes = registry.get().stream().filter(FireType::isEnabled).toList();
		if (availableTypes.isEmpty()) return Optional.empty();

		@Nullable Weighted<FireType> prioritizedType = null;
		final LootContext context = createContext(level, entity);
		for (FireType type : availableTypes) {
			final Map<Integer, Boolean> alwaysApplyToByPriority = evaluateWithPriority(context, type.spreadSettings().alwaysApplyToWhen());
			final Map<Integer, Boolean> cannotApplyToByPriority = evaluateWithPriority(context, type.spreadSettings().cannotApplyToWhen());

			final int highestPriority = Math.max(
				alwaysApplyToByPriority.keySet().stream().max(Integer::compareTo).orElse(0),
				cannotApplyToByPriority.keySet().stream().max(Integer::compareTo).orElse(0)
			);

			if (prioritizedType != null && prioritizedType.weight() >= highestPriority) continue;

			final @Nullable Weighted<FireType> previousPrioritizedType = prioritizedType;
			for (int priority = 0; priority <= highestPriority; priority++) {
				final Optional<Boolean> alwaysApplyTo = Optional.ofNullable(alwaysApplyToByPriority.get(priority));
				final Optional<Boolean> cannotApplyTo = Optional.ofNullable(cannotApplyToByPriority.get(priority));

				if (cannotApplyTo.isPresent() && cannotApplyTo.get()) {
					prioritizedType = previousPrioritizedType;
					continue;
				}

				if (alwaysApplyTo.isPresent() && alwaysApplyTo.get() && (prioritizedType == null || prioritizedType.weight() < priority)) {
					prioritizedType = new Weighted<>(type, priority);
				}
			}
		}

		return prioritizedType != null
			? Optional.of(registry.get().wrapAsHolder(prioritizedType.value()))
			:Optional.empty();
	}

	/**
	 * @return whether the {@link Entity} can be set on fire with the {@link FireType}, or {@code false} if on the logical client.
	 */
	public static boolean getApplicabilityForEntity(Entity entity, FireType fireType) {
		if (!(entity.level() instanceof ServerLevel level)) return false;

		final LootContext context = createContext(level, entity);

		final Map<Integer, Boolean> alwaysApplyToByPriority = evaluateWithPriority(context, fireType.spreadSettings().alwaysApplyToWhen());
		final Map<Integer, Boolean> cannotApplyToByPriority = evaluateWithPriority(context, fireType.spreadSettings().cannotApplyToWhen());

		final int highestPriority = Math.max(
			alwaysApplyToByPriority.keySet().stream().max(Integer::compareTo).orElse(0),
			cannotApplyToByPriority.keySet().stream().max(Integer::compareTo).orElse(0)
		);

		for (int priority = highestPriority; priority >= 0; priority--) {
			final Optional<Boolean> alwaysApplyTo = Optional.ofNullable(alwaysApplyToByPriority.get(priority));
			final Optional<Boolean> cannotApplyTo = Optional.ofNullable(cannotApplyToByPriority.get(priority));

			if (cannotApplyTo.isPresent() && cannotApplyTo.get()) return false;
			if (alwaysApplyTo.isPresent() && alwaysApplyTo.get()) return true;
		}

		return true;
	}

	/**
	 * @return whether the {@link Entity} is vulnerable to, neutral to, or immune to damage from the {@link FireType}.
	 * <p>
	 * - {@link TriState#TRUE TRUE}: The {@link Entity} is considered vulnerable to damage.
	 * <p>
	 * - {@link TriState#DEFAULT DEFAULT}: The {@link Entity} is considered neutral to damage.
	 * <p>
	 * - {@link TriState#FALSE FALSE}: The {@link Entity} is considered immune to damage.
	 */
	public static TriState getDamageVulnerabilityForEntity(ServerLevel level, Entity entity, FireType fireType) {
		final LootContext context = createContext(level, entity);

		final Map<Integer, Boolean> vulnerableToByPriority = evaluateWithPriority(context, fireType.damageSettings().vulnerableToDamageWhen());
		final Map<Integer, Boolean> immuneToByPriority = evaluateWithPriority(context, fireType.damageSettings().immuneToDamageWhen());

		final int highestPriority = Math.max(
			vulnerableToByPriority.keySet().stream().max(Integer::compareTo).orElse(0),
			immuneToByPriority.keySet().stream().max(Integer::compareTo).orElse(0)
		);

		for (int priority = highestPriority; priority >= 0; priority--) {
			final Optional<Boolean> vulnerableTo = Optional.ofNullable(vulnerableToByPriority.get(priority));
			final Optional<Boolean> immuneTo = Optional.ofNullable(immuneToByPriority.get(priority));

			if (immuneTo.isPresent() && immuneTo.get()) return TriState.FALSE;
			if (vulnerableTo.isPresent() && vulnerableTo.get()) return TriState.TRUE;
		}

		return TriState.DEFAULT;
	}

	/**
	 * @return the {@link FireType} (in {@link ResourceKey} form) to select for the given {@link Entity}, if available and not on the logical client.
	 */
	public static Optional<ResourceKey<FireType>> getTypeKeyForEntity(Entity entity) {
		return getTypeHolderForEntity(entity).flatMap(Holder::unwrapKey);
	}

	/**
	 * @return the {@link ResourceKey} of the current {@link FireType} attached to the given {@link Entity}, if available.
	 */
	public static Optional<ResourceKey<FireType>> getTypeFromEntity(Entity entity) {
		final FireData fireData = FireData.ATTACHMENT.get(entity);
		if (fireData != null) return fireData.type().unwrapKey();
		return Optional.empty();
	}

	/**
	 * @return the {@link ResourceKey} of the current {@link FireType} attached to the given {@link Entity}, if available.
	 * <p>
	 * If the {@link Entity} does not have an attached {@link FireType}, the {@link #DEFAULT default FireType} will be used.
	 */
	public static Optional<Holder<FireType>> getFromEntityOrDefault(Entity entity) {
		return getFromDataOrDefault(entity.registryAccess(), FireData.ATTACHMENT.get(entity));
	}

	/**
	 * @return the {@link FireType} (in {@link Holder} form) of the given {@link FireData}, if available.
	 * <p>
	 * If the {@link FireData} is {@code null}, the {@link #DEFAULT default FireType} will be used.
	 */
	public static Optional<Holder<FireType>> getFromDataOrDefault(RegistryAccess registryAccess, @Nullable FireData data) {
		return data == null
			? registryAccess.lookup(FrozenLibRegistries.FIRE_TYPE).flatMap(registry -> registry.get(DEFAULT))
			: Optional.ofNullable(data.type());
	}

	/**
	 * @param level The current {@link ServerLevel}.
	 * @param entity The {@link Entity} being evaluated.
	 * @return The {@link LootContext} to be used to determine which {@link FireType} to select.
	 */
	private static LootContext createContext(ServerLevel level, Entity entity) {
		final LootParams.Builder builder = new LootParams.Builder(level);
		builder.withParameter(LootContextParams.THIS_ENTITY, entity);
		builder.withParameter(LootContextParams.ORIGIN, entity.position());
		if (entity instanceof LivingEntity livingEntity) builder.withOptionalParameter(LootContextParams.DAMAGE_SOURCE, livingEntity.getLastDamageSource());

		return new LootContext.Builder(builder.create(FrozenLibLootContextParamSets.FIRE_TYPE.get())).create(Optional.empty());
	}

	/**
	 * @param context The {@link LootContext} to evaluate each {@link LootItemCondition condition} with.
	 * @param conditions The {@link LootItemCondition conditions} to evaluate, weighted by their priority.
	 * @return A {@link WeightedList} containing the statuses of each condition's success by their priority.
	 */
	private static Map<Integer, Boolean> evaluateWithPriority(LootContext context, WeightedList<Holder<LootItemCondition>> conditions) {
		final Map<Integer, Boolean> successes = new Int2BooleanOpenHashMap();
		for (Weighted<Holder<LootItemCondition>> condition : conditions.unwrap()) {
			final int priority = condition.weight();
			final Optional<Boolean> currentSuccess = Optional.ofNullable(successes.get(priority));

			final boolean success = condition.value().value().test(context);
			successes.put(priority, currentSuccess.map(current -> current && success).orElse(success));
		}
		return successes;
	}

	public static ResourceKey<FireType> createKey(Identifier id) {
		return ResourceKey.create(FrozenLibRegistries.FIRE_TYPE, id);
	}

	public static void register(
		BootstrapContext<FireType> context,
		ResourceKey<FireType> name,
		FireType.Builder builder
	) {
		register(context, name, builder.build());
	}

	public static void register(
		BootstrapContext<FireType> context,
		ResourceKey<FireType> name,
		FireType fireType
	) {
		context.register(name, fireType);
	}

	public static void bootstrap(BootstrapContext<FireType> context) {
		final HolderGetter<Block> blocks = context.lookup(Registries.BLOCK);
		register(
			context,
			FIRE,
			FireType.builder().fireSourceBlocks(blocks.getOrThrow(FrozenLibBlockTags.DEFAULT_FIRE_BLOCKS))
		);
	}
}
