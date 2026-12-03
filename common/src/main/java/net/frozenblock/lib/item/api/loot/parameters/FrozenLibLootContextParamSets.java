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

package net.frozenblock.lib.item.api.loot.parameters;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.platform.api.registry.DeferredHolder;
import net.frozenblock.lib.platform.api.registry.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.ApiStatus;

@UtilityClass
public final class FrozenLibLootContextParamSets {
	private static final DeferredRegister<ContextKeySet> REGISTER = DeferredRegister.create(
		Registries.CONTEXT_KEY_SET,
		FrozenLibConstants.MOD_ID
	);

	public static final DeferredHolder<ContextKeySet, ContextKeySet> FIRE_TYPE = REGISTER.register(
		"fire_type",
		() -> new ContextKeySet.Builder()
			.required(LootContextParams.THIS_ENTITY)
			.required(LootContextParams.ORIGIN)
			.optional(LootContextParams.DAMAGE_SOURCE)
			.build()
	);

	static {
		REGISTER.register();
	}

	@ApiStatus.Internal
	public static void init() {}
}
