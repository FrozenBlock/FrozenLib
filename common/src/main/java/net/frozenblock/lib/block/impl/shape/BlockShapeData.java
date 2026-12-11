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

package net.frozenblock.lib.block.impl.shape;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class BlockShapeData {

	@Nullable
	public static <T> T read(RawFile raw, Codec<T> codec, List<String> problems) {
		final JsonElement json;
		try {
			json = JsonParser.parseString(raw.text());
		} catch (JsonParseException exception) {
			problems.add(raw.where() + ": not valid JSON: " + exception.getMessage());
			return null;
		}

		final DataResult<T> file = codec.parse(JsonOps.INSTANCE, json);
		file.ifError(error -> problems.add(raw.where() + ": " + error.message()));
		return file.result().orElse(null);
	}

	public record RawFile(Identifier id, String pack, String text) {
		public static final StreamCodec<ByteBuf, RawFile> STREAM_CODEC = StreamCodec.composite(
			Identifier.STREAM_CODEC, RawFile::id,
			ByteBufCodecs.STRING_UTF8, RawFile::pack,
			ByteBufCodecs.stringUtf8(1 << 20), RawFile::text,
			RawFile::new
		);

		public String where() {
			return this.id + " (" + this.pack + ")";
		}
	}
}
