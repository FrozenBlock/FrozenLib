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

package net.frozenblock.lib.config.v2.impl;

import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.config.v2.entry.ConfigEntry;
import net.frozenblock.subpacks.api.SubPacksApi;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class ConfigPackSettings {
	// Held until init so SubPacks is not touched while mixins load; NeoForge constructs other mods on other threads.
	private static final List<ConfigEntry<?>> WAITING = new ArrayList<>();
	private static boolean ready;

	public static void init() {
		final List<ConfigEntry<?>> waiting;
		synchronized (WAITING) {
			ready = true;
			waiting = List.copyOf(WAITING);
			WAITING.clear();
		}
		waiting.forEach(ConfigPackSettings::give);
	}

	public static void register(ConfigEntry<?> entry) {
		synchronized (WAITING) {
			if (!ready) {
				WAITING.add(entry);
				return;
			}
		}
		give(entry);
	}

	private static void give(ConfigEntry<?> entry) {
		final Object value = entry.defaultValue();
		if (!(value instanceof Boolean || value instanceof Number || value instanceof String)) return;

		final String path = entry.id().path().substring(entry.configData().id().path().length() + 1);
		SubPacksApi.registerSetting(entry.id().namespace(), path.replace('/', '.'), entry);
	}
}
