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

import java.util.Objects;
import java.util.Optional;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.CellPartTarget;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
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
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public record CellPartTargetPacket(BlockPos pos, Optional<Embed> part) implements CustomPacketPayload {
	public static final Type<CellPartTargetPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("cell_part_target"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CellPartTargetPacket> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, CellPartTargetPacket::pos,
		ByteBufCodecs.optional(CellPartStorage.STREAM_CODEC), CellPartTargetPacket::part,
		CellPartTargetPacket::new
	);
	private static final double BROADCAST_DISTANCE = 32D;
	private static final double REACH_MARGIN = 1D;

	public static void handle(CellPartTargetPacket packet, ServerPlayer player) {
		final BlockPos pos = packet.pos();
		final ServerLevel level = player.level();
		if (!level.hasChunkAt(pos) || !player.isWithinBlockInteractionRange(pos, REACH_MARGIN)) return;

		final Embed part = packet.part().filter(target -> EmbeddedBlocksImpl.get(level, pos).contains(target)).orElse(null);
		final CellPartTarget target = (CellPartTarget) player.gameMode;
		if (Objects.equals(target.frozenLib$getTarget(pos), part)) return;
		target.frozenLib$setTarget(pos, part);
		if (target.frozenLib$mayBroadcast(level.getGameTime())) broadcast(player, pos, part);
	}

	public static void broadcast(ServerPlayer player, BlockPos pos, @Nullable Embed part) {
		final CellPartBreakingPacket breaking = new CellPartBreakingPacket(player.getId(), pos, Optional.ofNullable(part));
		final Vec3 center = Vec3.atCenterOf(pos);
		for (ServerPlayer other : player.level().players()) {
			if (other != player && other.distanceToSqr(center) < BROADCAST_DISTANCE * BROADCAST_DISTANCE) NetworkingHelper.sendToPlayer(other, breaking);
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}
}
