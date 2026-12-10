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

package net.frozenblock.lib.data.api;

import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/**
 * Blocks and block tags, written as a list of ids and {@code #tags}.
 */
public final class BlockList {
	public static final BlockList EMPTY = new BlockList(List.of());
	private final List<String> entries;

	private BlockList(List<String> entries) {
		this.entries = List.copyOf(entries);
	}

	public static BlockList of(Block... blocks) {
		final List<String> entries = new ArrayList<>(blocks.length);
		for (Block block : blocks) entries.add(id(block));
		return new BlockList(entries);
	}

	@SafeVarargs
	public static BlockList of(ResourceKey<Block>... blocks) {
		final List<String> entries = new ArrayList<>(blocks.length);
		for (ResourceKey<Block> block : blocks) entries.add(block.identifier().toString());
		return new BlockList(entries);
	}

	@SafeVarargs
	public static BlockList of(TagKey<Block>... tags) {
		final List<String> entries = new ArrayList<>(tags.length);
		for (TagKey<Block> tag : tags) entries.add("#" + tag.location());
		return new BlockList(entries);
	}

	public BlockList and(BlockList other) {
		if (other.entries.isEmpty()) return this;
		if (this.entries.isEmpty()) return other;
		final List<String> entries = new ArrayList<>(this.entries);
		entries.addAll(other.entries);
		return new BlockList(entries);
	}

	public boolean isEmpty() {
		return this.entries.isEmpty();
	}

	List<String> entries() {
		return this.entries;
	}

	JsonArray toJson() {
		return FrozenLibJsonProvidewr.strings(this.entries);
	}

	static String id(Block block) {
		return BuiltInRegistries.BLOCK.getResourceKey(block)
			.orElseThrow(() -> new IllegalArgumentException(block + " is not registered"))
			.identifier()
			.toString();
	}
}
