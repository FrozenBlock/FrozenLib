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

import java.util.List;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.impl.family.EmbedFamilyData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record EmbedFamiliesPacket(List<EmbedFamilyData.Source> sources) implements CustomPacketPayload {
	public static final Type<EmbedFamiliesPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("embed_families"));
	public static final StreamCodec<RegistryFriendlyByteBuf, EmbedFamiliesPacket> STREAM_CODEC = StreamCodec.composite(
		EmbedFamilyData.Source.STREAM_CODEC.apply(ByteBufCodecs.list()).cast(), EmbedFamiliesPacket::sources,
		EmbedFamiliesPacket::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}
}
