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

package net.frozenblock.lib.embedding.impl.event.platform;

import java.util.function.Supplier;
import lombok.experimental.UtilityClass;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class EmbedPlaceEventImpl {

	public static InteractionResult place(Level level, BlockPos pos, @Nullable Player player, Direction face, Supplier<InteractionResult> action) {
		if (level.isClientSide()) return action.get();
		if (EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), face)) return InteractionResult.FAIL;

		final boolean capturing = level.captureBlockSnapshots;
		level.captureBlockSnapshots = false;
		try {
			return action.get();
		} finally {
			level.captureBlockSnapshots = capturing;
		}
	}
}
