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

package net.frozenblock.lib.embedding.impl.client;

import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public interface CellPartRenderView {

	List<Embed> frozenLib$getParts(BlockPos pos);

	@Nullable
	BlockState frozenLib$getEncased(BlockPos pos);

	@Nullable
	EncasedTile frozenLib$getEncasedCell(BlockPos pos);

	boolean frozenLib$hasContents();

	default boolean frozenLib$hasFluids() {
		return true;
	}

	boolean frozenLib$isFilled(BlockPos pos);

	/**
	 * @return the tiles of a section of the region that hold embeds or an encased block, as {@link OverlayCasters} bits, or null when it holds none
	 */
	default long @Nullable [] frozenLib$sectionContents(int sectionX, int sectionY, int sectionZ) {
		return null;
	}

	default boolean frozenLib$contentsNear(BlockPos pos) {
		return this.frozenLib$hasContents();
	}

	default FluidState @Nullable [] frozenLib$getFluidSides(BlockPos pos) {
		return null;
	}

	default boolean frozenLib$mayCast() {
		return true;
	}

	default boolean frozenLib$casts(BlockPos pos) {
		return true;
	}

	/**
	 * @return the tiles of the position's section a caster may paint, as {@link OverlayCasters} bits, or null when the region keeps none
	 */
	default long @Nullable [] frozenLib$reached(BlockPos pos) {
		return null;
	}

	/**
	 * @return the tiles of a section of the region that hold a caster, as {@link OverlayCasters} bits, or null when the region doesn't hold the section
	 */
	default long @Nullable [] frozenLib$sectionCasters(int sectionX, int sectionY, int sectionZ) {
		return null;
	}

	@Nullable
	default Drapes.Cache frozenLib$castCache() {
		return null;
	}

	/**
	 * @return the block renderer meshing this region, for shader packs that need the drawn block
	 */
	@Nullable
	default Object frozenLib$shaderRenderer() {
		return null;
	}

	default void frozenLib$setShaderRenderer(@Nullable Object renderer) {}

	default void frozenLib$enter(BlockPos pos) {}

	default void frozenLib$leave() {}
}
