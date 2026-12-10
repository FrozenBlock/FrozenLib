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

package net.frozenblock.lib.embedding.impl;

import net.frozenblock.lib.embedding.api.Embed;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public interface CellPartTarget {

	void frozenLib$setTarget(BlockPos pos, @Nullable Embed part);

	@Nullable
	Embed frozenLib$getTarget(BlockPos pos);

	/**
	 * @return whether a target change this tick may be broadcast now rather than at the start of the next tick
	 */
	boolean frozenLib$mayBroadcast(long gameTime);

	boolean frozenLib$preventsDrops();
}
