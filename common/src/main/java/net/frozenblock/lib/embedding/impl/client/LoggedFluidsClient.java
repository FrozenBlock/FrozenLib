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

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.frozenblock.lib.embedding.impl.network.LoggedFluidsChunkPacket;
import net.frozenblock.lib.embedding.impl.network.LoggedFluidsUpdatePacket;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class LoggedFluidsClient {

	public static void applyChunk(Minecraft minecraft, LoggedFluidsChunkPacket packet) {
		final ClientLevel level = minecraft.level;
		if (level == null) return;

		final LevelChunk chunk = level.getChunkSource().getChunk(packet.chunkX(), packet.chunkZ(), ChunkStatus.FULL, false);
		if (chunk == null) return;

		for (LoggedFluidsChunkPacket.Section section : packet.sections()) {
			final int index = chunk.getSectionIndexFromSectionY(section.y());
			if (index < 0 || index >= chunk.getSectionsCount()) continue;

			final LoggedFluidSection logged = LoggedFluidStorage.of(chunk.getSection(index));
			logged.frozenLib$setLoggedFluids(section.fluids());
			logged.frozenLib$setSides(section.sides());
			level.setSectionDirtyWithNeighbors(packet.chunkX(), section.y(), packet.chunkZ());
			CellRendering.contentsChanged(SectionPos.of(packet.chunkX(), section.y(), packet.chunkZ()).origin());
		}
	}

	public static void applyUpdate(Minecraft minecraft, LoggedFluidsUpdatePacket packet) {
		final ClientLevel level = minecraft.level;
		if (level == null) return;

		final SectionPos sectionPos = SectionPos.of(packet.sectionPos());
		final LevelChunk chunk = level.getChunkSource().getChunk(sectionPos.x(), sectionPos.z(), ChunkStatus.FULL, false);
		if (chunk == null) return;

		final int index = chunk.getSectionIndexFromSectionY(sectionPos.y());
		if (index < 0 || index >= chunk.getSectionsCount()) return;

		final LoggedFluidSection section = LoggedFluidStorage.of(chunk.getSection(index));
		final short[] positions = packet.positions();
		final FluidState[] fluids = packet.fluids();
		for (int i = 0; i < positions.length; i++) {
			final short pos = positions[i];
			final int x = SectionPos.sectionRelativeX(pos);
			final int y = SectionPos.sectionRelativeY(pos);
			final int z = SectionPos.sectionRelativeZ(pos);
			final FluidState previous = section.frozenLib$setLoggedFluid(x, y, z, fluids[i]);
			section.frozenLib$setSides(x, y, z, packet.sides()[i]);
			if (LoggedFluidStorage.emission(previous) != LoggedFluidStorage.emission(fluids[i])) {
				final BlockPos blockPos = sectionPos.relativeToBlockPos(pos);
				level.getLightEngine().checkBlock(blockPos);
				CellRendering.contentsChanged(blockPos);
			}
		}

		level.setSectionDirtyWithNeighbors(sectionPos.x(), sectionPos.y(), sectionPos.z());
	}
}
