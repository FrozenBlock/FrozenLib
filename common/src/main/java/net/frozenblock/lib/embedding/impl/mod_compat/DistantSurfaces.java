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

package net.frozenblock.lib.embedding.impl.mod_compat;

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import it.unimi.dsi.fastutil.shorts.ShortIterator;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class DistantSurfaces {

	public static BlockState seenFromAfar(ChunkAccess chunk, BlockPos pos, BlockState primary) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return primary;

		final LevelChunkSection[] sections = chunk.getSections();
		final int index = chunk.getSectionIndex(pos.getY());
		if (index < 0 || index >= sections.length) return primary;

		return seenFromAfar(sections[index], pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, primary);
	}

	public static BlockState seenFromAfar(LevelChunkSection section, int x, int y, int z, BlockState primary) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return primary;

		final List<Embed> parts = CellPartStorage.of(section).frozenLib$getParts(x, y, z);
		final FluidState fluid = LoggedFluidStorage.of(section).frozenLib$getLoggedFluid(x, y, z);
		if (parts.isEmpty() && fluid.isEmpty()) return primary;

		BlockState surface = primary;
		double top = top(primary.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
		for (Embed part : parts) {
			final VoxelShape shape = part.layer()
				? part.state().getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
				: part.state().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			if (shape.isEmpty()) continue;

			final double partTop = part.offset().y + shape.max(Direction.Axis.Y);
			if (partTop >= top) {
				top = partTop;
				surface = part.state();
			}
		}
		return !fluid.isEmpty() && fluid.getOwnHeight() > top ? fluid.createLegacyBlock() : surface;
	}

	public static PalettedContainer<BlockState> seenFromAfar(LevelChunkSection section, PalettedContainer<BlockState> states) {
		final Short2ObjectMap<List<Embed>> parts = CellPartStorage.of(section).frozenLib$getParts();
		final PalettedContainer<FluidState> fluids = LoggedFluidStorage.of(section).frozenLib$getLoggedFluids();
		if (parts.isEmpty() && fluids == null) return states;

		PalettedContainer<BlockState> seen = null;
		for (ShortIterator tiles = parts.keySet().iterator(); tiles.hasNext(); ) {
			final short tile = tiles.nextShort();
			final int x = SectionPos.sectionRelativeX(tile);
			final int y = SectionPos.sectionRelativeY(tile);
			final int z = SectionPos.sectionRelativeZ(tile);
			seen = substitute(section, states, seen, x, y, z);
		}

		if (fluids != null) {
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						if (!fluids.get(x, y, z).isEmpty()) seen = substitute(section, states, seen, x, y, z);
					}
				}
			}
		}

		return seen == null ? states : seen;
	}

	private static @Nullable PalettedContainer<BlockState> substitute(
		LevelChunkSection section,
		PalettedContainer<BlockState> states,
		@Nullable PalettedContainer<BlockState> seen,
		int x,
		int y,
		int z
	) {
		final BlockState primary = states.get(x, y, z);
		final BlockState surface = seenFromAfar(section, x, y, z, primary);
		if (surface == primary) return seen;

		final PalettedContainer<BlockState> copy = seen == null ? states.copy() : seen;
		copy.getAndSetUnchecked(x, y, z, surface);
		return copy;
	}

	private static double top(VoxelShape shape) {
		return shape.isEmpty() ? 0D : shape.max(Direction.Axis.Y);
	}
}
