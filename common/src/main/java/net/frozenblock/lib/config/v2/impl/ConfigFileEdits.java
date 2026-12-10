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
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.config.v2.config.ConfigData;
import net.frozenblock.lib.config.v2.impl.network.ConfigEntrySyncPacket;
import net.frozenblock.lib.config.v2.registry.ConfigV2Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class ConfigFileEdits {

	public static List<ConfigData<?>> readEdited() {
		final List<ConfigData<?>> edited = new ArrayList<>();
		for (ConfigData<?> data : List.copyOf(ConfigV2Registry.allConfigData())) {
			if (data.reloadIfEdited()) edited.add(data);
		}
		if (!edited.isEmpty()) FrozenLibConstants.LOGGER.info("Read the edited config files {}", edited.stream().map(data -> data.id().toString()).toList());
		return edited;
	}

	public static void onDataReload(MinecraftServer server) {
		final List<ConfigData<?>> edited = readEdited();
		if (edited.isEmpty()) return;

		for (ServerPlayer player : server.getPlayerList().getPlayers()) ConfigEntrySyncPacket.sendDataS2C(player, edited);
	}
}
