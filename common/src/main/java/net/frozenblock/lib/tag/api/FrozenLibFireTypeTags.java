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

package net.frozenblock.lib.tag.api;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.block.impl.fire.FireType;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.tags.TagKey;

@UtilityClass
public class FrozenLibFireTypeTags {
	public static final TagKey<FireType> DEFAULT_FIRE_CAN_REPLACE = bind("default_fire_can_replace");
	public static final TagKey<FireType> SOUL_FIRE_CAN_REPLACE = bind("soul_fire_can_replace");

	private static TagKey<FireType> bind(String path) {
		return TagKey.create(FrozenLibRegistries.FIRE_TYPE, FrozenLibConstants.id(path));
	}
}
