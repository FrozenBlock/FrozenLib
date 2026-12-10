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

package net.frozenblock.lib.embedding.impl;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class CellPartStorage {
	public static final String KEY = FrozenLibConstants.string("parts");
	public static final double MAX_OFFSET = 2D;
	public static final int MAX_PARTS = 256;
	public static final Codec<Embed> CODEC = RecordCodecBuilder.<Embed>create(instance -> instance.group(
		BlockState.CODEC.fieldOf("state").forGetter(Embed::state),
		Vec3.CODEC.optionalFieldOf("offset", Vec3.ZERO).forGetter(Embed::offset),
		Codec.BOOL.optionalFieldOf("layer").forGetter(part -> Optional.of(part.layer()))
	).apply(
		instance,
		(state, offset, layer) -> layer.map(stored -> new Embed(state, offset, stored)).orElseGet(() -> new Embed(state, offset))
	)).validate(part -> valid(part) ? DataResult.success(part) : DataResult.error(() -> "Embed " + part + " can't be in a tile"));
	public static final Codec<List<Embed>> LIST_CODEC = CODEC.listOf(0, MAX_PARTS);
	private static final int LAYER = 1;
	private static final int MOVED = 2;
	private static final StreamCodec<RegistryFriendlyByteBuf, BlockState> STATE_STREAM_CODEC = Block.BLOCK_STATE_REGISTRY_STREAM_CODEC;
	public static final StreamCodec<RegistryFriendlyByteBuf, Embed> STREAM_CODEC = StreamCodec.of(
		(buf, part) -> {
			STATE_STREAM_CODEC.encode(buf, part.state());
			final boolean moved = !part.offset().equals(Vec3.ZERO);
			buf.writeByte((part.layer() ? LAYER : 0) | (moved ? MOVED : 0));
			if (moved) Vec3.STREAM_CODEC.encode(buf, part.offset());
		},
		buf -> {
			final BlockState state = STATE_STREAM_CODEC.decode(buf);
			final int flags = buf.readByte();
			final Vec3 offset = (flags & MOVED) != 0 ? Vec3.STREAM_CODEC.decode(buf) : Vec3.ZERO;
			final Embed part = new Embed(state, offset, (flags & LAYER) != 0);
			if (!valid(part)) throw new DecoderException("Embed " + part + " can't be in a tile");
			return part;
		}
	);
	public static final StreamCodec<RegistryFriendlyByteBuf, List<Embed>> LIST_STREAM_CODEC = STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PARTS));

	public static boolean valid(Embed part) {
		return !part.state().isAir() && validOffset(part.offset());
	}

	/**
	 * @return whether every component is finite and within {@link #MAX_OFFSET}
	 */
	public static boolean validOffset(Vec3 offset) {
		return Math.abs(offset.x) <= MAX_OFFSET && Math.abs(offset.y) <= MAX_OFFSET && Math.abs(offset.z) <= MAX_OFFSET;
	}

	public static CellPartSection of(LevelChunkSection section) {
		return (CellPartSection) section;
	}

	public static CellPartSection of(ChunkAccess chunk, int blockY) {
		return of(chunk.getSection(chunk.getSectionIndex(blockY)));
	}

	public static int emission(List<Embed> parts) {
		int emission = 0;
		for (Embed part : parts) emission = Math.max(emission, part.state().getLightEmission());
		return emission;
	}
}
