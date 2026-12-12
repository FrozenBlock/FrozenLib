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

package net.frozenblock.lib.embedding.impl.network;

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public record CellContentsChunkPacket(int chunkX, int chunkZ, List<Section> sections) implements CustomPacketPayload {
	public static final Type<CellContentsChunkPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("cell_contents_chunk"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CellContentsChunkPacket> STREAM_CODEC = StreamCodec.ofMember(
		CellContentsChunkPacket::write,
		CellContentsChunkPacket::create
	);

	public static @Nullable CellContentsChunkPacket of(LevelChunk chunk) {
		List<Section> sections = null;
		final LevelChunkSection[] chunkSections = chunk.getSections();
		for (int index = 0; index < chunkSections.length; index++) {
			final Short2ObjectMap<List<Embed>> parts = CellPartStorage.of(chunkSections[index]).frozenLib$getParts();
			final Short2ObjectMap<EncasedTile> encased = LoggedFluidStorage.of(chunkSections[index]).frozenLib$getEncased();
			if (parts.isEmpty() && encased.isEmpty()) continue;

			if (sections == null) sections = new ArrayList<>();
			sections.add(new Section(chunk.getSectionYFromSectionIndex(index), parts, encased));
		}

		if (sections == null) return null;

		final ChunkPos pos = chunk.getPos();
		return new CellContentsChunkPacket(pos.x(), pos.z(), sections);
	}

	public static CellContentsChunkPacket create(RegistryFriendlyByteBuf buf) {
		final int chunkX = buf.readInt();
		final int chunkZ = buf.readInt();
		final int count = EmbedPacketBounds.read(buf, EmbedPacketBounds.SECTIONS);
		final List<Section> sections = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			final int sectionY = buf.readVarInt();
			final int partCells = EmbedPacketBounds.read(buf, EmbedPacketBounds.TILES);
			final Short2ObjectMap<List<Embed>> parts = new Short2ObjectOpenHashMap<>(partCells);
			for (int j = 0; j < partCells; j++) {
				final short pos = EmbedPacketBounds.readTile(buf);
				parts.put(pos, List.copyOf(CellPartStorage.LIST_STREAM_CODEC.decode(buf)));
			}
			final int encasedCells = EmbedPacketBounds.read(buf, EmbedPacketBounds.TILES);
			final Short2ObjectMap<EncasedTile> encased = new Short2ObjectOpenHashMap<>(encasedCells);
			for (int j = 0; j < encasedCells; j++) {
				final short pos = EmbedPacketBounds.readTile(buf);
				encased.put(pos, EncasedTile.STREAM_CODEC.decode(buf));
			}
			sections.add(new Section(sectionY, parts, encased));
		}
		return new CellContentsChunkPacket(chunkX, chunkZ, sections);
	}

	public void write(RegistryFriendlyByteBuf buf) {
		buf.writeInt(this.chunkX);
		buf.writeInt(this.chunkZ);
		buf.writeVarInt(this.sections.size());
		for (Section section : this.sections) {
			buf.writeVarInt(section.y());
			buf.writeVarInt(section.parts().size());
			for (Short2ObjectMap.Entry<List<Embed>> entry : section.parts().short2ObjectEntrySet()) {
				buf.writeShort(entry.getShortKey());
				CellPartStorage.LIST_STREAM_CODEC.encode(buf, entry.getValue());
			}
			buf.writeVarInt(section.encased().size());
			for (Short2ObjectMap.Entry<EncasedTile> entry : section.encased().short2ObjectEntrySet()) {
				buf.writeShort(entry.getShortKey());
				EncasedTile.STREAM_CODEC.encode(buf, entry.getValue());
			}
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}

	public record Section(int y, Short2ObjectMap<List<Embed>> parts, Short2ObjectMap<EncasedTile> encased) {}
}
