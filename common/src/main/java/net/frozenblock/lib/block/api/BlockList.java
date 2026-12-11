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

package net.frozenblock.lib.block.api;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Block;

/**
 * Defines a list of {@link Block}s.
 * <p>
 * Can be written as either an {@link net.minecraft.resources.Identifier Identifier}, a {@link TagKey}, or a {@link List} of both.
 */
public record BlockList(List<ExtraCodecs.TagOrElementLocation> entries) {
	public static final BlockList EMPTY = new BlockList(List.of());
	public static final Codec<BlockList> CODEC = ExtraCodecs.compactListCodec(
		ExtraCodecs.TAG_OR_ELEMENT_ID,
		ExtraCodecs.TAG_OR_ELEMENT_ID.listOf(1, Integer.MAX_VALUE)
	).xmap(BlockList::new, BlockList::entries);

	public BlockList {
		entries = List.copyOf(entries);
	}

	public static BlockList of(Block... blocks) {
		final List<ExtraCodecs.TagOrElementLocation> entries = new ArrayList<>(blocks.length);
		for (Block block : blocks) {
			final ResourceKey<Block> key = BuiltInRegistries.BLOCK.getResourceKey(block)
				.orElseThrow(() -> new IllegalArgumentException(block + " is not registered"));
			entries.add(new ExtraCodecs.TagOrElementLocation(key.identifier(), false));
		}

		return new BlockList(entries);
	}

	@SafeVarargs
	public static BlockList of(ResourceKey<Block>... blocks) {
		final List<ExtraCodecs.TagOrElementLocation> entries = new ArrayList<>(blocks.length);
		for (ResourceKey<Block> block : blocks) entries.add(new ExtraCodecs.TagOrElementLocation(block.identifier(), false));
		return new BlockList(entries);
	}

	@SafeVarargs
	public static BlockList of(TagKey<Block>... tags) {
		final List<ExtraCodecs.TagOrElementLocation> entries = new ArrayList<>(tags.length);
		for (TagKey<Block> tag : tags) entries.add(new ExtraCodecs.TagOrElementLocation(tag.location(), true));
		return new BlockList(entries);
	}

	public BlockList and(BlockList other) {
		if (other.entries.isEmpty()) return this;
		if (this.entries.isEmpty()) return other;

		final List<ExtraCodecs.TagOrElementLocation> entries = new ArrayList<>(this.entries);
		entries.addAll(other.entries);
		return new BlockList(entries);
	}

	public boolean isEmpty() {
		return this.entries.isEmpty();
	}
}
