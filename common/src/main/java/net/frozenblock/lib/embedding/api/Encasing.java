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

package net.frozenblock.lib.embedding.api;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.impl.EncasingImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

@UtilityClass
public final class Encasing {
	/**
	 * Vanilla's freezing, extended to blocks that hold water.
	 */
	public static final Identifier FREEZE = FrozenLibConstants.id("freeze");
	/**
	 * Vanilla's lava-meets-water rule, extended to embedded lava.
	 */
	public static final Identifier HARDEN = FrozenLibConstants.id("harden");
	/**
	 * Vanilla's lava-falls-into-water rule, extended to embedded water.
	 */
	public static final Identifier QUENCH = FrozenLibConstants.id("quench");

	/**
	 * Encases the tile in {@code casing}, keeping the host and any embeds that survive being encased.
	 *
	 * @return whether the tile was encased
	 */
	public static boolean apply(ServerLevel level, BlockPos pos, Identifier kind, BlockState casing) {
		return EncasingImpl.apply(level, pos, casing);
	}

	public static boolean allows(BlockGetter level, BlockPos pos, Identifier kind) {
		return EncasingImpl.allows(level, pos);
	}
}
