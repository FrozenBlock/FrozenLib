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

package net.frozenblock.lib.embedding.api.culling;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.frozenblock.lib.block.api.BlockList;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.util.StringRepresentable;

/**
 * A file in {@code assets/<namespace>/frozenlib/culling/}: the blocks in it merge as a group or with their own kind, or keep
 * their edges. Every pack's files are read.
 */
public record BlockCullingFile(BlockList blocks, Optional<Merge> merge, Optional<Edges> edges) {
	public static final Codec<BlockCullingFile> CODEC = FormatCodecs.checked(RecordCodecBuilder.<BlockCullingFile>create(instance -> instance.group(
		BlockList.CODEC.fieldOf("blocks").forGetter(BlockCullingFile::blocks),
		Merge.CODEC.optionalFieldOf("merge").forGetter(BlockCullingFile::merge),
		Edges.CODEC.optionalFieldOf("edges").forGetter(BlockCullingFile::edges)
	).apply(instance, BlockCullingFile::new)), BlockCullingFile::check);

	public static BlockCullingFile of(BlockList blocks) {
		return new BlockCullingFile(blocks, Optional.empty(), Optional.empty());
	}

	public BlockCullingFile merge(Merge merge) {
		return new BlockCullingFile(this.blocks, Optional.of(merge), this.edges);
	}

	public BlockCullingFile edges(Edges edges) {
		return new BlockCullingFile(this.blocks, this.merge, Optional.of(edges));
	}

	private static DataResult<BlockCullingFile> check(BlockCullingFile file) {
		if (file.merge.isPresent() || file.edges.isPresent()) return DataResult.success(file);
		return DataResult.error(() -> "A culling file needs \"merge\" or \"edges\"");
	}

	public enum Merge implements StringRepresentable {
		GROUP("group"),
		SAME_BLOCK("same_block");

		private static final Codec<Merge> CODEC = StringRepresentable.fromEnum(Merge::values);
		private final String name;

		Merge(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum Edges implements StringRepresentable {
		CULL("cull"),
		/**
		 * The blocks are culled only as vanilla culls them.
		 */
		KEEP("keep");

		private static final Codec<Edges> CODEC = StringRepresentable.fromEnum(Edges::values);
		private final String name;

		Edges(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}
}
