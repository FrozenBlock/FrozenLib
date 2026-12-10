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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public record CellPartEventPacket(int event, BlockPos pos, int data, Embed part) implements CustomPacketPayload {
	public static final Type<CellPartEventPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("cell_part_event"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CellPartEventPacket> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, CellPartEventPacket::event,
		BlockPos.STREAM_CODEC, CellPartEventPacket::pos,
		ByteBufCodecs.INT, CellPartEventPacket::data,
		CellPartStorage.STREAM_CODEC, CellPartEventPacket::part,
		CellPartEventPacket::new
	);
	private static final double DISTANCE = 64D;

	public static void broadcast(ServerLevel level, @Nullable Player except, int event, BlockPos pos, int data, Embed part) {
		final CellPartEventPacket packet = new CellPartEventPacket(event, pos.immutable(), data, part);
		final Vec3 center = Vec3.atCenterOf(pos);
		for (ServerPlayer player : level.players()) {
			if (player != except && player.distanceToSqr(center) < DISTANCE * DISTANCE) NetworkingHelper.sendToPlayer(player, packet);
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}
}
