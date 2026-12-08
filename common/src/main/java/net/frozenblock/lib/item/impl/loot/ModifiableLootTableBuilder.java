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

package net.frozenblock.lib.item.impl.loot;

import io.netty.util.internal.UnstableApi;
import java.util.function.Consumer;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.ApiStatus;

@UnstableApi
@ApiStatus.NonExtendable
public interface ModifiableLootTableBuilder {

	default LootTable.Builder frozenLib$replaceWith(MutableLootTable source) {
		throw new AssertionError("Implemented via mixin");
	}

	default LootTable.Builder frozenLib$modifyPools(Consumer<? super LootPool.Builder> modifier) {
		throw new AssertionError("Implemented via mixin");
	}
}
