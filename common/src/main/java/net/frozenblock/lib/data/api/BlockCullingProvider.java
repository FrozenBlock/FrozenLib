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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * Writes block culling files to {@code assets/<namespace>/frozenlib/culling/}. Each file is one rule: the blocks in it merge
 * as a group or with their own kind, or keep their edges.
 */
public abstract class BlockCullingProvider extends FrozenLibJsonProvidewr<BlockCullingProvider.Rule> {

	protected BlockCullingProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, PackOutput.Target.RESOURCE_PACK, "frozenlib/culling", registries);
	}

	protected abstract void addRules(HolderLookup.Provider registries);

	protected final Rule rule(Identifier id) {
		return this.file(id, Rule.class, Rule::new);
	}

	@Override
	public String getName() {
		return "Block culling";
	}

	@Override
	final void generate(HolderLookup.Provider registries) {
		this.addRules(registries);
	}

	@Override
	final JsonElement write(Rule file) {
		return file.toJson();
	}

	public enum Merge {
		GROUP,
		SAME_BLOCK
	}

	public enum Edges {
		CULL,
		/**
		 * The blocks are culled only as vanilla culls them.
		 */
		KEEP
	}

	public static final class Rule {
		private BlockList blocks = BlockList.EMPTY;
		@Nullable
		private Merge merge;
		@Nullable
		private Edges edges;

		private Rule() {}

		public Rule blocks(BlockList blocks) {
			this.blocks = this.blocks.and(blocks);
			return this;
		}

		public Rule blocks(Block... blocks) {
			return this.blocks(BlockList.of(blocks));
		}

		public Rule blocks(ResourceKey<Block> block) {
			return this.blocks(BlockList.of(block));
		}

		public Rule blocks(TagKey<Block> tag) {
			return this.blocks(BlockList.of(tag));
		}

		public Rule merge(Merge merge) {
			this.merge = merge;
			return this;
		}

		public Rule edges(Edges edges) {
			this.edges = edges;
			return this;
		}

		private JsonObject toJson() {
			if (this.blocks.isEmpty()) throw new IllegalStateException("a culling file needs blocks");
			if (this.merge == null && this.edges == null) throw new IllegalStateException("a culling file needs a merge or edges");
			final JsonObject json = new JsonObject();
			json.add("blocks", this.blocks.toJson());
			if (this.merge != null) json.addProperty("merge", this.merge.name().toLowerCase(Locale.ROOT));
			if (this.edges != null) json.addProperty("edges", this.edges.name().toLowerCase(Locale.ROOT));
			return json;
		}
	}
}
