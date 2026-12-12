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

package net.frozenblock.lib.embedding.impl.fluid;

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public interface LoggedFluidSection {

	@Nullable PalettedContainer<FluidState> frozenLib$getLoggedFluids();

	void frozenLib$setLoggedFluids(@Nullable PalettedContainer<FluidState> fluids);

	FluidState frozenLib$getLoggedFluid(int x, int y, int z);

	FluidState frozenLib$setLoggedFluid(int x, int y, int z, FluidState fluid);

	Short2ObjectMap<EncasedTile> frozenLib$getEncased();

	void frozenLib$setEncased(Short2ObjectMap<EncasedTile> encased);

	@Nullable EncasedTile frozenLib$getEncasedCell(int x, int y, int z);

	default @Nullable BlockState frozenLib$getEncased(int x, int y, int z) {
		final EncasedTile cell = this.frozenLib$getEncasedCell(x, y, z);
		return cell == null ? null : cell.state();
	}

	void frozenLib$setEncased(int x, int y, int z, @Nullable EncasedTile cell);

	/**
	 * @return the fluid in each side of the tiles whose dividing block splits them, by packed position
	 */
	Short2ObjectMap<FluidState[]> frozenLib$getSides();

	void frozenLib$setSides(Short2ObjectMap<FluidState[]> sides);

	FluidState @Nullable [] frozenLib$getSides(int x, int y, int z);

	void frozenLib$setSides(int x, int y, int z, FluidState @Nullable [] sides);
}
