/*
 * Copyright (C) 2025-2026 FrozenBlock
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

package net.frozenblock.lib.item.impl.loot;

import io.netty.util.internal.UnstableApi;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.frozenblock.lib.item.mixin.loot.LootTableAccessor;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;

@UnstableApi
public final class MutableLootTable {
	private final ArrayList<MutableLootPool> pools;
	private final ArrayList<Holder<LootItemFunction>> functions = new ArrayList<>();
	private final ContextKeySet paramSet;
	private final Optional<Identifier> randomSequence;

	private MutableLootTable(LootTable table) {
		this.pools = createLootPools(table.pools);
		((LootTableAccessor) table).frozenLib$getModifier().ifPresent(this.functions::add);
		this.paramSet = table.getParamSet();
		this.randomSequence = table.randomSequence;
	}

	/**
	 * @return {@code this} instance's {@link MutableLootTable#pools}.
	 */
	public List<MutableLootPool> pools() {
		return this.pools;
	}

	/**
	 * @return {@code this} instance's {@link MutableLootTable#functions}.
	 */
	public List<Holder<LootItemFunction>> functions() {
		return this.functions;
	}

	/**
	 * @return {@code this} instance's {@link MutableLootTable#paramSet}.
	 */
	public ContextKeySet paramSet() {
		return this.paramSet;
	}

	/**
	 * @return {@code this} instance's {@link MutableLootTable#randomSequence}.
	 */
	public Optional<Identifier> randomSequence() {
		return this.randomSequence;
	}

	/**
	 * @return A new {@link MutableLootTable}, derived from {@link LootTable lootTable}.
	 */
	public static MutableLootTable of(LootTable lootTable) {
		return new MutableLootTable(lootTable);
	}

	/**
	 * @return A new {@link MutableLootTable}, derived from {@link LootTable.Builder builder}.
	 */
	public static MutableLootTable of(LootTable.Builder builder) {
		return new MutableLootTable(builder.build());
	}

	/**
	 * @return {@code this} in the form of a {@link LootTable.Builder}.
	 */
	public LootTable.Builder toBuilder() {
		final LootTable.Builder builder = LootTable.lootTable();
		builder.setParamSet(this.paramSet);
		this.randomSequence.ifPresent(builder::setRandomSequence);
		this.pools.forEach(mutable -> builder.pools.add(mutable.toLootPool()));
		this.functions.forEach(builder.functions::add);
		return builder;
	}

	/**
	 * @return {@code this} in the form of a {@link LootTable}.
	 */
	public LootTable toLootTable() {
		return this.toBuilder().build();
	}

	/**
	 * Copies all of {@code this}'s data into the given {@link LootTable.Builder output}.
	 * <p>
	 * The original data of the {@link LootTable.Builder output} will not be retained.
	 *
	 * @param output The output {@link LootTable.Builder}.
	 */
	public void copyInto(LootTable.Builder output) {
		output.frozenLib$replaceWith(this);
	}

	/**
	 * Runs a {@link Consumer consumer} on each {@link MutableLootPool}.
	 *
	 * @return {@code this}.
	 */
	public MutableLootTable modifyPools(Consumer<MutableLootPool> consumer) {
		this.pools.forEach(consumer);
		return this;
	}

	/**
	 * Runs a {@link Consumer consumer} on each {@link MutableLootPool} that matches the {@link Predicate condition}.
	 *
	 * @return {@code this}.
	 */
	public MutableLootTable modifyPools(Predicate<MutableLootPool> condition, Consumer<MutableLootPool> consumer) {
		this.pools.forEach(pool -> {
			if (condition.test(pool)) consumer.accept(pool);
		});
		return this;
	}

	/**
	 * Converts a {@link List} of {@link LootPool}s to an {@link ArrayList} of {@link MutableLootPool}s.
	 *
	 * @param lootPoolList A {@link List} of {@link LootPool}s to copy.
	 * @return An {@link ArrayList} of {@link MutableLootPool}s.
	 */
	private static ArrayList<MutableLootPool> createLootPools(List<LootPool> lootPoolList) {
		final ArrayList<MutableLootPool> lootPools = new ArrayList<>();
		lootPoolList.forEach(pool -> lootPools.add(new MutableLootPool(pool)));
		return lootPools;
	}

	/**
	 * @param item The required {@link Item}.
	 * @return A {@link Predicate}, used to check if a {@link MutableLootPool} has the given {@link Item item}.
	 */
	public static Predicate<MutableLootPool> has(Item item) {
		return lootPool -> lootPool.hasItem(item);
	}

	/**
	 * @param items The required {@link Item}s.
	 * @return A {@link Predicate}, used to check if a {@link MutableLootPool} has any of the given {@link Item items}.
	 */
	public static Predicate<MutableLootPool> hasAny(Item... items) {
		return lootPool -> lootPool.hasAnyItems(items);
	}

	/**
	 * @param items The required {@link Item}s.
	 * @return A {@link Predicate}, used to check if a {@link MutableLootPool} has all of the given {@link Item items}.
	 */
	public static Predicate<MutableLootPool> hasAll(Item... items) {
		return lootPool -> lootPool.hasAllItems(items);
	}
}
