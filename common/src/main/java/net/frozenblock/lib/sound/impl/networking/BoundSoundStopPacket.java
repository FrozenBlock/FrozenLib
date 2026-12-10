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

package net.frozenblock.lib.sound.impl.networking;

import net.frozenblock.lib.FrozenLibConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record BoundSoundStopPacket(BoundSoundTarget target, Identifier key) implements CustomPacketPayload {
	public static final Type<BoundSoundStopPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("bound_sound_stop"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BoundSoundStopPacket> STREAM_CODEC = StreamCodec.composite(
		BoundSoundTarget.STREAM_CODEC, BoundSoundStopPacket::target,
		Identifier.STREAM_CODEC, BoundSoundStopPacket::key,
		BoundSoundStopPacket::new
	);

	@Override
	public Type<?> type() {
		return PACKET_TYPE;
	}
}
