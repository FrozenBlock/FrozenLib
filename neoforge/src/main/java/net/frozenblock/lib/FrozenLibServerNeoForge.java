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

package net.frozenblock.lib;

import net.frozenblock.lib.config.v2.ConfigSerializer;
import net.frozenblock.lib.event.api.events.LifecycleEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value = FrozenLibConstants.MOD_ID, dist = Dist.DEDICATED_SERVER)
public final class FrozenLibServerNeoForge {

	public FrozenLibServerNeoForge() {
		LifecycleEvents.SERVER_STARTED.register(server -> ConfigSerializer.saveConfigs(true));
	}
}
