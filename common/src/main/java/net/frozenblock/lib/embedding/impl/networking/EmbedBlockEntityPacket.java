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

package net.frozenblock.lib.embedding.impl.networking;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record EmbedBlockEntityPacket(BlockPos pos, List<Entry> entries) implements CustomPacketPayload {
	public static final Type<EmbedBlockEntityPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("embed_block_entity"));
	public static final StreamCodec<RegistryFriendlyByteBuf, EmbedBlockEntityPacket> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, EmbedBlockEntityPacket::pos,
		Entry.STREAM_CODEC.apply(ByteBufCodecs.list(CellPartStorage.MAX_PARTS)), EmbedBlockEntityPacket::entries,
		EmbedBlockEntityPacket::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}

	public record Entry(Embed part, CompoundTag data) {
		public static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
			CellPartStorage.STREAM_CODEC, Entry::part,
			ByteBufCodecs.TRUSTED_COMPOUND_TAG, Entry::data,
			Entry::new
		);
	}
}
