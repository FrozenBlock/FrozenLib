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

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import java.util.List;
import java.util.function.BiConsumer;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class CellLights {

	public static void forEach(LevelChunkSection section, BiConsumer<BlockPos, BlockState> consumer) {
		final LoggedFluidSection fluids = LoggedFluidStorage.of(section);
		forEach(CellPartStorage.of(section).frozenLib$getParts(), fluids.frozenLib$getEncased(), fluids.frozenLib$getLoggedFluids(), consumer);
	}

	public static void forEach(
		@Nullable Short2ObjectMap<List<Embed>> parts,
		@Nullable Short2ObjectMap<EncasedTile> encased,
		@Nullable PalettedContainerRO<FluidState> fluids,
		BiConsumer<BlockPos, BlockState> consumer
	) {
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		if (parts != null) {
			for (Short2ObjectMap.Entry<List<Embed>> cell : parts.short2ObjectEntrySet()) {
				for (Embed part : cell.getValue()) {
					if (part.state().getLightEmission() > 0) consumer.accept(unpack(pos, cell.getShortKey()), part.state());
				}
			}
		}
		if (encased != null) {
			for (Short2ObjectMap.Entry<EncasedTile> cell : encased.short2ObjectEntrySet()) {
				final BlockState state = cell.getValue().state();
				if (LoggedFluidStorage.encasedEmission(state) > 0) consumer.accept(unpack(pos, cell.getShortKey()), state);
			}
		}
		if (fluids == null || !fluids.maybeHas(fluid -> LoggedFluidStorage.emission(fluid) > 0)) return;
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					final FluidState fluid = fluids.get(x, y, z);
					if (LoggedFluidStorage.emission(fluid) > 0) consumer.accept(pos.set(x, y, z), fluid.createLegacyBlock());
				}
			}
		}
	}

	/**
	 * @return the light the tile's embeds, encased block and logged fluid give off, at section-relative coordinates
	 */
	public static int getEmissionAt(LevelChunkSection section, int x, int y, int z) {
		final LoggedFluidSection fluids = LoggedFluidStorage.of(section);
		return Math.max(
			Math.max(
				LoggedFluidStorage.emission(fluids.frozenLib$getLoggedFluid(x, y, z)),
				LoggedFluidStorage.encasedEmission(fluids.frozenLib$getEncased(x, y, z))
			),
			CellPartStorage.emission(CellPartStorage.of(section).frozenLib$getParts(x, y, z))
		);
	}

	/**
	 * @return the light the contents of the tile at the world position give off, or 0 when its chunk isn't loaded for lighting
	 */
	public static int getEmissionAt(@Nullable LightChunk chunk, int x, int y, int z) {
		if (!(chunk instanceof ChunkAccess access)) return 0;

		final int index = access.getSectionIndex(y);
		if (index < 0 || index >= access.getSectionsCount()) return 0;

		return getEmissionAt(access.getSection(index), x & 15, y & 15, z & 15);
	}

	public static int getEmissionAt(LightChunkGetter chunks, int x, int y, int z) {
		return getEmissionAt(chunks.getChunkForLighting(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)), x, y, z);
	}

	// FIXME: what about the light state? what is a light state? what are we doing with it?
	public static BlockState lightState(LevelChunkSection section, int x, int y, int z, BlockState primary) {
		if (primary.isAir() || primary.isSolidRender() || !EmbedRulesImpl.mayHoldContent(primary)) return primary;

		final CellPartSection partSection = CellPartStorage.of(section);
		final LoggedFluidSection fluidSection = LoggedFluidStorage.of(section);
		if (partSection.frozenLib$getParts().isEmpty() && fluidSection.frozenLib$getEncased().isEmpty()) return primary;

		final List<Embed> parts = partSection.frozenLib$getParts(x, y, z);
		final BlockState encased = fluidSection.frozenLib$getEncased(x, y, z);
		if (parts.isEmpty() && encased == null) return primary;

		return CellPartRules.fillsCell(primary, encased, parts) ? CellPartRules.occluder() : primary;
	}

	/**
	 * Gives every light-emitting embed, encased block and logged fluid of the chunk to the consumer, at world positions.
	 */
	public static void forEachSource(ChunkAccess chunk, BiConsumer<BlockPos, BlockState> consumer) {
		final LevelChunkSection[] sections = chunk.getSections();
		final int minX = chunk.getPos().getMinBlockX();
		final int minZ = chunk.getPos().getMinBlockZ();
		final BlockPos.MutableBlockPos world = new BlockPos.MutableBlockPos();
		for (int index = 0; index < sections.length; index++) {
			final int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			forEach(sections[index], (local, state) -> consumer.accept(world.set(minX + local.getX(), minY + local.getY(), minZ + local.getZ()), state));
		}
	}

	private static BlockPos unpack(BlockPos.MutableBlockPos pos, short index) {
		return pos.set(index >>> 8 & 15, index & 15, index >>> 4 & 15);
	}
}
