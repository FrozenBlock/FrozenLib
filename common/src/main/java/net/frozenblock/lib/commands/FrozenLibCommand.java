/*
 * Copyright (C) 2024-2026 FrozenBlock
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

package net.frozenblock.lib.commands;

import com.mojang.brigadier.CommandDispatcher;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.config.v2.impl.ConfigCommand;
import net.frozenblock.lib.embedding.impl.command.EmbedCommand;
import net.frozenblock.lib.entity.api.spottingicon.command.SpottingIconCommand;
import net.frozenblock.lib.levelgen.structure.impl.StructureUpgradeCommand;
import net.frozenblock.lib.screenshake.api.command.ScreenShakeCommand;
import net.frozenblock.lib.tag.impl.TagListCommand;
import net.frozenblock.lib.wind.command.WindCommand;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class FrozenLibCommand {

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("frozenlib")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
			.then(ConfigCommand.buildSubCommand())
			.then(EmbedCommand.buildSubCommand())
			.then(ScreenShakeCommand.buildSubCommand())
			.then(SpottingIconCommand.buildSubCommand())
			.then(StructureUpgradeCommand.buildSubCommand())
			.then(TagListCommand.buildSubCommand())
			.then(WindCommand.buildSubCommand())
		);
	}
}
