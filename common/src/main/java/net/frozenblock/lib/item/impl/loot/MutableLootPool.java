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
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.frozenblock.lib.item.mixin.loot.LootPoolAccessor;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProvider;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProvider;

@UnstableApi
public class MutableLootPool {
	public ArrayList<LootPoolEntryContainer> entries = new ArrayList<>();
	public ArrayList<Holder<LootItemCondition>> conditions = new ArrayList<>();
	public ArrayList<Holder<LootItemFunction>> functions = new ArrayList<>();
	public Holder<ContextIntProvider> rolls;
	public Holder<ContextFloatProvider> bonusRolls;

	public MutableLootPool(LootPool lootPool) {
		final LootPoolAccessor accessor = (LootPoolAccessor) lootPool;
		this.entries.addAll(lootPool.entries);
		accessor.frozenLib$getCondition().ifPresent(this.conditions::add);
		accessor.frozenLib$getModifier().ifPresent(this.functions::add);
		this.rolls = accessor.frozenLib$getRolls();
		this.bonusRolls = accessor.frozenLib$getBonusRolls();
	}

	/**
	 * @return {@code this} in the form of a {@link LootPool.Builder}.
	 */
	public LootPool.Builder toBuilder() {
		final LootPool.Builder builder = LootPool.lootPool();
		this.entries.forEach(builder.entries::add);
		this.conditions.forEach(builder.conditions::add);
		this.functions.forEach(builder.functions::add);
		builder.setRolls(this.rolls);
		builder.setBonusRolls(this.bonusRolls);
		return builder;
	}

	/**
	 * @return {@code this} in the form of a {@link LootPool}.
	 */
	public LootPool toLootPool() {
		return this.toBuilder().build();
	}

	/**
	 * Adds an entry to the pool.
	 *
	 * @param entry The {@link LootPoolEntryContainer} to add, in {@code builder} form.
	 * @return this
	 */
	public MutableLootPool add(LootPoolEntryContainer.Builder<?> entry) {
		this.entries.add(entry.build());
		return this;
	}

	/**
	 * Adds an {@link Item} to the loot pool.
	 *
	 * @param item The {@link Item} entry to add.
	 * @param weight The weight of the entry being added.
	 * @param function The {@link LootItemFunction}s to apply to the new entry, in {@code builder} form.
	 * @return this
	 */
	public MutableLootPool add(ItemLike item, int weight, LootItemFunction.Builder function) {
		this.entries.add(LootItem.lootTableItem(item).setWeight(weight).apply(function).build());
		return this;
	}

	/**
	 * Adds one or more {@link Item}s to the loot pool.
	 *
	 * @param weight The weight of the entry being added.
	 * @param function The {@link LootItemFunction}s to apply to the new entry, in {@code builder} form.
	 * @param items The {@link Item} entries to add.
	 * @return this
	 */
	public MutableLootPool addAll(int weight, LootItemFunction.Builder function, ItemLike ... items) {
		for (ItemLike item : items) this.add(item, weight, function);
		return this;
	}

	/**
	 * Removes {@link LootItem raw item entries} holding given {@link Item item}.
	 *
	 * @param item The {@link Item} to check for.
	 * @return {@code this}.
	 */
	public MutableLootPool remove(ItemLike item) {
		for (LootPoolEntryContainer entryContainer : this.entries) {
			if (!(entryContainer instanceof LootItem lootItem)) continue;
			if (!item.equals(lootItem.item.value())) continue;

			this.entries.remove(entryContainer);
			return this;
		}

		// Failed to remove item from the loot pool.
		return this;
	}

	/**
	 * Removes {@link LootItem raw item entries} holding any of the given {@link Item items}.
	 *
	 * @param items The {@link Item}s to check for.
	 * @return {@code this}.
	 */
	public MutableLootPool remove(ItemLike... items) {
		this.entries.removeIf(entry -> {
			if (!(entry instanceof LootItem lootItem)) return false;

			for (ItemLike item : items) {
				if (!item.equals(lootItem.item.value())) continue;
				return true;
			}

			return false;
		});

		return this;
	}

	/**
	 * Removes {@link LootItem raw item entries} holding an {@link Item} that is contained within the given {@link TagKey tag}.
	 *
	 * @param tag The {@link TagKey} to check for.
	 * @return {@code this}.
	 */
	public MutableLootPool remove(TagKey<Item> tag) {
		this.entries.removeIf(entry -> {
			if (!(entry instanceof LootItem lootItem)) return false;
			return lootItem.item.value().builtInRegistryHolder().is(tag);
		});

		return this;
	}

	/**
	 * Removes {@link LootItem raw item entries} holding an {@link Item} that matches the given {@link Predicate predicate}.
	 *
	 * @param predicate The {@link Predicate} to check {@link Item}s with.
	 * @return {@code this}.
	 */
	public MutableLootPool remove(Predicate<Item> predicate) {
		this.entries.removeIf(entry -> {
			if (!(entry instanceof LootItem lootItem)) return false;
			if (!predicate.test(lootItem.item.value())) return false;
			return true;
		});

		return this;
	}

	// TODO: mutable loot pool entry container?
	public MutableLootPool replace(ItemLike original, ItemLike replacement) {
		for (int i = 0; i < this.entries.size(); i++) {
			final LootPoolEntryContainer entryContainer = this.entries.get(i);
			if (!(entryContainer instanceof LootItem lootItem)) return this;
			if (!original.equals(lootItem.item.value())) continue;

			final MutableLootItem mutableLootItem = new MutableLootItem(lootItem);
			mutableLootItem.setItem(replacement);
			this.entries.set(i, mutableLootItem.build());
		}

		return this;
	}

	/**
	 * Adds a {@link LootItemCondition} (in {@link LootItemCondition.Builder} form) to the {@link MutableLootPool}.
	 * @param builder The {@link LootItemCondition} (in {@link LootItemCondition.Builder} form) to add.
	 * @return {@code this}.
	 */
	public MutableLootPool when(LootItemCondition.Builder builder) {
		return this.when(Holder.direct(builder.build()));
	}

	/**
	 * Adds a {@link LootItemCondition} (in {@link Holder form}) to the {@link MutableLootPool}.
	 * @param condition The {@link LootItemCondition} (in {@link Holder form}) to add.
	 * @return {@code this}.
	 */
	public MutableLootPool when(Holder<LootItemCondition> condition) {
		this.conditions.add(condition);
		return this;
	}

	/**
	 * Checks whether the {@link MutableLootPool} contains the given {@link Item item}.
	 *
	 * @param item the {@link Item} to check for.
	 * @return Whether {@link Item item} was found.
	 */
	public boolean hasItem(Item item) {
		for (LootPoolEntryContainer entryContainer : this.entries) {
			if (!(entryContainer instanceof LootItem lootItem)) continue;
			if (item.equals(lootItem.item.value())) return true;
		}
		return false;
	}

	/**
	 * Checks whether the {@link MutableLootPool} contains an {@link Item} that matches the given {@link Predicate predicate}.
	 *
	 * @param predicate The {@link Predicate} to check {@link Item}s with.
	 * @return Whether an {@link Item} that matches the given {@link Predicate predicate} was found.
	 */
	public boolean hasItem(Predicate<Item> predicate) {
		for (LootPoolEntryContainer entryContainer : this.entries) {
			if (!(entryContainer instanceof LootItem lootItem)) continue;
			if (predicate.test(lootItem.item.value())) return true;
		}
		return false;
	}

	/**
	 * Checks whether the {@link MutableLootPool} contains an {@link Item} in the given {@link TagKey tag}.
	 *
	 * @param tag The {@link TagKey} to check for.
	 * @return Whether an {@link Item} is contained within the given {@link TagKey tag} was found.
	 */
	public boolean hasItem(TagKey<Item> tag) {
		for (LootPoolEntryContainer entryContainer : this.entries) {
			if (!(entryContainer instanceof LootItem lootItem)) continue;
			if (lootItem.item.value().builtInRegistryHolder().is(tag)) return true;
		}
		return false;
	}

	/**
	 * Checks whether the {@link MutableLootPool} contains any of the given {@link Item items}.
	 *
	 * @param items The {@link Item}s to check for.
	 * @return Whether any of the given {@link Item items} were found.
	 */
	public boolean hasAnyItems(Item... items) {
		for (LootPoolEntryContainer entryContainer : this.entries) {
			if (!(entryContainer instanceof LootItem lootItem)) continue;

			for (Item item : items) {
				if (item.equals(lootItem.item.value())) return true;
			}
		}
		return false;
	}

	/**
	 * Checks whether the {@link MutableLootPool} contains all of the given {@link Item items}.
	 *
	 * @param items The {@link Item}s to check for.
	 * @return Whether all of the given {@link Item items} were found.
	 */
	public boolean hasAllItems(Item ... items) {
		final Map<Item, Boolean> foundMap = new HashMap<>();
		for (Item item : items) {
			if (foundMap.getOrDefault(item, false)) continue;

			foundMap.put(item, false);
			for (LootPoolEntryContainer entryContainer : this.entries) {
				if (!(entryContainer instanceof LootItem lootItem)) continue;
				if (!item.equals(lootItem.item.value())) continue;
				foundMap.put(item, true);
			}
		}
		return !foundMap.containsValue(false);
	}
}
