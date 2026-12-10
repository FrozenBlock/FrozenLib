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

package net.frozenblock.lib.sound.api.bound;

import java.util.function.Predicate;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.registry.FrozenLibBuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.ApiStatus;

/**
 * Conditions for {@link BoundSoundSettings#keepWhile()}, tested on clients only.
 */
@UtilityClass
public final class BoundSoundConditions {
	public static final Identifier NOT_SILENT = FrozenLibConstants.id("not_silent");
	public static final Identifier ALIVE = FrozenLibConstants.id("alive");
	public static final Identifier USING_ITEM = FrozenLibConstants.id("using_item");
	private static final Predicate<Entity> NOT_SILENT_CONDITION = entity -> !entity.isSilent();

	/**
	 * Registers a stateless condition. Register it on both sides, as clients test it.
	 */
	public static void register(Identifier id, Predicate<Entity> condition) {
		Registry.register(FrozenLibBuiltInRegistries.BOUND_SOUND_CONDITION, id, condition);
	}

	/**
	 * @return the condition registered under the id, or {@link #NOT_SILENT} when none is
	 */
	public static Predicate<Entity> get(Identifier id) {
		final Predicate<Entity> condition = FrozenLibBuiltInRegistries.BOUND_SOUND_CONDITION.getValue(id);
		return condition != null ? condition : NOT_SILENT_CONDITION;
	}

	@ApiStatus.Internal
	public static void bootstrap(Registry<Predicate<Entity>> registry) {
		Registry.register(registry, NOT_SILENT, NOT_SILENT_CONDITION);
		Registry.register(registry, ALIVE, Entity::isAlive);
		Registry.register(registry, USING_ITEM, entity -> entity instanceof LivingEntity living && living.isUsingItem());
	}
}
