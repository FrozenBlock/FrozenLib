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

import java.util.Optional;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record CellPartBreakingPacket(int breaker, BlockPos pos, Optional<Embed> part) implements CustomPacketPayload {
	public static final Type<CellPartBreakingPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("cell_part_breaking"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CellPartBreakingPacket> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, CellPartBreakingPacket::breaker,
		BlockPos.STREAM_CODEC, CellPartBreakingPacket::pos,
		ByteBufCodecs.optional(CellPartStorage.STREAM_CODEC), CellPartBreakingPacket::part,
		CellPartBreakingPacket::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}
}
