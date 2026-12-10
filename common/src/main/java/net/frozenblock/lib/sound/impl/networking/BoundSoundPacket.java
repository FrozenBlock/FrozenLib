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
import net.frozenblock.lib.sound.api.bound.BoundSoundSettings;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record BoundSoundPacket(
	BoundSoundTarget target,
	Identifier key,
	Holder<SoundEvent> sound,
	SoundSource source,
	float volume,
	float pitch,
	long seed,
	BoundSoundSettings settings,
	long elapsedTicks
) implements CustomPacketPayload {
	public static final Type<BoundSoundPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("bound_sound"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BoundSoundPacket> STREAM_CODEC = StreamCodec.ofMember(BoundSoundPacket::write, BoundSoundPacket::new);

	private BoundSoundPacket(RegistryFriendlyByteBuf buf) {
		this(
			BoundSoundTarget.STREAM_CODEC.decode(buf),
			buf.readIdentifier(),
			SoundEvent.STREAM_CODEC.decode(buf),
			buf.readEnum(SoundSource.class),
			buf.readFloat(),
			buf.readFloat(),
			buf.readLong(),
			new BoundSoundSettings(
				buf.readBoolean(),
				buf.readVarInt(),
				buf.readEnum(BoundSoundSettings.LateJoin.class),
				buf.readIdentifier(),
				ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.decode(buf)
			),
			buf.readVarLong()
		);
	}

	private void write(RegistryFriendlyByteBuf buf) {
		BoundSoundTarget.STREAM_CODEC.encode(buf, this.target);
		buf.writeIdentifier(this.key);
		SoundEvent.STREAM_CODEC.encode(buf, this.sound);
		buf.writeEnum(this.source);
		buf.writeFloat(this.volume);
		buf.writeFloat(this.pitch);
		buf.writeLong(this.seed);
		buf.writeBoolean(this.settings.looping());
		buf.writeVarInt(this.settings.lengthTicks());
		buf.writeEnum(this.settings.lateJoin());
		buf.writeIdentifier(this.settings.keepWhile());
		ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.encode(buf, this.settings.nowPlaying());
		buf.writeVarLong(this.elapsedTicks);
	}

	@Override
	public Type<?> type() {
		return PACKET_TYPE;
	}
}
