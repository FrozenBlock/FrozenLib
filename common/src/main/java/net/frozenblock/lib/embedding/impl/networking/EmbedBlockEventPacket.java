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

import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record EmbedBlockEventPacket(BlockPos pos, Embed part, int event, int data) implements CustomPacketPayload {
	public static final Type<EmbedBlockEventPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("embed_block_event"));
	public static final StreamCodec<RegistryFriendlyByteBuf, EmbedBlockEventPacket> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, EmbedBlockEventPacket::pos,
		CellPartStorage.STREAM_CODEC, EmbedBlockEventPacket::part,
		ByteBufCodecs.VAR_INT, EmbedBlockEventPacket::event,
		ByteBufCodecs.VAR_INT, EmbedBlockEventPacket::data,
		EmbedBlockEventPacket::new
	);
	private static final double DISTANCE = 64D;

	public static void broadcast(ServerLevel level, BlockPos pos, Embed part, int event, int data) {
		final EmbedBlockEventPacket packet = new EmbedBlockEventPacket(pos.immutable(), part, event, data);
		final Vec3 center = Vec3.atCenterOf(pos);
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(center) < DISTANCE * DISTANCE) NetworkingHelper.sendToPlayer(player, packet);
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}
}
