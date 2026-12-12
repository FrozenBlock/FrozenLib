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

package net.frozenblock.lib.embedding.api.overlay;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import com.mojang.serialization.codecs.PrimitiveCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.frozenblock.lib.block.api.BlockList;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.Util;

/**
 * A file in {@code assets/<namespace>/frozenlib/overlays/}: casts that paint the faces around a block, and textures that swap
 * the sprites of its own faces depending on its neighbors. Only the top pack's file for an id is read.
 */
public record BlockOverlayFile(BlockList blocks, BlockList connectsTo, List<Cast> casts, List<Texture> textures) {
	public static final Codec<BlockOverlayFile> CODEC = FormatCodecs.checked(RecordCodecBuilder.<BlockOverlayFile>create(instance -> instance.group(
		BlockList.CODEC.fieldOf("blocks").forGetter(BlockOverlayFile::blocks),
		BlockList.CODEC.optionalFieldOf("connects_to", BlockList.EMPTY).forGetter(BlockOverlayFile::connectsTo),
		Cast.CODEC.listOf().optionalFieldOf("casts", List.of()).forGetter(BlockOverlayFile::casts),
		Texture.CODEC.listOf().optionalFieldOf("textures", List.of()).forGetter(BlockOverlayFile::textures)
	).apply(instance, BlockOverlayFile::new)), BlockOverlayFile::check);

	public BlockOverlayFile {
		casts = List.copyOf(casts);
		textures = List.copyOf(textures);
	}

	public static BlockOverlayFile of(BlockList blocks) {
		return new BlockOverlayFile(blocks, BlockList.EMPTY, List.of(), List.of());
	}

	/**
	 * Blocks that continue these ones: edges toward them count as connected, and casts never paint them.
	 */
	public BlockOverlayFile connectsTo(BlockList blocks) {
		return new BlockOverlayFile(this.blocks, blocks, this.casts, this.textures);
	}

	/**
	 * Adds a cast. For each face, the first cast that matches paints it.
	 */
	public BlockOverlayFile cast(Cast cast) {
		return new BlockOverlayFile(this.blocks, this.connectsTo, Util.copyAndAdd(this.casts, cast), this.textures);
	}

	/**
	 * Adds a texture entry. For each quad, the first entry that matches swaps its texture.
	 */
	public BlockOverlayFile texture(Texture texture) {
		return new BlockOverlayFile(this.blocks, this.connectsTo, this.casts, Util.copyAndAdd(this.textures, texture));
	}

	private static DataResult<BlockOverlayFile> check(BlockOverlayFile file) {
		if (file.casts.isEmpty() && file.textures.isEmpty()) return DataResult.error(() -> "An overlay needs \"casts\" or \"textures\"");
		return DataResult.success(file);
	}

	public record Cast(
		List<Toward> toward,
		List<Face> faces,
		When when,
		boolean draws,
		Optional<Identifier> texture,
		Optional<Integer> depth,
		Optional<Tint> tint
	) {
		private static final List<Face> ALL_FACES = List.of(Face.TOP, Face.BOTTOM, Face.SIDE);
		private static final Codec<Cast> CODEC = FormatCodecs.checked(RecordCodecBuilder.<Cast>create(instance -> instance.group(
			Toward.CODEC.listOf().fieldOf("toward").forGetter(Cast::toward),
			Face.CODEC.listOf().optionalFieldOf("faces", ALL_FACES).forGetter(Cast::faces),
			When.CODEC.optionalFieldOf("when", When.ALWAYS).forGetter(Cast::when),
			Codec.BOOL.optionalFieldOf("cast", true).forGetter(Cast::draws),
			Identifier.CODEC.optionalFieldOf("texture").forGetter(Cast::texture),
			Codec.intRange(1, 16).optionalFieldOf("depth").forGetter(Cast::depth),
			Tint.CODEC.optionalFieldOf("tint").forGetter(Cast::tint)
		).apply(instance, Cast::new)), Cast::check);

		public Cast {
			toward = List.copyOf(toward);
			faces = List.copyOf(faces);
		}

		public static Cast toward(Toward... directions) {
			return new Cast(List.of(directions), ALL_FACES, When.ALWAYS, true, Optional.empty(), Optional.empty(), Optional.empty());
		}

		public Cast faces(Face... faces) {
			return new Cast(this.toward, List.of(faces), this.when, this.draws, this.texture, this.depth, this.tint);
		}

		/**
		 * The casting block's state must match.
		 */
		public Cast state(StatePropertiesPredicate.Builder state) {
			return this.with(this.when.withState(FormatCodecs.predicate(state)));
		}

		/**
		 * The block the casting block rests on must be one of these: the host it is embedded in, or the block below it.
		 */
		public Cast restsOn(BlockList blocks) {
			return this.with(this.when.withRestsOn(blocks));
		}

		public Cast onto(BlockList blocks) {
			return this.with(this.when.withOnto(blocks));
		}

		public Cast notOnto(BlockList blocks) {
			return this.with(this.when.withNotOnto(blocks));
		}

		/**
		 * Only faces drawn by these block models, or by models with them as a parent, are painted.
		 */
		public Cast ontoModels(Identifier... models) {
			return this.with(this.when.withOntoModels(List.of(models)));
		}

		public Cast notOntoModels(Identifier... models) {
			return this.with(this.when.withNotOntoModels(List.of(models)));
		}

		/**
		 * What must be beyond the edge at the block's height. Default {@link Across#OPEN}.
		 */
		public Cast across(Across across) {
			return this.with(this.when.withAcross(across));
		}

		public Cast edges(EdgeKind... edges) {
			return this.with(this.when.withEdges(List.of(edges)));
		}

		/**
		 * How deep the block's piece behind the edge must be, in pixels.
		 */
		public Cast width(int min, int max) {
			return this.with(this.when.withWidth(new Range(min, max)));
		}

		/**
		 * How onReachesTooFar the open space below the edge must reach, in pixels. 17 or more is more than a one-block step.
		 */
		public Cast drop(int min, int max) {
			return this.with(this.when.withDrop(new Range(min, max)));
		}

		public Cast dropAtLeast(int min) {
			return this.drop(min, Integer.MAX_VALUE);
		}

		/**
		 * The cast paints nothing where it matches, and later casts are not tried there.
		 */
		public Cast paintsNothing() {
			return new Cast(this.toward, this.faces, this.when, false, this.texture, this.depth, this.tint);
		}

		/**
		 * @param sprite a sprite in the block atlas
		 * @param depth how onReachesTooFar the cast reaches from the block, 1 to 16 pixels
		 */
		public Cast texture(Identifier sprite, int depth) {
			if (depth < 1 || depth > 16) throw new IllegalArgumentException("A cast's depth must be 1 to 16 pixels, not " + depth);
			return new Cast(this.toward, this.faces, this.when, this.draws, Optional.of(sprite), Optional.of(depth), this.tint);
		}

		public Cast tint(Tint tint) {
			return new Cast(this.toward, this.faces, this.when, this.draws, this.texture, this.depth, Optional.of(tint));
		}

		private Cast with(When when) {
			return new Cast(this.toward, this.faces, when, this.draws, this.texture, this.depth, this.tint);
		}

		private static DataResult<Cast> check(Cast cast) {
			if (cast.toward.isEmpty()) return DataResult.error(() -> "A cast needs at least one direction");
			if (cast.draws && (cast.texture.isEmpty() || cast.depth.isEmpty())) {
				return DataResult.error(() -> "A cast needs a texture and a depth unless it has \"cast\": false");
			}
			return DataResult.success(cast);
		}

		public record When(
			Optional<StatePropertiesPredicate> state,
			BlockList restsOn,
			BlockList onto,
			BlockList notOnto,
			List<Identifier> ontoModels,
			List<Identifier> notOntoModels,
			Across across,
			List<EdgeKind> edges,
			Range width,
			Range drop
		) {
			private static final List<EdgeKind> ALL_EDGES = List.of(EdgeKind.TILE, EdgeKind.INNER);
			public static final When ALWAYS = new When(
				Optional.empty(), BlockList.EMPTY, BlockList.EMPTY, BlockList.EMPTY, List.of(), List.of(), Across.OPEN, ALL_EDGES, Range.ANY, Range.ANY
			);
			private static final Codec<When> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				StatePropertiesPredicate.CODEC.optionalFieldOf("state").forGetter(When::state),
				BlockList.CODEC.optionalFieldOf("rests_on", BlockList.EMPTY).forGetter(When::restsOn),
				BlockList.CODEC.optionalFieldOf("onto", BlockList.EMPTY).forGetter(When::onto),
				BlockList.CODEC.optionalFieldOf("not_onto", BlockList.EMPTY).forGetter(When::notOnto),
				Identifier.CODEC.listOf().optionalFieldOf("onto_models", List.of()).forGetter(When::ontoModels),
				Identifier.CODEC.listOf().optionalFieldOf("not_onto_models", List.of()).forGetter(When::notOntoModels),
				Across.CODEC.optionalFieldOf("across", Across.OPEN).forGetter(When::across),
				EdgeKind.CODEC.listOf().optionalFieldOf("edges", ALL_EDGES).forGetter(When::edges),
				Range.CODEC.optionalFieldOf("width", Range.ANY).forGetter(When::width),
				Range.CODEC.optionalFieldOf("drop", Range.ANY).forGetter(When::drop)
			).apply(instance, When::new));

			public When {
				ontoModels = List.copyOf(ontoModels);
				notOntoModels = List.copyOf(notOntoModels);
				edges = List.copyOf(edges);
			}

			private When withState(Optional<StatePropertiesPredicate> state) {
				return new When(state, this.restsOn, this.onto, this.notOnto, this.ontoModels, this.notOntoModels, this.across, this.edges, this.width, this.drop);
			}

			private When withRestsOn(BlockList restsOn) {
				return new When(this.state, restsOn, this.onto, this.notOnto, this.ontoModels, this.notOntoModels, this.across, this.edges, this.width, this.drop);
			}

			private When withOnto(BlockList onto) {
				return new When(this.state, this.restsOn, onto, this.notOnto, this.ontoModels, this.notOntoModels, this.across, this.edges, this.width, this.drop);
			}

			private When withNotOnto(BlockList notOnto) {
				return new When(this.state, this.restsOn, this.onto, notOnto, this.ontoModels, this.notOntoModels, this.across, this.edges, this.width, this.drop);
			}

			private When withOntoModels(List<Identifier> ontoModels) {
				return new When(this.state, this.restsOn, this.onto, this.notOnto, ontoModels, this.notOntoModels, this.across, this.edges, this.width, this.drop);
			}

			private When withNotOntoModels(List<Identifier> notOntoModels) {
				return new When(this.state, this.restsOn, this.onto, this.notOnto, this.ontoModels, notOntoModels, this.across, this.edges, this.width, this.drop);
			}

			private When withAcross(Across across) {
				return new When(this.state, this.restsOn, this.onto, this.notOnto, this.ontoModels, this.notOntoModels, across, this.edges, this.width, this.drop);
			}

			private When withEdges(List<EdgeKind> edges) {
				return new When(this.state, this.restsOn, this.onto, this.notOnto, this.ontoModels, this.notOntoModels, this.across, edges, this.width, this.drop);
			}

			private When withWidth(Range width) {
				return new When(this.state, this.restsOn, this.onto, this.notOnto, this.ontoModels, this.notOntoModels, this.across, this.edges, width, this.drop);
			}

			private When withDrop(Range drop) {
				return new When(this.state, this.restsOn, this.onto, this.notOnto, this.ontoModels, this.notOntoModels, this.across, this.edges, this.width, drop);
			}
		}
	}

	public record Texture(
		List<TextureFace> faces,
		List<Identifier> replace,
		When when,
		Optional<TopEdge> topEdge,
		Optional<Identifier> texture,
		Optional<Tiles> tiles
	) {
		private static final List<TextureFace> ALL_FACES = List.of(TextureFace.TOP, TextureFace.BOTTOM, TextureFace.SIDE);
		private static final Codec<Texture> CODEC = FormatCodecs.checked(RecordCodecBuilder.<Texture>create(instance -> instance.group(
			TextureFace.CODEC.listOf().optionalFieldOf("faces", ALL_FACES).forGetter(Texture::faces),
			Identifier.CODEC.listOf().optionalFieldOf("replace", List.of()).forGetter(Texture::replace),
			When.CODEC.optionalFieldOf("when", When.ALWAYS).forGetter(Texture::when),
			TopEdge.CODEC.optionalFieldOf("top_edge").forGetter(Texture::topEdge),
			Identifier.CODEC.optionalFieldOf("texture").forGetter(Texture::texture),
			Tiles.CODEC.optionalFieldOf("tiles").forGetter(Texture::tiles)
		).apply(instance, Texture::new)), Texture::check);

		public Texture {
			faces = List.copyOf(faces);
			replace = List.copyOf(replace);
		}

		/**
		 * Swaps in this sprite, keeping each quad's UVs.
		 */
		public static Texture sprite(Identifier sprite) {
			return new Texture(ALL_FACES, List.of(), When.ALWAYS, Optional.empty(), Optional.of(sprite), Optional.empty());
		}

		/**
		 * Swaps in connected tiles. Each quarter of a face takes one of them from its two edges and the corner between them.
		 */
		public static Texture tiles(Identifier alone, Identifier joined, Identifier horizontal, Identifier vertical, Identifier corners) {
			final Tiles tiles = new Tiles(alone, joined, horizontal, vertical, corners);
			return new Texture(ALL_FACES, List.of(), When.ALWAYS, Optional.empty(), Optional.empty(), Optional.of(tiles));
		}

		public Texture faces(TextureFace... faces) {
			return new Texture(List.of(faces), this.replace, this.when, this.topEdge, this.texture, this.tiles);
		}

		/**
		 * Only quads drawn with these sprites change.
		 */
		public Texture replace(Identifier... sprites) {
			return new Texture(this.faces, List.of(sprites), this.when, this.topEdge, this.texture, this.tiles);
		}

		public Texture state(StatePropertiesPredicate.Builder state) {
			return new Texture(this.faces, this.replace, new When(FormatCodecs.predicate(state), this.when.neighbors), this.topEdge, this.texture, this.tiles);
		}

		/**
		 * The neighbor must be connected: one of the file's {@code connects_to}, or of its blocks when it has none.
		 */
		public Texture connected(Neighbor neighbor) {
			return this.test(neighbor, NeighborTest.CONNECTED);
		}

		public Texture open(Neighbor neighbor) {
			return this.test(neighbor, NeighborTest.OPEN);
		}

		public Texture neighbor(Neighbor neighbor, BlockList blocks) {
			if (blocks.isEmpty()) throw new IllegalArgumentException("A neighbor test needs blocks");
			return this.test(neighbor, new NeighborTest(NeighborTest.Expect.BLOCKS, blocks));
		}

		public Texture topEdge(float pixels) {
			return this.topEdge(pixels, pixels);
		}

		/**
		 * Only side quads whose top edge lies in this range, in pixels.
		 */
		public Texture topEdge(float min, float max) {
			final TopEdge edge = TopEdge.check(new TopEdge(min, max)).getOrThrow(IllegalArgumentException::new);
			return new Texture(this.faces, this.replace, this.when, Optional.of(edge), this.texture, this.tiles);
		}

		private Texture test(Neighbor neighbor, NeighborTest test) {
			final Map<Neighbor, NeighborTest> neighbors = new EnumMap<>(Neighbor.class);
			neighbors.putAll(this.when.neighbors);
			neighbors.put(neighbor, test);
			return new Texture(this.faces, this.replace, new When(this.when.state, neighbors), this.topEdge, this.texture, this.tiles);
		}

		private static DataResult<Texture> check(Texture texture) {
			if (texture.faces.isEmpty()) return DataResult.error(() -> "A texture entry needs at least one face");
			if (texture.texture.isPresent() == texture.tiles.isPresent()) {
				return DataResult.error(() -> "A texture entry needs exactly one of \"texture\" and \"tiles\"");
			}
			return DataResult.success(texture);
		}

		public record When(Optional<StatePropertiesPredicate> state, Map<Neighbor, NeighborTest> neighbors) {
			public static final When ALWAYS = new When(Optional.empty(), Map.of());
			private static final MapCodec<Map<Neighbor, NeighborTest>> NEIGHBORS = new MapCodec<>() {
				@Override
				public <T> Stream<T> keys(DynamicOps<T> ops) {
					return Arrays.stream(Neighbor.values()).map(neighbor -> ops.createString(neighbor.getSerializedName()));
				}

				@Override
				public <T> DataResult<Map<Neighbor, NeighborTest>> decode(DynamicOps<T> ops, MapLike<T> input) {
					final Map<Neighbor, NeighborTest> tests = new EnumMap<>(Neighbor.class);
					for (Neighbor neighbor : Neighbor.values()) {
						final T value = input.get(neighbor.getSerializedName());
						if (value == null) continue;

						final DataResult<NeighborTest> test = NeighborTest.CODEC.parse(ops, value);
						if (test.isError()) {
							return DataResult.error(() -> "Bad \"" + neighbor.getSerializedName() + "\": " + test.error().orElseThrow().message());
						}
						tests.put(neighbor, test.getOrThrow());
					}
					return DataResult.success(tests);
				}

				@Override
				public <T> RecordBuilder<T> encode(Map<Neighbor, NeighborTest> input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
					for (Neighbor neighbor : Neighbor.values()) {
						final NeighborTest test = input.get(neighbor);
						if (test != null) prefix.add(neighbor.getSerializedName(), test, NeighborTest.CODEC);
					}
					return prefix;
				}
			};
			private static final Codec<When> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				StatePropertiesPredicate.CODEC.optionalFieldOf("state").forGetter(When::state),
				NEIGHBORS.forGetter(When::neighbors)
			).apply(instance, When::new));

			public When {
				neighbors = Map.copyOf(neighbors);
			}
		}
	}

	public record NeighborTest(Expect expect, BlockList blocks) {
		public static final NeighborTest CONNECTED = new NeighborTest(Expect.CONNECTED, BlockList.EMPTY);
		public static final NeighborTest OPEN = new NeighborTest(Expect.OPEN, BlockList.EMPTY);
		private static final Codec<NeighborTest> WORD = Codec.STRING.xmap(
			word -> word.equals("connected") ? CONNECTED : OPEN,
			test -> test.expect == Expect.CONNECTED ? "connected" : "open"
		);
		private static final Codec<NeighborTest> ONE = ExtraCodecs.TAG_OR_ELEMENT_ID.xmap(
			entry -> new NeighborTest(Expect.BLOCKS, new BlockList(List.of(entry))),
			test -> test.blocks.entries().getFirst()
		);
		private static final Codec<NeighborTest> LIST = ExtraCodecs.TAG_OR_ELEMENT_ID.listOf().xmap(
			entries -> new NeighborTest(Expect.BLOCKS, new BlockList(entries)),
			test -> test.blocks.entries()
		);
		private static final Codec<NeighborTest> CODEC = FormatCodecs.byInput(
			input -> input.asString().result().map(word -> word.equals("connected") || word.equals("open") ? WORD : ONE).orElse(LIST),
			test -> test.expect != Expect.BLOCKS ? WORD : test.blocks.entries().size() == 1 ? ONE : LIST
		);

		public enum Expect {
			CONNECTED,
			OPEN,
			BLOCKS
		}
	}

	public record Range(int min, int max) {
		public static final Range ANY = new Range(Integer.MIN_VALUE, Integer.MAX_VALUE);
		private static final Codec<Range> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.optionalFieldOf("min", Integer.MIN_VALUE).forGetter(Range::min),
			Codec.INT.optionalFieldOf("max", Integer.MAX_VALUE).forGetter(Range::max)
		).apply(instance, Range::new));
	}

	public record Tint(Source source, int rgb) {
		public static final Tint GRASS = new Tint(Source.GRASS, 0);
		public static final Tint FOLIAGE = new Tint(Source.FOLIAGE, 0);
		public static final Tint DRY_FOLIAGE = new Tint(Source.DRY_FOLIAGE, 0);
		public static final Tint WATER = new Tint(Source.WATER, 0);
		private static final Codec<Tint> CODEC = Codec.STRING.comapFlatMap(Tint::read, Tint::write);

		/**
		 * @param rgb the color as {@code 0xRRGGBB}
		 */
		public static Tint rgb(int rgb) {
			return new Tint(Source.FIXED, rgb & 0xFFFFFF);
		}

		private static DataResult<Tint> read(String name) {
			for (Source source : Source.values()) {
				if (source != Source.FIXED && source.name().toLowerCase(Locale.ROOT).equals(name)) return DataResult.success(new Tint(source, 0));
			}
			if (name.length() == 7 && name.charAt(0) == '#') {
				try {
					return DataResult.success(rgb(Integer.parseInt(name.substring(1), 16)));
				} catch (NumberFormatException ignored) {}
			}
			return DataResult.error(() -> "Unknown tint \"" + name + "\", expected grass, foliage, dry_foliage, water or #rrggbb");
		}

		private String write() {
			return this.source == Source.FIXED ? String.format(Locale.ROOT, "#%06x", this.rgb) : this.source.name().toLowerCase(Locale.ROOT);
		}

		public enum Source {
			FIXED,
			GRASS,
			FOLIAGE,
			DRY_FOLIAGE,
			WATER
		}
	}

	public record Tiles(Identifier alone, Identifier joined, Identifier horizontal, Identifier vertical, Identifier corners) {
		private static final Codec<Tiles> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("alone").forGetter(Tiles::alone),
			Identifier.CODEC.fieldOf("joined").forGetter(Tiles::joined),
			Identifier.CODEC.fieldOf("horizontal").forGetter(Tiles::horizontal),
			Identifier.CODEC.fieldOf("vertical").forGetter(Tiles::vertical),
			Identifier.CODEC.fieldOf("corners").forGetter(Tiles::corners)
		).apply(instance, Tiles::new));
	}

	public record TopEdge(float min, float max) {
		private static final Codec<Float> PIXELS = new PrimitiveCodec<>() {
			@Override
			public <T> DataResult<Float> read(DynamicOps<T> ops, T input) {
				return ops.getNumberValue(input).map(Number::floatValue);
			}

			@Override
			public <T> T write(DynamicOps<T> ops, Float value) {
				return value == Math.rint(value) ? ops.createInt(value.intValue()) : ops.createFloat(value);
			}
		};
		private static final Codec<TopEdge> AT = PIXELS.xmap(at -> new TopEdge(at, at), TopEdge::min);
		private static final Codec<TopEdge> RANGE = FormatCodecs.checked(
			PIXELS.listOf(),
			range -> range.size() == 2
				? DataResult.success(new TopEdge(range.getFirst(), range.get(1)))
				: DataResult.error(() -> "top_edge needs a height in pixels or [min, max]"),
			edge -> List.of(edge.min, edge.max)
		);
		private static final Codec<TopEdge> CODEC = FormatCodecs.checked(
			FormatCodecs.byInput(input -> input.asNumber().isSuccess() ? AT : RANGE, edge -> edge.min == edge.max ? AT : RANGE),
			TopEdge::check
		);

		private static DataResult<TopEdge> check(TopEdge edge) {
			if (edge.min < 0F || edge.max > 16F || edge.min > edge.max) {
				return DataResult.error(() -> "top_edge must lie within 0 to 16 pixels, lowest first");
			}
			return DataResult.success(edge);
		}
	}

	public enum Toward implements StringRepresentable {
		DOWN("down"),
		UP("up"),
		NORTH("north"),
		SOUTH("south"),
		WEST("west"),
		EAST("east"),
		NORTH_WEST("north_west"),
		NORTH_EAST("north_east"),
		SOUTH_WEST("south_west"),
		SOUTH_EAST("south_east"),
		DOWN_NORTH("down_north"),
		DOWN_SOUTH("down_south"),
		DOWN_WEST("down_west"),
		DOWN_EAST("down_east"),
		DOWN_NORTH_WEST("down_north_west"),
		DOWN_NORTH_EAST("down_north_east"),
		DOWN_SOUTH_WEST("down_south_west"),
		DOWN_SOUTH_EAST("down_south_east"),
		UP_NORTH("up_north"),
		UP_SOUTH("up_south"),
		UP_WEST("up_west"),
		UP_EAST("up_east"),
		UP_NORTH_WEST("up_north_west"),
		UP_NORTH_EAST("up_north_east"),
		UP_SOUTH_WEST("up_south_west"),
		UP_SOUTH_EAST("up_south_east"),
		SIDES("sides"),
		CORNERS("corners"),
		DOWN_SIDES("down_sides"),
		DOWN_CORNERS("down_corners"),
		UP_SIDES("up_sides"),
		UP_CORNERS("up_corners"),
		ALL("all");

		private static final Codec<Toward> CODEC = StringRepresentable.fromEnum(Toward::values);
		private final String name;

		Toward(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum Face implements StringRepresentable {
		TOP("top"),
		BOTTOM("bottom"),
		SIDE("side");

		private static final Codec<Face> CODEC = StringRepresentable.fromEnum(Face::values);
		private final String name;

		Face(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum TextureFace implements StringRepresentable {
		TOP("top"),
		BOTTOM("bottom"),
		SIDE("side"),
		DOWN("down"),
		UP("up"),
		NORTH("north"),
		SOUTH("south"),
		WEST("west"),
		EAST("east");

		private static final Codec<TextureFace> CODEC = StringRepresentable.fromEnum(TextureFace::values);
		private final String name;

		TextureFace(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum Across implements StringRepresentable {
		OPEN("open"),
		SOLID("solid"),
		CONNECTED("connected"),
		ANY("any");

		private static final Codec<Across> CODEC = StringRepresentable.fromEnum(Across::values);
		private final String name;

		Across(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum EdgeKind implements StringRepresentable {
		TILE("tile"),
		/**
		 * The edge lies inside the tile, such as a stair's riser or a fence post's side.
		 */
		INNER("inner");

		private static final Codec<EdgeKind> CODEC = StringRepresentable.fromEnum(EdgeKind::values);
		private final String name;

		EdgeKind(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	/**
	 * The neighbors a texture entry can test: the 26 tiles around the block, the tile its face looks at, and the tiles beside
	 * the face as its texture is seen the right way up.
	 */
	public enum Neighbor implements StringRepresentable {
		DOWN("down"),
		UP("up"),
		NORTH("north"),
		SOUTH("south"),
		WEST("west"),
		EAST("east"),
		NORTH_WEST("north_west"),
		NORTH_EAST("north_east"),
		SOUTH_WEST("south_west"),
		SOUTH_EAST("south_east"),
		DOWN_NORTH("down_north"),
		DOWN_SOUTH("down_south"),
		DOWN_WEST("down_west"),
		DOWN_EAST("down_east"),
		DOWN_NORTH_WEST("down_north_west"),
		DOWN_NORTH_EAST("down_north_east"),
		DOWN_SOUTH_WEST("down_south_west"),
		DOWN_SOUTH_EAST("down_south_east"),
		UP_NORTH("up_north"),
		UP_SOUTH("up_south"),
		UP_WEST("up_west"),
		UP_EAST("up_east"),
		UP_NORTH_WEST("up_north_west"),
		UP_NORTH_EAST("up_north_east"),
		UP_SOUTH_WEST("up_south_west"),
		UP_SOUTH_EAST("up_south_east"),
		FRONT("front"),
		FACE_UP("face_up"),
		FACE_DOWN("face_down"),
		FACE_LEFT("face_left"),
		FACE_RIGHT("face_right"),
		FACE_UP_LEFT("face_up_left"),
		FACE_UP_RIGHT("face_up_right"),
		FACE_DOWN_LEFT("face_down_left"),
		FACE_DOWN_RIGHT("face_down_right");

		private final String name;

		Neighbor(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}
}
