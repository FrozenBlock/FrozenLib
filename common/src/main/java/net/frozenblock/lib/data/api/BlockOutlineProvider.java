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
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.frozenblock.lib.block.impl.shape.BlockShapeData;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/**
 * Writes block outline files to {@code assets/<namespace>/frozenlib/block_outline/}.
 */
public abstract class BlockOutlineProvider extends FrozenLibJsonProvidewr<BlockOutlineProvider.OutlineFile> {
	private static final JsonPrimitive SAME = new JsonPrimitive("same");

	protected BlockOutlineProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, PackOutput.Target.RESOURCE_PACK, "frozenlib/block_outline", registries);
	}

	protected abstract void addOutlines(HolderLookup.Provider registries);

	protected final OutlineFile file(Identifier id) {
		return this.file(id, OutlineFile.class, OutlineFile::new);
	}

	@Override
	public String getName() {
		return "Block outlines";
	}

	@Override
	final void generate(HolderLookup.Provider registries) {
		this.addOutlines(registries);
	}

	@Override
	final JsonElement write(OutlineFile file) {
		return file.toJson();
	}

	@Override
	final List<String> check(Identifier id, JsonElement json) {
		final List<String> problems = new ArrayList<>();
		BlockShapeData.read(new BlockShapeData.RawFile(id, "datagen", json.toString()), true, problems);
		return problems;
	}

	public enum Turn {
		OPPOSITE,
		CLOCKWISE,
		COUNTERCLOCKWISE
	}

	/**
	 * With no shape, the outline is the block's selection.
	 */
	public static final class OutlineFile {
		private final List<Case> cases = new ArrayList<>();
		private final List<Connection> connections = new ArrayList<>();
		private BlockList blocks = BlockList.EMPTY;
		@Nullable
		private ShapeSpec shape;
		@Nullable
		private JsonElement selection;
		@Nullable
		private Boolean randomOffset;

		private OutlineFile() {}

		public OutlineFile blocks(BlockList blocks) {
			this.blocks = this.blocks.and(blocks);
			return this;
		}

		public OutlineFile blocks(Block... blocks) {
			return this.blocks(BlockList.of(blocks));
		}

		public OutlineFile blocks(ResourceKey<Block> block) {
			return this.blocks(BlockList.of(block));
		}

		public OutlineFile blocks(TagKey<Block> tag) {
			return this.blocks(BlockList.of(tag));
		}

		public OutlineFile shape(ShapeSpec shape) {
			this.shape = shape;
			return this;
		}

		/**
		 * The client aims at this shape, unless a data pack gives the block a selection.
		 */
		public OutlineFile selection(ShapeSpec selection) {
			this.selection = selection.toJson();
			return this;
		}

		/**
		 * The client aims at the outline this file draws for the block itself, unless a data pack gives the block a selection.
		 */
		public OutlineFile selectionSame() {
			this.selection = SAME;
			return this;
		}

		public OutlineFile randomOffset(boolean randomOffset) {
			this.randomOffset = randomOffset;
			return this;
		}

		public OutlineFile with(Case outlineCase) {
			this.cases.add(outlineCase);
			return this;
		}

		/**
		 * Joins the block's outline with its neighbor's in the connection's direction, when that neighbor's file connects back.
		 */
		public OutlineFile connect(Connection connection) {
			this.connections.add(connection);
			return this;
		}

		private JsonObject toJson() {
			final JsonObject json = new JsonObject();
			json.add("blocks", this.blocks.toJson());
			if (this.shape != null) json.add("shape", this.shape.toJson());
			if (this.selection != null) json.add("selection", this.selection.deepCopy());
			if (this.randomOffset != null) json.addProperty("random_offset", this.randomOffset);
			if (!this.cases.isEmpty()) {
				final JsonArray cases = new JsonArray(this.cases.size());
				for (Case outlineCase : this.cases) cases.add(outlineCase.toJson());
				json.add("cases", cases);
			}
			if (!this.connections.isEmpty()) {
				final JsonArray connections = new JsonArray(this.connections.size());
				for (Connection connection : this.connections) connections.add(connection.toJson());
				json.add("connect", connections);
			}
			return json;
		}
	}

	public static final class Case {
		@Nullable
		private final StatePropertiesPredicate when;
		@Nullable
		private ShapeSpec shape;
		@Nullable
		private JsonElement selection;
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

		public Case shape(ShapeSpec shape) {
			this.shape = shape;
			return this;
		}

		public Case selection(ShapeSpec selection) {
			this.selection = selection.toJson();
			return this;
		}

		public Case selectionSame() {
			this.selection = SAME;
			return this;
		}

		public Case randomOffset(boolean randomOffset) {
			this.randomOffset = randomOffset;
			return this;
		}

		private JsonObject toJson() {
			final JsonObject json = new JsonObject();
			if (this.when != null) json.add("when", encode(this.when));
			if (this.shape != null) json.add("shape", this.shape.toJson());
			if (this.selection != null) json.add("selection", this.selection.deepCopy());
			if (this.randomOffset != null) json.addProperty("random_offset", this.randomOffset);
			return json;
		}
	}

	public static final class Connection {
		@Nullable
		private final Direction direction;
		@Nullable
		private final String property;
		@Nullable
		private Turn turn;
		@Nullable
		private StatePropertiesPredicate when;

		private Connection(@Nullable Direction direction, @Nullable String property) {
			this.direction = direction;
			this.property = property;
		}

		public static Connection to(Direction direction) {
			return new Connection(direction, null);
		}

		public static Connection to(Property<Direction> property) {
			return new Connection(null, property.getName());
		}

		public Connection turned(Turn turn) {
			if (this.property == null) throw new IllegalStateException("Only connections read from a property turn");
			this.turn = turn;
			return this;
		}

		public Connection when(StatePropertiesPredicate.Builder state) {
			this.when = build(state);
			return this;
		}

		private JsonObject toJson() {
			final JsonObject json = new JsonObject();
			if (this.when != null) json.add("when", encode(this.when));
			if (this.direction != null) {
				json.addProperty("to", this.direction.getSerializedName());
			} else {
				final JsonObject to = new JsonObject();
				to.addProperty("property", this.property);
				if (this.turn != null) to.addProperty("turn", this.turn.name().toLowerCase(Locale.ROOT));
				json.add("to", to);
			}
			return json;
		}
	}
}
