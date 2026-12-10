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
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * Writes block overlay files to {@code assets/<namespace>/frozenlib/overlays/}: casts that paint the faces around a block, and
 * textures that swap the sprites of its own faces depending on its neighbors.
 */
public abstract class BlockOverlayProvider extends FrozenLibJsonProvidewr<BlockOverlayProvider.Overlay> {

	protected BlockOverlayProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, PackOutput.Target.RESOURCE_PACK, "frozenlib/overlays", registries);
	}

	protected abstract void addOverlays(HolderLookup.Provider registries);

	protected final Overlay overlay(Identifier id) {
		return this.file(id, Overlay.class, Overlay::new);
	}

	@Override
	public String getName() {
		return "Block overlays";
	}

	@Override
	final void generate(HolderLookup.Provider registries) {
		this.addOverlays(registries);
	}

	@Override
	final JsonElement write(Overlay file) {
		return file.toJson();
	}

	private static JsonObject range(int min, int max) {
		final JsonObject range = new JsonObject();
		if (min != Integer.MIN_VALUE) range.addProperty("min", min);
		if (max != Integer.MAX_VALUE) range.addProperty("max", max);
		return range;
	}

	private static JsonArray names(Set<? extends Enum<?>> values) {
		final JsonArray array = new JsonArray(values.size());
		for (Enum<?> value : values) array.add(name(value));
		return array;
	}

	private static String name(Enum<?> value) {
		return value.name().toLowerCase(Locale.ROOT);
	}

	public enum Toward {
		DOWN,
		UP,
		NORTH,
		SOUTH,
		WEST,
		EAST,
		NORTH_WEST,
		NORTH_EAST,
		SOUTH_WEST,
		SOUTH_EAST,
		DOWN_NORTH,
		DOWN_SOUTH,
		DOWN_WEST,
		DOWN_EAST,
		DOWN_NORTH_WEST,
		DOWN_NORTH_EAST,
		DOWN_SOUTH_WEST,
		DOWN_SOUTH_EAST,
		UP_NORTH,
		UP_SOUTH,
		UP_WEST,
		UP_EAST,
		UP_NORTH_WEST,
		UP_NORTH_EAST,
		UP_SOUTH_WEST,
		UP_SOUTH_EAST,
		SIDES,
		CORNERS,
		DOWN_SIDES,
		DOWN_CORNERS,
		UP_SIDES,
		UP_CORNERS,
		ALL
	}

	public enum Face {
		TOP,
		BOTTOM,
		SIDE
	}

	public enum TextureFace {
		TOP,
		BOTTOM,
		SIDE,
		NORTH,
		SOUTH,
		WEST,
		EAST
	}

	public enum Across {
		OPEN,
		SOLID,
		CONNECTED,
		ANY
	}

	public enum EdgeKind {
		TILE,
		/**
		 * The edge lies inside the tile, such as a stair's riser or a fence post's side.
		 */
		INNER
	}

	/**
	 * The neighbors a texture entry can test: the 26 tiles around the block, the tile its face looks at, and the tiles beside
	 * the face as its texture is seen the right way up.
	 */
	public enum Neighbor {
		DOWN,
		UP,
		NORTH,
		SOUTH,
		WEST,
		EAST,
		NORTH_WEST,
		NORTH_EAST,
		SOUTH_WEST,
		SOUTH_EAST,
		DOWN_NORTH,
		DOWN_SOUTH,
		DOWN_WEST,
		DOWN_EAST,
		DOWN_NORTH_WEST,
		DOWN_NORTH_EAST,
		DOWN_SOUTH_WEST,
		DOWN_SOUTH_EAST,
		UP_NORTH,
		UP_SOUTH,
		UP_WEST,
		UP_EAST,
		UP_NORTH_WEST,
		UP_NORTH_EAST,
		UP_SOUTH_WEST,
		UP_SOUTH_EAST,
		FRONT,
		FACE_UP,
		FACE_DOWN,
		FACE_LEFT,
		FACE_RIGHT,
		FACE_UP_LEFT,
		FACE_UP_RIGHT,
		FACE_DOWN_LEFT,
		FACE_DOWN_RIGHT
	}

	public static final class Tint {
		public static final Tint GRASS = new Tint("grass");
		public static final Tint FOLIAGE = new Tint("foliage");
		public static final Tint DRY_FOLIAGE = new Tint("dry_foliage");
		public static final Tint WATER = new Tint("water");
		private final String name;

		private Tint(String name) {
			this.name = name;
		}

		/**
		 * @param rgb the color as {@code 0xRRGGBB}
		 */
		public static Tint rgb(int rgb) {
			return new Tint(String.format(Locale.ROOT, "#%06x", rgb & 0xFFFFFF));
		}
	}

	public static final class Overlay {
		private final List<Cast> casts = new ArrayList<>();
		private final List<Texture> textures = new ArrayList<>();
		private BlockList blocks = BlockList.EMPTY;
		private BlockList connectsTo = BlockList.EMPTY;

		private Overlay() {}

		public Overlay blocks(BlockList blocks) {
			this.blocks = this.blocks.and(blocks);
			return this;
		}

		public Overlay blocks(Block... blocks) {
			return this.blocks(BlockList.of(blocks));
		}

		public Overlay blocks(ResourceKey<Block> block) {
			return this.blocks(BlockList.of(block));
		}

		public Overlay blocks(TagKey<Block> tag) {
			return this.blocks(BlockList.of(tag));
		}

		/**
		 * Blocks that continue these ones: edges toward them count as connected, and casts never paint them.
		 */
		public Overlay connectsTo(BlockList blocks) {
			this.connectsTo = this.connectsTo.and(blocks);
			return this;
		}

		/**
		 * Adds a cast. For each face, the first cast that matches paints it.
		 */
		public Overlay cast(Cast cast) {
			this.casts.add(cast);
			return this;
		}

		/**
		 * Adds a texture entry. For each quad, the first entry that matches swaps its texture.
		 */
		public Overlay texture(Texture texture) {
			this.textures.add(texture);
			return this;
		}

		private JsonObject toJson() {
			if (this.blocks.isEmpty()) throw new IllegalStateException("an overlay needs blocks");
			if (this.casts.isEmpty() && this.textures.isEmpty()) throw new IllegalStateException("an overlay needs casts or textures");
			final JsonObject json = new JsonObject();
			json.add("blocks", this.blocks.toJson());
			if (!this.connectsTo.isEmpty()) json.add("connects_to", this.connectsTo.toJson());
			if (!this.casts.isEmpty()) {
				final JsonArray casts = new JsonArray(this.casts.size());
				for (Cast cast : this.casts) casts.add(cast.toJson());
				json.add("casts", casts);
			}
			if (!this.textures.isEmpty()) {
				final JsonArray textures = new JsonArray(this.textures.size());
				for (Texture texture : this.textures) textures.add(texture.toJson());
				json.add("textures", textures);
			}
			return json;
		}
	}

	public static final class Cast {
		private final Set<Toward> toward = new LinkedHashSet<>();
		private final Set<Face> faces = new LinkedHashSet<>();
		private final Set<EdgeKind> edges = new LinkedHashSet<>();
		private final List<Identifier> ontoModels = new ArrayList<>();
		private final List<Identifier> notOntoModels = new ArrayList<>();
		@Nullable
		private StatePropertiesPredicate state;
		private BlockList restsOn = BlockList.EMPTY;
		private BlockList onto = BlockList.EMPTY;
		private BlockList notOnto = BlockList.EMPTY;
		@Nullable
		private Across across;
		private int widthMin = Integer.MIN_VALUE;
		private int widthMax = Integer.MAX_VALUE;
		private int dropMin = Integer.MIN_VALUE;
		private int dropMax = Integer.MAX_VALUE;
		private boolean paints = true;
		@Nullable
		private Identifier texture;
		private int depth;
		@Nullable
		private Tint tint;

		private Cast() {}

		public static Cast toward(Toward... directions) {
			final Cast cast = new Cast();
			Collections.addAll(cast.toward, directions);
			return cast;
		}

		public Cast faces(Face... faces) {
			Collections.addAll(this.faces, faces);
			return this;
		}

		/**
		 * The casting block's state must match.
		 */
		public Cast state(StatePropertiesPredicate.Builder state) {
			this.state = build(state);
			return this;
		}

		/**
		 * The block the casting block rests on must be one of these: the host it is embedded in, or the block below it.
		 */
		public Cast restsOn(BlockList blocks) {
			this.restsOn = this.restsOn.and(blocks);
			return this;
		}

		public Cast onto(BlockList blocks) {
			this.onto = this.onto.and(blocks);
			return this;
		}

		public Cast notOnto(BlockList blocks) {
			this.notOnto = this.notOnto.and(blocks);
			return this;
		}

		/**
		 * Only faces drawn by these block models, or by models with them as a parent, are painted.
		 */
		public Cast ontoModels(Identifier... models) {
			Collections.addAll(this.ontoModels, models);
			return this;
		}

		public Cast notOntoModels(Identifier... models) {
			Collections.addAll(this.notOntoModels, models);
			return this;
		}

		/**
		 * What must be beyond the edge at the block's height. Default {@link Across#OPEN}.
		 */
		public Cast across(Across across) {
			this.across = across;
			return this;
		}

		public Cast edges(EdgeKind... edges) {
			Collections.addAll(this.edges, edges);
			return this;
		}

		/**
		 * How deep the block's piece behind the edge must be, in pixels.
		 */
		public Cast width(int min, int max) {
			this.widthMin = min;
			this.widthMax = max;
			return this;
		}

		/**
		 * How far the open space below the edge must reach, in pixels. 17 or more is more than a one-block step.
		 */
		public Cast drop(int min, int max) {
			this.dropMin = min;
			this.dropMax = max;
			return this;
		}

		public Cast dropAtLeast(int min) {
			return this.drop(min, Integer.MAX_VALUE);
		}

		/**
		 * The cast paints nothing where it matches, and later casts are not tried there.
		 */
		public Cast paintsNothing() {
			this.paints = false;
			return this;
		}

		/**
		 * @param sprite a sprite in the block atlas
		 * @param depth how far the cast reaches from the block, 1 to 16 pixels
		 */
		public Cast texture(Identifier sprite, int depth) {
			if (depth < 1 || depth > 16) throw new IllegalArgumentException("A cast's depth must be 1 to 16 pixels, not " + depth);
			this.texture = sprite;
			this.depth = depth;
			return this;
		}

		public Cast tint(Tint tint) {
			this.tint = tint;
			return this;
		}

		private JsonObject toJson() {
			if (this.toward.isEmpty()) throw new IllegalStateException("a cast needs a direction");
			if (this.paints && this.texture == null) throw new IllegalStateException("a cast needs a texture unless it paints nothing");
			final JsonObject json = new JsonObject();
			json.add("toward", names(this.toward));
			if (!this.faces.isEmpty()) json.add("faces", names(this.faces));
			final JsonObject when = this.when();
			if (!when.isEmpty()) json.add("when", when);
			if (!this.paints) json.addProperty("cast", false);
			if (this.texture != null) {
				json.addProperty("texture", this.texture.toString());
				json.addProperty("depth", this.depth);
			}
			if (this.tint != null) json.addProperty("tint", this.tint.name);
			return json;
		}

		private JsonObject when() {
			final JsonObject when = new JsonObject();
			if (this.state != null) when.add("state", encode(this.state));
			if (!this.restsOn.isEmpty()) when.add("rests_on", this.restsOn.toJson());
			if (!this.onto.isEmpty()) when.add("onto", this.onto.toJson());
			if (!this.notOnto.isEmpty()) when.add("not_onto", this.notOnto.toJson());
			if (!this.ontoModels.isEmpty()) when.add("onto_models", ids(this.ontoModels));
			if (!this.notOntoModels.isEmpty()) when.add("not_onto_models", ids(this.notOntoModels));
			if (this.across != null) when.addProperty("across", name(this.across));
			if (!this.edges.isEmpty()) when.add("edges", names(this.edges));
			if (this.widthMin != Integer.MIN_VALUE || this.widthMax != Integer.MAX_VALUE) when.add("width", range(this.widthMin, this.widthMax));
			if (this.dropMin != Integer.MIN_VALUE || this.dropMax != Integer.MAX_VALUE) when.add("drop", range(this.dropMin, this.dropMax));
			return when;
		}
	}

	public static final class Texture {
		private final Set<TextureFace> faces = new LinkedHashSet<>();
		private final List<Identifier> replace = new ArrayList<>();
		private final Map<Neighbor, JsonElement> neighbors = new EnumMap<>(Neighbor.class);
		@Nullable
		private final Identifier texture;
		@Nullable
		private final JsonObject tiles;
		@Nullable
		private StatePropertiesPredicate state;
		private float topEdgeMin = Float.NaN;
		private float topEdgeMax = Float.NaN;

		private Texture(@Nullable Identifier texture, @Nullable JsonObject tiles) {
			this.texture = texture;
			this.tiles = tiles;
		}

		/**
		 * Swaps in this sprite, keeping each quad's UVs.
		 */
		public static Texture sprite(Identifier sprite) {
			return new Texture(sprite, null);
		}

		/**
		 * Swaps in connected tiles. Each quarter of a face takes one of them from its two edges and the corner between them.
		 */
		public static Texture tiles(Identifier alone, Identifier joined, Identifier horizontal, Identifier vertical, Identifier corners) {
			final JsonObject tiles = new JsonObject();
			tiles.addProperty("alone", alone.toString());
			tiles.addProperty("joined", joined.toString());
			tiles.addProperty("horizontal", horizontal.toString());
			tiles.addProperty("vertical", vertical.toString());
			tiles.addProperty("corners", corners.toString());
			return new Texture(null, tiles);
		}

		public Texture faces(TextureFace... faces) {
			Collections.addAll(this.faces, faces);
			return this;
		}

		/**
		 * Only quads drawn with these sprites change.
		 */
		public Texture replace(Identifier... sprites) {
			Collections.addAll(this.replace, sprites);
			return this;
		}

		public Texture state(StatePropertiesPredicate.Builder state) {
			this.state = build(state);
			return this;
		}

		/**
		 * The neighbor must be connected: one of the file's {@code connects_to}, or of its blocks when it has none.
		 */
		public Texture connected(Neighbor neighbor) {
			this.neighbors.put(neighbor, new JsonPrimitive("connected"));
			return this;
		}

		public Texture open(Neighbor neighbor) {
			this.neighbors.put(neighbor, new JsonPrimitive("open"));
			return this;
		}

		public Texture neighbor(Neighbor neighbor, BlockList blocks) {
			if (blocks.isEmpty()) throw new IllegalArgumentException("A neighbor test needs blocks");
			final List<String> entries = blocks.entries();
			this.neighbors.put(neighbor, entries.size() == 1 ? new JsonPrimitive(entries.getFirst()) : blocks.toJson());
			return this;
		}

		public Texture topEdge(float pixels) {
			return this.topEdge(pixels, pixels);
		}

		/**
		 * Only side quads whose top edge lies in this range, in pixels.
		 */
		public Texture topEdge(float min, float max) {
			if (min < 0F || max > 16F || min > max) throw new IllegalArgumentException("top_edge must lie within 0 to 16 pixels, lowest first");
			this.topEdgeMin = min;
			this.topEdgeMax = max;
			return this;
		}

		private JsonObject toJson() {
			final JsonObject json = new JsonObject();
			if (!this.faces.isEmpty()) json.add("faces", names(this.faces));
			if (!this.replace.isEmpty()) json.add("replace", ids(this.replace));
			if (this.state != null || !this.neighbors.isEmpty()) {
				final JsonObject when = new JsonObject();
				if (this.state != null) when.add("state", encode(this.state));
				this.neighbors.forEach((neighbor, value) -> when.add(name(neighbor), value));
				json.add("when", when);
			}
			if (!Float.isNaN(this.topEdgeMin)) {
				if (this.topEdgeMin == this.topEdgeMax) {
					json.add("top_edge", number(this.topEdgeMin));
				} else {
					final JsonArray range = new JsonArray(2);
					range.add(number(this.topEdgeMin));
					range.add(number(this.topEdgeMax));
					json.add("top_edge", range);
				}
			}
			if (this.texture != null) json.addProperty("texture", this.texture.toString());
			if (this.tiles != null) json.add("tiles", this.tiles.deepCopy());
			return json;
		}
	}
}
