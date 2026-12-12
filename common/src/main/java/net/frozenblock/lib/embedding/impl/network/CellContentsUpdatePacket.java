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

import it.unimi.dsi.fastutil.shorts.ShortSet;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public record CellContentsUpdatePacket(long sectionPos, List<Cell> cells) implements CustomPacketPayload {
	public static final Type<CellContentsUpdatePacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("cell_contents_update"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CellContentsUpdatePacket> STREAM_CODEC = StreamCodec.ofMember(
		CellContentsUpdatePacket::write,
		CellContentsUpdatePacket::create
	);

	public static CellContentsUpdatePacket of(SectionPos sectionPos, ShortSet changed, LevelChunkSection section) {
		final List<Cell> cells = new ArrayList<>(changed.size());
		for (short pos : changed) cells.add(cell(section, pos));
		return new CellContentsUpdatePacket(sectionPos.asLong(), cells);
	}

	public static CellContentsUpdatePacket of(Level level, BlockPos pos) {
		final LevelChunkSection section = level.getChunkAt(pos).getSection(level.getSectionIndex(pos.getY()));
		return new CellContentsUpdatePacket(SectionPos.of(pos).asLong(), List.of(cell(section, SectionPos.sectionRelativePos(pos))));
	}

	private static Cell cell(LevelChunkSection section, short pos) {
		final int x = SectionPos.sectionRelativeX(pos);
		final int y = SectionPos.sectionRelativeY(pos);
		final int z = SectionPos.sectionRelativeZ(pos);
		return new Cell(pos, CellPartStorage.of(section).frozenLib$getParts(x, y, z), LoggedFluidStorage.of(section).frozenLib$getEncasedCell(x, y, z));
	}

	public static CellContentsUpdatePacket create(RegistryFriendlyByteBuf buf) {
		final long sectionPos = buf.readLong();
		final int count = EmbedPacketBounds.read(buf, EmbedPacketBounds.TILES);
		final List<Cell> cells = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			final short pos = EmbedPacketBounds.readTile(buf);
			final List<Embed> parts = List.copyOf(CellPartStorage.LIST_STREAM_CODEC.decode(buf));
			final EncasedTile encased = buf.readBoolean() ? EncasedTile.STREAM_CODEC.decode(buf) : null;
			cells.add(new Cell(pos, parts, encased));
		}
		return new CellContentsUpdatePacket(sectionPos, cells);
	}

	public void write(RegistryFriendlyByteBuf buf) {
		buf.writeLong(this.sectionPos);
		buf.writeVarInt(this.cells.size());
		for (Cell cell : this.cells) {
			buf.writeShort(cell.pos());
			CellPartStorage.LIST_STREAM_CODEC.encode(buf, cell.parts());
			buf.writeBoolean(cell.encased() != null);
			if (cell.encased() != null) EncasedTile.STREAM_CODEC.encode(buf, cell.encased());
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}

	public record Cell(short pos, List<Embed> parts, @Nullable EncasedTile encased) {
		public @Nullable BlockState encasedState() {
			return this.encased == null ? null : this.encased.state();
		}
	}
}
