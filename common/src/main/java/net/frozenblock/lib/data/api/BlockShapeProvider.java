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
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.frozenblock.lib.block.impl.shape.BlockShapeData;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * Writes block shape files to {@code data/<namespace>/frozenlib/block_shape/}.
 */
public abstract class BlockShapeProvider extends FrozenLibJsonProvidewr<BlockShapeProvider.ShapeFile> {

	protected BlockShapeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, PackOutput.Target.DATA_PACK, "frozenlib/block_shape", registries);
	}

	protected abstract void addShapes(HolderLookup.Provider registries);

	protected final ShapeFile file(Identifier id) {
		return this.file(id, ShapeFile.class, ShapeFile::new);
	}

	@Override
	public String getName() {
		return "Block shapes";
	}

	@Override
	final void generate(HolderLookup.Provider registries) {
		this.addShapes(registries);
	}

	@Override
	final JsonElement write(ShapeFile file) {
		return file.toJson();
	}

	@Override
	final List<String> check(Identifier id, JsonElement json) {
		final List<String> problems = new ArrayList<>();
		BlockShapeData.read(new BlockShapeData.RawFile(id, "datagen", json.toString()), false, problems);
		return problems;
	}

	public static final class ShapeFile {
		private final List<Case> cases = new ArrayList<>();
		private BlockList blocks = BlockList.EMPTY;
		@Nullable
		private ShapeSpec selection;
		@Nullable
		private ShapeSpec collision;
		@Nullable
		private ShapeSpec body;
		@Nullable
		private ShapeSpec surface;
		@Nullable
		private Boolean randomOffset;
		@Nullable
		private Boolean clientSelections;

		private ShapeFile() {}

		public ShapeFile blocks(BlockList blocks) {
			this.blocks = this.blocks.and(blocks);
			return this;
		}

		public ShapeFile blocks(Block... blocks) {
			return this.blocks(BlockList.of(blocks));
		}

		public ShapeFile blocks(ResourceKey<Block> block) {
			return this.blocks(BlockList.of(block));
		}

		public ShapeFile blocks(TagKey<Block> tag) {
			return this.blocks(BlockList.of(tag));
		}

		public ShapeFile selection(ShapeSpec selection) {
			this.selection = selection;
			return this;
		}

		public ShapeFile collision(ShapeSpec collision) {
			this.collision = collision;
			return this;
		}

		/**
		 * The space the blocks take up when embedded beside others, in place of their outline.
		 */
		public ShapeFile body(ShapeSpec body) {
			this.body = body;
			return this;
		}

		/**
		 * What things resting on the blocks sit on, in place of their own shapes.
		 */
		public ShapeFile surface(ShapeSpec surface) {
			this.surface = surface;
			return this;
		}

		public ShapeFile randomOffset(boolean randomOffset) {
			this.randomOffset = randomOffset;
			return this;
		}

		/**
		 * Whether resource packs' outline files may change what the blocks are aimed at by. With no blocks, this applies to
		 * every block.
		 */
		public ShapeFile clientSelections(boolean allowed) {
			this.clientSelections = allowed;
			return this;
		}

		public ShapeFile with(Case shapeCase) {
			this.cases.add(shapeCase);
			return this;
		}

		private JsonObject toJson() {
			final JsonObject json = new JsonObject();
			if (!this.blocks.isEmpty()) json.add("blocks", this.blocks.toJson());
			if (this.selection != null) json.add("selection", this.selection.toJson());
			if (this.collision != null) json.add("collision", this.collision.toJson());
			if (this.body != null) json.add("body", this.body.toJson());
			if (this.surface != null) json.add("surface", this.surface.toJson());
			if (this.randomOffset != null) json.addProperty("random_offset", this.randomOffset);
			if (this.clientSelections != null) json.addProperty("client_selections", this.clientSelections);
			if (!this.cases.isEmpty()) {
				final JsonArray cases = new JsonArray(this.cases.size());
				for (Case shapeCase : this.cases) cases.add(shapeCase.toJson());
				json.add("cases", cases);
			}
			return json;
		}
	}

	public static final class Case {
		@Nullable
		private final StatePropertiesPredicate when;
		@Nullable
		private ShapeSpec selection;
		@Nullable
		private ShapeSpec collision;
		@Nullable
		private ShapeSpec body;
		@Nullable
		private ShapeSpec surface;
		@Nullable
		private Boolean randomOffset;

		private Case(@Nullable StatePropertiesPredicate when) {
			this.when = when;
		}

		public static Case when(StatePropertiesPredicate.Builder state) {
			return new Case(build(state));
		}

		public static Case always() {
			return new Case(null);
		}

		public Case selection(ShapeSpec selection) {
			this.selection = selection;
			return this;
		}

		public Case collision(ShapeSpec collision) {
			this.collision = collision;
			return this;
		}

		public Case body(ShapeSpec body) {
			this.body = body;
			return this;
		}

		public Case surface(ShapeSpec surface) {
			this.surface = surface;
			return this;
		}

		public Case randomOffset(boolean randomOffset) {
			this.randomOffset = randomOffset;
			return this;
		}

		private JsonObject toJson() {
			final JsonObject json = new JsonObject();
			if (this.when != null) json.add("when", encode(this.when));
			if (this.selection != null) json.add("selection", this.selection.toJson());
			if (this.collision != null) json.add("collision", this.collision.toJson());
			if (this.body != null) json.add("body", this.body.toJson());
			if (this.surface != null) json.add("surface", this.surface.toJson());
			if (this.randomOffset != null) json.addProperty("random_offset", this.randomOffset);
			return json;
		}
	}
}
