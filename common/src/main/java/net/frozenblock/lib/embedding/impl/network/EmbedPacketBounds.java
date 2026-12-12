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

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import lombok.experimental.UtilityClass;
import net.minecraft.network.VarInt;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class EmbedPacketBounds {
	public static final int SECTIONS = 1024;
	public static final int TILES = 4096;

	public static int read(ByteBuf buf, int max) {
		final int count = VarInt.read(buf);
		if (count < 0 || count > max || count > buf.readableBytes()) {
			throw new DecoderException("A count of " + count + " does not fit: at most " + max + " and " + buf.readableBytes() + " bytes left");
		}
		return count;
	}

	public static short readTile(ByteBuf buf) {
		final short tile = buf.readShort();
		if (tile < 0 || tile >= TILES) throw new DecoderException("Tile " + tile + " is outside its section");
		return tile;
	}
}
