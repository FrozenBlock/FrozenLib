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

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import java.util.function.Supplier;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.CellPartSection;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.LoggedFluidStorage;
import net.frozenblock.lib.embedding.impl.networking.CellContentsChunkPacket;
import net.frozenblock.lib.embedding.impl.networking.CellContentsUpdatePacket;
import net.frozenblock.lib.embedding.impl.networking.CellPartEventPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedBlockEntityPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedBlockEventPacket;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class CellPartsClient {
	private static final Int2ObjectMap<Breaking> BREAKING = new Int2ObjectOpenHashMap<>();
	private static final Long2ObjectMap<Vec3> CRUMBLING_OVERLAY_OFFSETS = new Long2ObjectOpenHashMap<>();
	private static Vec3 particleOffset = Vec3.ZERO;
	@Nullable private static Embed particlePart;
	@Nullable private static BlockPos particlePos;

	public static void applyChunk(Minecraft minecraft, CellContentsChunkPacket packet) {
		final ClientLevel level = minecraft.level;
		if (level == null) return;

		final LevelChunk chunk = level.getChunkSource().getChunk(packet.chunkX(), packet.chunkZ(), ChunkStatus.FULL, false);
		if (chunk == null) return;

		for (CellContentsChunkPacket.Section section : packet.sections()) {
			final int index = chunk.getSectionIndexFromSectionY(section.y());
			if (index < 0 || index >= chunk.getSectionsCount()) continue;

			final LevelChunkSection chunkSection = chunk.getSection(index);
			CellPartStorage.of(chunkSection).frozenLib$setParts(section.parts());
			LoggedFluidStorage.of(chunkSection).frozenLib$setEncased(section.encased());
			level.setSectionDirtyWithNeighbors(packet.chunkX(), section.y(), packet.chunkZ());
			CellRendering.contentsChanged(SectionPos.of(packet.chunkX(), section.y(), packet.chunkZ()).origin());
		}
		EmbedBlockEntities.refresh(level, chunk);
	}

	public static void applyUpdate(Minecraft minecraft, CellContentsUpdatePacket packet) {
		final ClientLevel level = minecraft.level;
		if (level == null) return;

		final SectionPos sectionPos = SectionPos.of(packet.sectionPos());
		final LevelChunk chunk = level.getChunkSource().getChunk(sectionPos.x(), sectionPos.z(), ChunkStatus.FULL, false);
		if (chunk == null) return;

		final int index = chunk.getSectionIndexFromSectionY(sectionPos.y());
		if (index < 0 || index >= chunk.getSectionsCount()) return;

		final LevelChunkSection chunkSection = chunk.getSection(index);
		final CellPartSection parts = CellPartStorage.of(chunkSection);
		final LoggedFluidSection encased = LoggedFluidStorage.of(chunkSection);
		int minX = 15;
		int minY = 15;
		int minZ = 15;
		int maxX = 0;
		int maxY = 0;
		int maxZ = 0;
		for (CellContentsUpdatePacket.Cell cell : packet.cells()) {
			final int x = SectionPos.sectionRelativeX(cell.pos());
			final int y = SectionPos.sectionRelativeY(cell.pos());
			final int z = SectionPos.sectionRelativeZ(cell.pos());
			final BlockPos pos = sectionPos.relativeToBlockPos(cell.pos());
			final BlockState primary = chunkSection.getBlockState(x, y, z);
			final int light = light(primary, parts.frozenLib$getParts(x, y, z), encased.frozenLib$getEncased(x, y, z));
			parts.frozenLib$setParts(x, y, z, cell.parts());
			encased.frozenLib$setEncased(x, y, z, cell.encased());
			EmbedBlockEntities.update(level, pos, cell.parts(), Block.UPDATE_ALL);
			if (light != light(primary, cell.parts(), cell.encasedState())) level.getLightEngine().checkBlock(pos);
			CellRendering.contentsChanged(pos);
			minX = Math.min(minX, x);
			minY = Math.min(minY, y);
			minZ = Math.min(minZ, z);
			maxX = Math.max(maxX, x);
			maxY = Math.max(maxY, y);
			maxZ = Math.max(maxZ, z);
		}
		if (minX > maxX) return;
		level.setSectionRangeDirty(
			SectionPos.blockToSectionCoord(sectionPos.minBlockX() + minX - 1),
			SectionPos.blockToSectionCoord(sectionPos.minBlockY() + minY - 1),
			SectionPos.blockToSectionCoord(sectionPos.minBlockZ() + minZ - 1),
			SectionPos.blockToSectionCoord(sectionPos.minBlockX() + maxX + 1),
			SectionPos.blockToSectionCoord(sectionPos.minBlockY() + maxY + 1),
			SectionPos.blockToSectionCoord(sectionPos.minBlockZ() + maxZ + 1)
		);
	}

	private static int light(BlockState primary, List<Embed> parts, @Nullable BlockState encased) {
		final int emission = Math.max(CellPartStorage.emission(parts), LoggedFluidStorage.encasedEmission(encased));
		return CellPartRules.fillsCell(primary, encased, parts) ? emission | 16 : emission;
	}

	public static void setBreaking(int breaker, BlockPos pos, @Nullable Embed part) {
		if (part == null) {
			BREAKING.remove(breaker);
		} else {
			BREAKING.put(breaker, new Breaking(pos.immutable(), part));
		}
	}

	public static @Nullable Embed breakingPart(ClientLevel level, int breaker, BlockPos pos) {
		final Breaking breaking = BREAKING.get(breaker);
		if (breaking == null || !breaking.pos().equals(pos)) return null;

		return EmbeddedBlocksImpl.get(level, pos).contains(breaking.part()) ? breaking.part() : null;
	}

	public static @Nullable Embed localBreakingPart(ClientLevel level, BlockPos pos) {
		final Minecraft minecraft = Minecraft.getInstance();
		return minecraft.player == null ? null : breakingPart(level, minecraft.player.getId(), pos);
	}

	public static @Nullable Embed breakingPartAt(ClientLevel level, BlockPos pos) {
		final Embed local = localBreakingPart(level, pos);
		if (local != null) return local;

		for (Int2ObjectMap.Entry<Breaking> entry : BREAKING.int2ObjectEntrySet()) {
			final Embed part = breakingPart(level, entry.getIntKey(), pos);
			if (part != null) return part;
		}
		return null;
	}

	public static void clearCrumblingOverlayOffsets() {
		CRUMBLING_OVERLAY_OFFSETS.clear();
	}

	public static void addCrumblingOverlayOffsetAt(BlockPos pos, Vec3 offset) {
		CRUMBLING_OVERLAY_OFFSETS.put(pos.asLong(), offset);
	}

	public static Vec3 getCrumblingOverlayOffsetAt(BlockPos pos) {
		return CRUMBLING_OVERLAY_OFFSETS.getOrDefault(pos.asLong(), Vec3.ZERO);
	}

	public static @Nullable Embed partOf(ClientLevel level, BlockPos pos, BlockState state) {
		if (state.isAir() || level.getBlockState(pos) == state) return null;
		for (Embed part : EmbeddedBlocksImpl.get(level, pos)) if (part.state() == state) return part;
		return null;
	}

	public static void applyBlockEntities(Minecraft minecraft, EmbedBlockEntityPacket packet) {
		final ClientLevel level = minecraft.level;
		if (level != null) EmbedBlockEntities.apply(level, packet);
	}

	public static void blockEvent(Minecraft minecraft, EmbedBlockEventPacket packet) {
		final ClientLevel level = minecraft.level;
		if (level == null) return;

		final List<Embed> parts = EmbeddedBlocksImpl.get(level, packet.pos());
		final Embed part = parts.contains(packet.part()) ? packet.part() : EmbedBlockEntities.eventPart(level, packet.pos(), packet.part().state().getBlock());
		if (part != null) CellPartContext.call(level, packet.pos(), part, () -> part.state().triggerEvent(level, packet.pos(), packet.event(), packet.data()));
	}

	public static void partEvent(Minecraft minecraft, CellPartEventPacket packet) {
		final ClientLevel level = minecraft.level;
		if (level == null) return;

		asPart(level, packet.pos(), packet.part(), () -> {
			level.levelEvent(null, packet.event(), packet.pos(), packet.data());
			return null;
		});
	}

	public static void animateTickParts(ClientLevel level, BlockPos pos, RandomSource random) {
		for (Embed part : EmbeddedBlocksImpl.get(level, pos)) {
			if (part.state().getBlock() instanceof FallingBlock && CellPartRules.isResting(part)) continue;

			asPart(level, pos, part, () -> {
				part.state().getBlock().animateTick(part.state(), level, pos, random);
				return null;
			});
		}
	}

	public static <T> T asPart(Level level, BlockPos pos, Embed part, Supplier<T> action) {
		final Vec3 outer = particleOffset;
		final Embed outerPart = particlePart;
		final BlockPos outerPos = particlePos;
		particleOffset = part.offset().equals(Vec3.ZERO) ? Vec3.ZERO : part.offset();
		particlePart = part;
		particlePos = pos;
		try {
			return CellPartContext.call(level, pos, part, action);
		} finally {
			particleOffset = outer;
			particlePart = outerPart;
			particlePos = outerPos;
		}
	}

	public static @Nullable Embed shownPart(BlockPos pos) {
		return particlePart != null && pos.equals(particlePos) ? particlePart : null;
	}

	public static Vec3 particleOffset() {
		return particleOffset;
	}

	private record Breaking(BlockPos pos, Embed part) {}
}
