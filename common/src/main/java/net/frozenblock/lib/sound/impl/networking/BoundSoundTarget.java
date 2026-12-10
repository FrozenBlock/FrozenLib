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

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public sealed interface BoundSoundTarget {
	StreamCodec<ByteBuf, BoundSoundTarget> STREAM_CODEC = StreamCodec.of(BoundSoundTarget::write, BoundSoundTarget::read);

	static BoundSoundTarget of(Entity entity) {
		return new OfEntity(entity.getId());
	}

	static BoundSoundTarget of(BlockPos pos) {
		return new OfBlock(pos.immutable());
	}

	private static void write(ByteBuf buf, BoundSoundTarget target) {
		switch (target) {
			case OfEntity(int id) -> {
				buf.writeBoolean(false);
				VarInt.write(buf, id);
			}
			case OfBlock(BlockPos pos) -> {
				buf.writeBoolean(true);
				BlockPos.STREAM_CODEC.encode(buf, pos);
			}
		}
	}

	private static BoundSoundTarget read(ByteBuf buf) {
		return buf.readBoolean() ? new OfBlock(BlockPos.STREAM_CODEC.decode(buf)) : new OfEntity(VarInt.read(buf));
	}

	record OfEntity(int id) implements BoundSoundTarget {}

	record OfBlock(BlockPos pos) implements BoundSoundTarget {}
}
