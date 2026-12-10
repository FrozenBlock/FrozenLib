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

package net.frozenblock.lib.embedding.impl.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.Transparency;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.event.api.events.CommonLifecycleEvents;
import net.frozenblock.lib.event.api.events.client.ClientLevelEvents;
import net.frozenblock.lib.platform.ModLoader;
import net.frozenblock.lib.platform.api.resource.FrozenLibResourceLoader;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class BlockOverlays {
	public static final int TOP = 1;
	public static final int BOTTOM = 2;
	public static final int SIDE = 4;
	public static final int TILE = 1;
	public static final int INNER = 2;
	private static final int TINT_MARK = 0x40000000;
	private static final int TINT_FIXED = 0x08000000;
	private static final int ALL_SIDES = 0b111111;
	private static final int[][] RIGHT = {{1, 0, 0}, {1, 0, 0}, {-1, 0, 0}, {1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
	private static final int[][] UP = {{0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, 1, 0}, {0, 1, 0}, {0, 1, 0}};
	private static final Map<String, int[]> NEIGHBORS = neighbors();
	private static final FileToIdConverter OVERLAYS_LISTER = FileToIdConverter.json(FrozenLibConstants.MOD_ID + "/overlays");
	private static final Codec<List<ExtraCodecs.TagOrElementLocation>> BLOCKS = ExtraCodecs.TAG_OR_ELEMENT_ID.listOf();
	private static final Codec<BlockSet> BLOCK_SET = BLOCKS.xmap(BlockSet::new, BlockSet::entries);
	private static final Codec<Integer> DIRECTIONS = Codec.STRING.listOf().comapFlatMap(BlockOverlays::directions, mask -> List.of());
	private static final Codec<Integer> FACES = Codec.STRING.listOf().comapFlatMap(BlockOverlays::faces, mask -> List.of());
	private static final Codec<Integer> SIDES = Codec.STRING.listOf().comapFlatMap(BlockOverlays::sides, mask -> List.of());
	private static final Codec<Integer> EDGES = Codec.STRING.listOf().comapFlatMap(BlockOverlays::edges, mask -> List.of());
	private static final Codec<Across> ACROSS = Codec.STRING.comapFlatMap(Across::parse, across -> across.name().toLowerCase(Locale.ROOT));
	private static final Codec<Tint> TINT = Codec.STRING.comapFlatMap(Tint::parse, Tint::name);
	private static final Codec<Range> RANGE = RecordCodecBuilder.create(instance -> instance.group(
		Codec.INT.optionalFieldOf("min", Integer.MIN_VALUE).forGetter(Range::min),
		Codec.INT.optionalFieldOf("max", Integer.MAX_VALUE).forGetter(Range::max)
	).apply(instance, Range::new));
	private static final Codec<When> WHEN = RecordCodecBuilder.create(instance -> instance.group(
		StatePropertiesPredicate.CODEC.optionalFieldOf("state").forGetter(When::state),
		BLOCK_SET.optionalFieldOf("rests_on", BlockSet.EMPTY).forGetter(When::restsOn),
		BLOCK_SET.optionalFieldOf("onto", BlockSet.EMPTY).forGetter(When::onto),
		BLOCK_SET.optionalFieldOf("not_onto", BlockSet.EMPTY).forGetter(When::notOnto),
		Identifier.CODEC.listOf().optionalFieldOf("onto_models", List.of()).forGetter(When::ontoModels),
		Identifier.CODEC.listOf().optionalFieldOf("not_onto_models", List.of()).forGetter(When::notOntoModels),
		ACROSS.optionalFieldOf("across", Across.OPEN).forGetter(When::across),
		EDGES.optionalFieldOf("edges", TILE | INNER).forGetter(When::edges),
		RANGE.optionalFieldOf("width", Range.ANY).forGetter(When::width),
		RANGE.optionalFieldOf("drop", Range.ANY).forGetter(When::drop)
	).apply(instance, When::new));
	private static final Codec<CastData> CAST = RecordCodecBuilder.<CastData>create(instance -> instance.group(
		DIRECTIONS.fieldOf("toward").forGetter(CastData::toward),
		FACES.optionalFieldOf("faces", TOP | BOTTOM | SIDE).forGetter(CastData::faces),
		WHEN.optionalFieldOf("when", When.ALWAYS).forGetter(CastData::when),
		Codec.BOOL.optionalFieldOf("cast", true).forGetter(CastData::cast),
		Identifier.CODEC.optionalFieldOf("texture").forGetter(CastData::texture),
		Codec.intRange(1, 16).optionalFieldOf("depth").forGetter(CastData::depth),
		TINT.optionalFieldOf("tint").forGetter(CastData::tint)
	).apply(instance, CastData::new))
		.validate(cast -> !cast.cast() || cast.texture().isPresent() && cast.depth().isPresent()
			? DataResult.success(cast)
			: DataResult.error(() -> "A cast needs a texture and a depth unless it has \"cast\": false")
	);
	private static final Codec<Tiles> TILES = RecordCodecBuilder.create(instance -> instance.group(
		Identifier.CODEC.fieldOf("alone").forGetter(Tiles::alone),
		Identifier.CODEC.fieldOf("joined").forGetter(Tiles::joined),
		Identifier.CODEC.fieldOf("horizontal").forGetter(Tiles::horizontal),
		Identifier.CODEC.fieldOf("vertical").forGetter(Tiles::vertical),
		Identifier.CODEC.fieldOf("corners").forGetter(Tiles::corners)
	).apply(instance, Tiles::new));
	private static final Codec<float[]> TOP_EDGE = Codec.either(Codec.FLOAT, Codec.FLOAT.listOf())
		.comapFlatMap(BlockOverlays::topEdge, edge -> Either.right(List.of(edge[0] * 16F, edge[1] * 16F)));
	private static final Codec<TextureWhen> TEXTURE_WHEN = Codec.unboundedMap(Codec.STRING, Codec.PASSTHROUGH).comapFlatMap(TextureWhen::parse, when -> Map.of());
	private static final Codec<TextureData> TEXTURE = RecordCodecBuilder.<TextureData>create(instance -> instance.group(
		SIDES.optionalFieldOf("faces", ALL_SIDES).forGetter(TextureData::faces),
		Identifier.CODEC.listOf().optionalFieldOf("replace", List.of()).forGetter(TextureData::replace),
		TEXTURE_WHEN.optionalFieldOf("when", TextureWhen.ALWAYS).forGetter(TextureData::when),
		TOP_EDGE.optionalFieldOf("top_edge").forGetter(TextureData::topEdge),
		Identifier.CODEC.optionalFieldOf("texture").forGetter(TextureData::texture),
		TILES.optionalFieldOf("tiles").forGetter(TextureData::tiles)
	).apply(instance, TextureData::new))
		.validate(texture -> texture.texture().isPresent() != texture.tiles().isPresent()
			? DataResult.success(texture)
			: DataResult.error(() -> "A texture entry needs exactly one of \"texture\" and \"tiles\"")
		);
	private static final Codec<Definition> DEFINITION = RecordCodecBuilder.<Definition>create(instance -> instance.group(
		BLOCK_SET.fieldOf("blocks").forGetter(Definition::blocks),
		BLOCK_SET.optionalFieldOf("connects_to", BlockSet.EMPTY).forGetter(Definition::connectsTo),
		CAST.listOf().optionalFieldOf("casts", List.of()).forGetter(Definition::casts),
		TEXTURE.listOf().optionalFieldOf("textures", List.of()).forGetter(Definition::textures)
	).apply(instance, Definition::new))
		.validate(
			definition -> definition.casts().isEmpty() && definition.textures().isEmpty()
				? DataResult.error(() -> "An overlay needs \"casts\" or \"textures\"")
				: DataResult.success(definition)
		);
	private static final AtomicInteger GENERATION = new AtomicInteger();
	private static final Map<BlockState, Set<Identifier>> STATE_MODELS = new ConcurrentHashMap<>();
	private static final BlockTintSource[] TINTS = {null, BlockTintSources.grass(), BlockTintSources.foliage(), BlockTintSources.dryFoliage(), BlockTintSources.water()};
	private static volatile List<Overlay> loaded = List.of();
	private static volatile int reach;
	private static volatile boolean textured;
	private static volatile Map<Identifier, TextureAtlasSprite> sprites = Map.of();

	public static void init() {
		FrozenLibResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(FrozenLibConstants.id("block_overlays"), new Listener());
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
			if (client) GENERATION.incrementAndGet();
		});
		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> GENERATION.incrementAndGet());
	}

	public static boolean active() {
		return reach != 0;
	}

	public static boolean retexturing() {
		return textured;
	}

	public static Codec<BlockSet> blockSets() {
		return BLOCK_SET;
	}

	public static int generation() {
		return GENERATION.get();
	}

	public static void invalidate() {
		GENERATION.incrementAndGet();
	}

	/**
	 * @return the source tiles, relative to a drawn tile, whose overlays can reach it, as bits of {@link #index(int, int, int)}
	 */
	public static int reach() {
		return reach;
	}

	public static @Nullable Overlay overlay(BlockState state) {
		final int generation = GENERATION.get();
		final List<Overlay> all = loaded;
		if (all.isEmpty()) return null;

		final Block block = state.getBlock();
		final Cached cached = (Cached) block;
		final OverlayCache cache = cached.frozenLib$overlays();
		if (cache != null && cache.generation() == generation) return cache.overlay();
		final Overlay found = find(all, block);
		cached.frozenLib$setOverlays(new OverlayCache(generation, found));
		return found;
	}

	public static void stitched(Map<Identifier, TextureAtlasSprite> regions) {
		sprites = regions;
		STATE_MODELS.clear();
		for (Overlay overlay : loaded) {
			for (Cast cast : overlay.casts()) cast.forget();
			for (Retexture texture : overlay.textures()) texture.forget();
		}
	}

	/**
	 * @return the world direction of the right edge of an upright texture on the face
	 */
	public static int[] right(Direction face) {
		return RIGHT[face.ordinal()];
	}

	/**
	 * @return the world direction the top of a face's texture points along
	 */
	public static int[] up(Direction face) {
		return UP[face.ordinal()];
	}

	public static int index(int x, int y, int z) {
		return (x + 1) * 9 + (y + 1) * 3 + z + 1;
	}

	public static int face(Direction face) {
		return face == Direction.UP ? TOP : face == Direction.DOWN ? BOTTOM : SIDE;
	}

	public static Set<Identifier> models(@Nullable BlockStateModelPart part, BlockState state) {
		if (part instanceof ModelSourced sourced) {
			final Set<Identifier> models = sourced.frozenLib$models();
			if (models != null) return models;
		}
		return models(state);
	}

	public static Set<Identifier> models(BlockState state) {
		return STATE_MODELS.computeIfAbsent(state, BlockOverlays::collectModels);
	}

	private static Set<Identifier> collectModels(BlockState state) {
		final List<BlockStateModelPart> parts = new ArrayList<>();
		Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(42L), parts);
		final Set<Identifier> models = new HashSet<>();
		for (BlockStateModelPart part : parts) {
			if (part instanceof ModelSourced sourced && sourced.frozenLib$models() != null) models.addAll(sourced.frozenLib$models());
		}

		return Set.copyOf(models);
	}

	public static boolean isTint(int tintIndex) {
		return (tintIndex & 0xF0000000) == TINT_MARK;
	}

	public static int tintColor(BlockAndTintGetter level, BlockState state, BlockPos pos, int tintIndex) {
		if ((tintIndex & TINT_FIXED) != 0) return 0xFF000000 | tintIndex & 0xFFFFFF;

		final int kind = tintIndex >> 24 & 7;
		return kind > 0 && kind < TINTS.length ? 0xFF000000 | TINTS[kind].colorInWorld(state, level, pos) : -1;
	}

	private static @Nullable Overlay find(List<Overlay> all, Block block) {
		for (Overlay overlay : all) if (overlay.blocks.contains(block)) return overlay;
		return null;
	}

	private static TextureAtlasSprite sprite(Identifier id) {
		final Map<Identifier, TextureAtlasSprite> all = sprites;
		final TextureAtlasSprite sprite = all.get(id);
		return sprite != null ? sprite : all.get(MissingTextureAtlasSprite.getLocation());
	}

	private static Map<String, int[]> neighbors() {
		final Map<String, int[]> names = new HashMap<>();
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (x != 0 || y != 0 || z != 0) names.put(name(x, y, z), new int[]{x, y, z, 0});
				}
			}
		}

		names.put("front", new int[]{0, 0, 1, 1});
		for (int up = -1; up <= 1; up++) {
			for (int right = -1; right <= 1; right++) {
				if (up == 0 && right == 0) continue;

				final List<String> parts = new ArrayList<>(3);
				parts.add("face");
				if (up != 0) parts.add(up > 0 ? "up" : "down");
				if (right != 0) parts.add(right > 0 ? "right" : "left");
				names.put(String.join("_", parts), new int[]{right, up, 0, 1});
			}
		}

		return Map.copyOf(names);
	}

	private static DataResult<Integer> sides(List<String> names) {
		int mask = 0;
		for (String name : names) {
			switch (name) {
				case "top" -> mask |= 1 << Direction.UP.ordinal();
				case "bottom" -> mask |= 1 << Direction.DOWN.ordinal();
				case "side" -> {
					for (Direction direction : Direction.Plane.HORIZONTAL) mask |= 1 << direction.ordinal();
				}
				default -> {
					final Direction direction = Direction.byName(name);
					if (direction == null) return DataResult.error(() -> "Unknown face \"" + name + "\", expected top, bottom, side or a direction");

					mask |= 1 << direction.ordinal();
				}
			}
		}

		return mask == 0 ? DataResult.error(() -> "A texture entry needs at least one face") : DataResult.success(mask);
	}

	private static int order(ChunkSectionLayer layer) {
		return layer == ChunkSectionLayer.TRANSLUCENT ? 2 : layer == ChunkSectionLayer.CUTOUT ? 1 : 0;
	}

	private static DataResult<Integer> directions(List<String> names) {
		int mask = 0;
		for (String name : names) {
			final int found = direction(name);
			if (found == 0) return DataResult.error(() -> "Unknown direction or group \"" + name + "\"");

			mask |= found;
		}

		return mask == 0 ? DataResult.error(() -> "A cast needs at least one direction") : DataResult.success(mask);
	}

	private static int direction(String name) {
		int mask = 0;
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (x == 0 && y == 0 && z == 0) continue;

					final int horizontal = Math.abs(x) + Math.abs(z);
					final String vertical = y < 0 ? "down" : y > 0 ? "up" : "";
					final String kind = horizontal == 0 ? "" : horizontal == 1 ? "sides" : "corners";
					final String group = vertical.isEmpty() ? kind : kind.isEmpty() ? vertical : vertical + "_" + kind;
					if (name.equals("all") || name.equals(group) || name.equals(name(x, y, z))) mask |= 1 << index(x, y, z);
				}
			}
		}

		return mask;
	}

	private static String name(int x, int y, int z) {
		final List<String> parts = new ArrayList<>(3);
		if (y != 0) parts.add(y < 0 ? "down" : "up");
		if (z != 0) parts.add(z < 0 ? "north" : "south");
		if (x != 0) parts.add(x < 0 ? "west" : "east");
		return String.join("_", parts);
	}

	private static DataResult<Integer> faces(List<String> names) {
		int mask = 0;
		for (String name : names) {
			switch (name) {
				case "top" -> mask |= TOP;
				case "bottom" -> mask |= BOTTOM;
				case "side" -> mask |= SIDE;
				default -> {
					return DataResult.error(() -> "Unknown face \"" + name + "\", expected top, bottom or side");
				}
			}
		}
		return DataResult.success(mask);
	}

	private static DataResult<Integer> edges(List<String> names) {
		int mask = 0;
		for (String name : names) {
			switch (name) {
				case "tile" -> mask |= TILE;
				case "inner" -> mask |= INNER;
				default -> {
					return DataResult.error(() -> "Unknown edge kind \"" + name + "\", expected tile or inner");
				}
			}
		}
		return DataResult.success(mask);
	}

	private static int reachOf(List<Overlay> overlays) {
		int mask = 0;
		for (Overlay overlay : overlays) {
			for (int x = -1; x <= 1; x++) {
				for (int y = -1; y <= 1; y++) {
					for (int z = -1; z <= 1; z++) {
						if ((x != 0 || y != 0 || z != 0) && overlay.toward(index(x, y, z))) mask |= sourcesFor(x, y, z);
					}
				}
			}
		}
		return mask;
	}

	private static int sourcesFor(int x, int y, int z) {
		int mask = 0;
		for (int ox = Math.min(0, -x); ox <= Math.max(0, -x); ox++) {
			for (int oy = Math.min(0, -y); oy <= Math.max(0, -y); oy++) {
				for (int oz = Math.min(0, -z); oz <= Math.max(0, -z); oz++) mask |= 1 << index(ox, oy, oz);
			}
		}
		return mask;
	}

	private static DataResult<float[]> topEdge(Either<Float, List<Float>> value) {
		final float[] edge = value.map(at -> new float[]{at, at}, range -> range.size() == 2 ? new float[]{range.getFirst(), range.get(1)} : null);
		if (edge == null) return DataResult.error(() -> "top_edge needs a height in pixels or [min, max]");
		if (edge[0] < 0F || edge[1] > 16F || edge[0] > edge[1]) return DataResult.error(() -> "top_edge must lie within 0 to 16 pixels, lowest first");
		return DataResult.success(new float[]{edge[0] / 16F, edge[1] / 16F});
	}

	public interface ModelSourced {
		@Nullable Set<Identifier> frozenLib$models();

		void frozenLib$addModels(Set<Identifier> models);
	}

	public enum Across {
		OPEN,
		SOLID,
		CONNECTED,
		ANY;

		private static DataResult<Across> parse(String name) {
			for (Across across : values()) {
				if (across.name().toLowerCase(Locale.ROOT).equals(name)) return DataResult.success(across);
			}
			return DataResult.error(() -> "Unknown across \"" + name + "\", expected open, solid, connected or any");
		}

		public boolean accepts(Across found) {
			return this == ANY || found == ANY || this == found;
		}
	}

	public record Range(int min, int max) {
		public static final Range ANY = new Range(Integer.MIN_VALUE, Integer.MAX_VALUE);

		public boolean contains(int value) {
			return value >= this.min && value <= this.max;
		}

		public boolean any() {
			return this.min == Integer.MIN_VALUE && this.max == Integer.MAX_VALUE;
		}
	}

	/**
	 * @param kind 0 for a fixed color, then grass, foliage, dry foliage and water
	 */
	public record Tint(int kind, int rgb) {
		private static final String[] NAMES = {"", "grass", "foliage", "dry_foliage", "water"};

		private static DataResult<Tint> parse(String name) {
			for (int kind = 1; kind < NAMES.length; kind++) {
				if (NAMES[kind].equals(name)) return DataResult.success(new Tint(kind, 0));
			}
			if (name.length() == 7 && name.charAt(0) == '#') {
				try {
					return DataResult.success(new Tint(0, Integer.parseInt(name.substring(1), 16)));
				} catch (NumberFormatException ignored) {}
			}
			return DataResult.error(() -> "Unknown tint \"" + name + "\", expected grass, foliage, dry_foliage, water or #rrggbb");
		}

		private String name() {
			return this.kind == 0 ? String.format(Locale.ROOT, "#%06x", this.rgb) : NAMES[this.kind];
		}

		public int index() {
			return this.kind == 0 ? TINT_MARK | TINT_FIXED | this.rgb : TINT_MARK | this.kind << 24;
		}

		public int color(BlockAndTintGetter level, BlockPos pos, BlockState state) {
			return 0xFF000000 | (this.kind == 0 ? this.rgb : TINTS[this.kind].colorInWorld(state, level, pos));
		}
	}

	public record When(
		Optional<StatePropertiesPredicate> state,
		BlockSet restsOn,
		BlockSet onto,
		BlockSet notOnto,
		List<Identifier> ontoModels,
		List<Identifier> notOntoModels,
		Across across,
		int edges,
		Range width,
		Range drop
	) {
		public static final When ALWAYS = new When(
			Optional.empty(),
			BlockSet.EMPTY,
			BlockSet.EMPTY,
			BlockSet.EMPTY,
			List.of(),
			List.of(),
			Across.OPEN,
			TILE | INNER,
			Range.ANY,
			Range.ANY
		);

		/**
		 * @param edge 0 for a cast straight up or down, which passes the edge, width and drop tests
		 */
		public boolean source(BlockState source, BlockState restsOn, Across across, int edge, int width, int drop) {
			if (this.state.isPresent() && !this.state.get().matches(source)) return false;
			if (!this.restsOn.isEmpty() && !this.restsOn.contains(restsOn.getBlock())) return false;
			if (!this.across.accepts(across)) return false;
			if (edge == 0) return true;
			return (this.edges & edge) != 0 && this.width.contains(width) && this.drop.contains(drop);
		}

		public boolean target(BlockState painted, Set<Identifier> models) {
			if (!this.onto.isEmpty() && !this.onto.contains(painted.getBlock())) return false;
			if (!this.notOnto.isEmpty() && this.notOnto.contains(painted.getBlock())) return false;
			if (!this.ontoModels.isEmpty() && !anyIn(this.ontoModels, models)) return false;
			return this.notOntoModels.isEmpty() || !anyIn(this.notOntoModels, models);
		}

		private static boolean anyIn(List<Identifier> ids, Set<Identifier> models) {
			for (Identifier id : ids) {
				if (models.contains(id)) return true;
			}
			return false;
		}

		public boolean usesModels() {
			return !this.ontoModels.isEmpty() || !this.notOntoModels.isEmpty();
		}
	}

	public static final class Cast {
		private final int toward;
		private final int faces;
		private final When when;
		private final boolean cast;
		@Nullable private final Identifier texture;
		private final int depth;
		@Nullable private final Tint tint;
		@Nullable private volatile Materials materials;

		private Cast(CastData data) {
			this.toward = data.toward();
			this.faces = data.faces();
			this.when = data.when();
			this.cast = data.cast();
			this.texture = data.texture().orElse(null);
			this.depth = data.depth().orElse(0);
			this.tint = data.tint().orElse(null);
		}

		public boolean toward(int direction) {
			return (this.toward & 1 << direction) != 0;
		}

		public boolean paints(int face) {
			return (this.faces & face) != 0;
		}

		public When when() {
			return this.when;
		}

		public boolean draws() {
			return this.cast;
		}

		public float reach() {
			return this.depth / 16F;
		}

		public @Nullable Tint tint() {
			return this.tint;
		}

		/**
		 * @return the cast's material over a face in {@code under}, never in an earlier layer than the face
		 */
		public BakedQuad.MaterialInfo material(ChunkSectionLayer under, boolean tinted) {
			final Materials materials = this.materials();
			final int layer = Math.max(materials.own(), order(under));
			return tinted && this.tint != null ? materials.tinted()[layer] : materials.plain()[layer];
		}

		/**
		 * @return the material of the renderer's overlay sprite for this cast, or null when there is none
		 */
		public @Nullable BakedQuad.MaterialInfo overlay(ChunkSectionLayer under, boolean tinted) {
			final Materials materials = this.materials();
			if (materials.overlayPlain() == null) return null;
			final int layer = Math.max(materials.own(), order(under));
			return tinted && this.tint != null ? materials.overlayTinted()[layer] : materials.overlayPlain()[layer];
		}

		public TextureAtlasSprite sprite() {
			return this.materials().plain()[0].sprite();
		}

		private Materials materials() {
			final Materials cached = this.materials;
			if (cached != null) return cached;

			final TextureAtlasSprite sprite = BlockOverlays.sprite(this.texture == null ? MissingTextureAtlasSprite.getLocation() : this.texture);
			((CastSprite) sprite).frozenLib$markCast();
			final Material.Baked material = new Material.Baked(sprite, false);
			final Transparency own = sprite.contents().computeTransparency(0F, 0F, 1F, this.reach());
			final Transparency[] layers = {Transparency.NONE, Transparency.TRANSPARENT, Transparency.TRANSLUCENT};
			final BakedQuad.MaterialInfo[] plain = new BakedQuad.MaterialInfo[3];
			final BakedQuad.MaterialInfo[] tinted = new BakedQuad.MaterialInfo[3];
			final int tintIndex = this.tint == null || ModLoader.isModLoaded("sodium") ? -1 : this.tint.index();
			for (int i = 0; i < 3; i++) {
				plain[i] = CellRendering.material(BakedQuad.MaterialInfo.of(material, layers[i], -1, null, 0));
				tinted[i] = CellRendering.material(BakedQuad.MaterialInfo.of(material, layers[i], tintIndex, null, 0));
			}

			final TextureAtlasSprite overlay = CellRendering.overlays() ? CellRendering.overlayOf(sprite) : null;
			BakedQuad.MaterialInfo[] overlayPlain = null;
			BakedQuad.MaterialInfo[] overlayTinted = null;
			if (overlay != null) {
				((CastSprite) overlay).frozenLib$markCast();
				final Material.Baked overlayMaterial = new Material.Baked(overlay, false);
				overlayPlain = new BakedQuad.MaterialInfo[3];
				overlayTinted = new BakedQuad.MaterialInfo[3];
				for (int i = 0; i < 3; i++) {
					overlayPlain[i] = CellRendering.material(BakedQuad.MaterialInfo.of(overlayMaterial, layers[i], -1, null, 0));
					overlayTinted[i] = CellRendering.material(BakedQuad.MaterialInfo.of(overlayMaterial, layers[i], tintIndex, null, 0));
				}
			}

			final Materials built = new Materials(order(ChunkSectionLayer.byTransparency(own)), plain, tinted, overlayPlain, overlayTinted);
			this.materials = built;
			return built;
		}

		private void forget() {
			this.materials = null;
		}
	}

	public static final class Retexture {
		public static final int CONNECTED = 0;
		public static final int OPEN = 1;
		public static final int BLOCKS = 2;
		public static final int ALONE = 0;
		public static final int JOINED = 1;
		public static final int HORIZONTAL = 2;
		public static final int VERTICAL = 3;
		public static final int CORNERS = 4;
		private final int faces;
		private final Set<Identifier> replace;
		@Nullable private final StatePropertiesPredicate state;
		private final Test[] tests;
		private final int[][] offsets;
		private final List<Identifier> targets;
		private final boolean tiled;
		private final float @Nullable [] topEdge;
		private final Retextures.Choice[] plain;
		@Nullable private volatile Resolved resolved;

		private Retexture(TextureData data) {
			this.faces = data.faces();
			this.replace = Set.copyOf(data.replace());
			this.state = data.when().state().orElse(null);
			this.tests = data.when().tests().toArray(Test[]::new);
			this.tiled = data.tiles().isPresent();
			this.topEdge = data.topEdge().orElse(null);
			this.targets = data.tiles().map(Tiles::all).orElseGet(() -> List.of(data.texture().orElseThrow()));
			this.plain = new Retextures.Choice[]{new Retextures.Choice(this, null)};
			this.offsets = new int[Direction.values().length][];
			for (Direction face : Direction.values()) {
				final int[] right = right(face);
				final int[] up = up(face);
				final int[] out = {face.getStepX(), face.getStepY(), face.getStepZ()};
				final int[] offsets = new int[this.tests.length * 3];
				for (int i = 0; i < this.tests.length; i++) {
					final Test test = this.tests[i];
					for (int axis = 0; axis < 3; axis++) {
						offsets[i * 3 + axis] = test.faceRelative()
							? test.a() * right[axis] + test.b() * up[axis] + test.c() * out[axis]
							: axis == 0 ? test.a() : axis == 1 ? test.b() : test.c();
					}
				}
				this.offsets[face.ordinal()] = offsets;
			}
		}

		public boolean on(Direction face) {
			return (this.faces & 1 << face.ordinal()) != 0;
		}

		public boolean filters() {
			return !this.replace.isEmpty();
		}

		public boolean replaces(TextureAtlasSprite sprite) {
			return this.replace.isEmpty() || this.replace.contains(sprite.contents().name());
		}

		public boolean holds(BlockState state) {
			return this.state == null || this.state.matches(state);
		}

		public boolean shaped() {
			return this.topEdge != null;
		}

		/**
		 * @param top the quad's top edge in the tile
		 */
		public boolean fits(Direction face, float top) {
			if (this.topEdge == null) return true;
			return face.getAxis().isHorizontal() && top >= this.topEdge[0] - 1.0E-3F && top <= this.topEdge[1] + 1.0E-3F;
		}

		public Test[] tests() {
			return this.tests;
		}

		/**
		 * @return the world offset of each test for this face, as x, y and z triples
		 */
		public int[] offsets(Direction face) {
			return this.offsets[face.ordinal()];
		}

		public boolean tiled() {
			return this.tiled;
		}

		public Retextures.Choice[] plain() {
			return this.plain;
		}

		public int faces() {
			return this.faces;
		}

		/**
		 * @param tile 0 for a plain texture, or the tile for a tiled one
		 */
		public TextureAtlasSprite sprite(int tile) {
			return this.resolved().sprites()[tile];
		}

		public ChunkSectionLayer layer(int tile) {
			return this.resolved().layers()[tile];
		}

		private Resolved resolved() {
			final Resolved cached = this.resolved;
			if (cached != null) return cached;

			final TextureAtlasSprite[] found = new TextureAtlasSprite[this.targets.size()];
			final ChunkSectionLayer[] layers = new ChunkSectionLayer[found.length];
			final Map<Identifier, TextureAtlasSprite> all = sprites;
			for (int i = 0; i < found.length; i++) {
				final Identifier id = this.targets.get(i);
				if (!all.containsKey(id)) FrozenLibConstants.LOGGER.warn("Block overlay texture {} is not in the block atlas", id);
				found[i] = BlockOverlays.sprite(id);
				layers[i] = ChunkSectionLayer.byTransparency(found[i].contents().transparency());
			}
			final Resolved built = new Resolved(found, layers);
			this.resolved = built;
			return built;
		}

		private void forget() {
			this.resolved = null;
		}

		/**
		 * @param faceRelative whether a, b and c are steps to the right of, up and out of the face rather than world x, y and z
		 * @param expect {@link #CONNECTED}, {@link #OPEN} or {@link #BLOCKS}
		 */
		public record Test(boolean faceRelative, int a, int b, int c, int expect, BlockSet blocks) {}

		private record Resolved(TextureAtlasSprite[] sprites, ChunkSectionLayer[] layers) {}
	}

	public static final class BlockSet {
		public static final BlockSet EMPTY = new BlockSet(List.of());
		private final List<ExtraCodecs.TagOrElementLocation> entries;
		@Nullable private volatile Resolved resolved;

		private BlockSet(List<ExtraCodecs.TagOrElementLocation> entries) {
			this.entries = List.copyOf(entries);
		}

		private List<ExtraCodecs.TagOrElementLocation> entries() {
			return this.entries;
		}

		public boolean isEmpty() {
			return this.entries.isEmpty();
		}

		public boolean contains(Block block) {
			if (this.entries.isEmpty()) return false;

			final int generation = GENERATION.get();
			Resolved resolved = this.resolved;
			if (resolved == null || resolved.generation() != generation) {
				resolved = new Resolved(generation, this.resolve());
				this.resolved = resolved;
			}
			return resolved.blocks().contains(block);
		}

		private Set<Block> resolve() {
			final Set<Block> blocks = new HashSet<>();
			for (ExtraCodecs.TagOrElementLocation entry : this.entries) {
				if (entry.tag()) {
					for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, entry.id()))) blocks.add(holder.value());
				} else {
					BuiltInRegistries.BLOCK.getOptional(entry.id()).ifPresent(blocks::add);
				}
			}
			return Set.copyOf(blocks);
		}

		private record Resolved(int generation, Set<Block> blocks) {}
	}

	public static final class Overlay {
		private final BlockSet blocks;
		private final BlockSet connectsTo;
		private final List<Cast> casts;
		private final List<Retexture> textures;
		private final int textureFaces;
		private final int directions;
		private final boolean drops;
		private final Map<BlockState, Retexture[][]> candidates = new ConcurrentHashMap<>();

		private Overlay(Definition definition) {
			this.blocks = definition.blocks();
			this.connectsTo = definition.connectsTo();
			final List<Cast> casts = new ArrayList<>(definition.casts().size());
			int directions = 0;
			boolean drops = false;
			for (CastData data : definition.casts()) {
				final Cast cast = new Cast(data);
				casts.add(cast);
				directions |= cast.toward;
				drops |= !cast.when.drop().any();
			}
			this.casts = List.copyOf(casts);
			final List<Retexture> textures = new ArrayList<>(definition.textures().size());
			int textureFaces = 0;
			for (TextureData data : definition.textures()) {
				final Retexture texture = new Retexture(data);
				textures.add(texture);
				textureFaces |= texture.faces();
			}
			this.textures = List.copyOf(textures);
			this.textureFaces = textureFaces;
			this.directions = directions;
			this.drops = drops;
		}

		public List<Cast> casts() {
			return this.casts;
		}

		public boolean casting() {
			return !this.casts.isEmpty();
		}

		public List<Retexture> textures() {
			return this.textures;
		}

		public boolean retextures() {
			return !this.textures.isEmpty();
		}

		/**
		 * @return the faces any of the textures may change, as bits by direction
		 */
		public int textureFaces() {
			return this.textureFaces;
		}

		/**
		 * @return the textures that may change each face of the block state, in order, by direction
		 */
		public Retexture[][] candidates(BlockState state) {
			final Retexture[][] known = this.candidates.get(state);
			if (known != null) return known;
			final Direction[] faces = Direction.values();
			final Retexture[][] found = new Retexture[faces.length][];
			for (Direction face : faces) {
				final List<Retexture> on = new ArrayList<>(this.textures.size());
				for (Retexture texture : this.textures) {
					if (texture.on(face) && texture.holds(state)) on.add(texture);
				}
				found[face.ordinal()] = on.toArray(Retexture[]::new);
			}
			this.candidates.put(state, found);
			return found;
		}

		public boolean toward(int direction) {
			return (this.directions & 1 << direction) != 0;
		}

		public boolean measuresDrop() {
			return this.drops;
		}

		public boolean connects(BlockState state) {
			return this.connectsTo.contains(state.getBlock());
		}

		public boolean joins(BlockState state) {
			return (this.connectsTo.isEmpty() ? this.blocks : this.connectsTo).contains(state.getBlock());
		}
	}

	public interface Cached {
		@Nullable OverlayCache frozenLib$overlays();

		void frozenLib$setOverlays(OverlayCache cache);
	}

	public record OverlayCache(int generation, @Nullable Overlay overlay) {}

	private record Materials(
		int own,
		BakedQuad.MaterialInfo[] plain,
		BakedQuad.MaterialInfo[] tinted,
		BakedQuad.MaterialInfo @Nullable [] overlayPlain,
		BakedQuad.MaterialInfo @Nullable [] overlayTinted
	) {}

	private record CastData(int toward, int faces, When when, boolean cast, Optional<Identifier> texture, Optional<Integer> depth, Optional<Tint> tint) {}

	private record Tiles(Identifier alone, Identifier joined, Identifier horizontal, Identifier vertical, Identifier corners) {
		private List<Identifier> all() {
			return List.of(this.alone, this.joined, this.horizontal, this.vertical, this.corners);
		}
	}

	private record TextureWhen(Optional<StatePropertiesPredicate> state, List<Retexture.Test> tests) {
		private static final TextureWhen ALWAYS = new TextureWhen(Optional.empty(), List.of());

		private static DataResult<TextureWhen> parse(Map<String, Dynamic<?>> entries) {
			Optional<StatePropertiesPredicate> state = Optional.empty();
			final List<Retexture.Test> tests = new ArrayList<>(entries.size());
			for (Map.Entry<String, Dynamic<?>> entry : entries.entrySet()) {
				final String key = entry.getKey();
				if (key.equals("state")) {
					final DataResult<StatePropertiesPredicate> parsed = StatePropertiesPredicate.CODEC.parse(entry.getValue());
					if (parsed.isError()) return DataResult.error(() -> "Bad \"state\": " + parsed.error().orElseThrow().message());
					state = parsed.result();
					continue;
				}

				final int[] at = NEIGHBORS.get(key);
				if (at == null) {
					return DataResult.error(() -> "Unknown neighbor \"" + key + "\", expected state, front, a direction or a face direction");
				}

				final DataResult<Retexture.Test> test = expectation(entry.getValue(), at);
				if (test.isError()) return DataResult.error(() -> "Bad \"" + key + "\": " + test.error().orElseThrow().message());

				tests.add(test.getOrThrow());
			}
			return DataResult.success(new TextureWhen(state, List.copyOf(tests)));
		}

		private static DataResult<Retexture.Test> expectation(Dynamic<?> value, int[] at) {
			final boolean faceRelative = at[3] == 1;
			final Optional<String> word = Codec.STRING.parse(value).result();
			if (word.isPresent()) {
				if (word.get().equals("connected")) return DataResult.success(new Retexture.Test(faceRelative, at[0], at[1], at[2], Retexture.CONNECTED, BlockSet.EMPTY));
				if (word.get().equals("open")) return DataResult.success(new Retexture.Test(faceRelative, at[0], at[1], at[2], Retexture.OPEN, BlockSet.EMPTY));
				return ExtraCodecs.TAG_OR_ELEMENT_ID.parse(value)
					.map(entry -> new Retexture.Test(faceRelative, at[0], at[1], at[2], Retexture.BLOCKS, new BlockSet(List.of(entry))));
			}
			return BLOCKS.parse(value).map(entries -> new Retexture.Test(faceRelative, at[0], at[1], at[2], Retexture.BLOCKS, new BlockSet(entries)));
		}
	}

	private record TextureData(int faces, List<Identifier> replace, TextureWhen when, Optional<float[]> topEdge, Optional<Identifier> texture, Optional<Tiles> tiles) {}

	private record Definition(BlockSet blocks, BlockSet connectsTo, List<CastData> casts, List<TextureData> textures) {}

	private static final class Listener extends SimplePreparableReloadListener<List<Overlay>> {
		@Override
		protected List<Overlay> prepare(ResourceManager manager, ProfilerFiller profiler) {
			final List<Overlay> found = new ArrayList<>();
			for (Map.Entry<Identifier, Resource> file : OVERLAYS_LISTER.listMatchingResources(manager).entrySet()) {
				final Identifier id = OVERLAYS_LISTER.fileToId(file.getKey());
				try (Reader reader = file.getValue().openAsReader()) {
					final JsonElement json = JsonParser.parseReader(reader);
					DEFINITION.parse(JsonOps.INSTANCE, json)
						.ifSuccess(definition -> found.add(new Overlay(definition)))
						.ifError(error -> FrozenLibConstants.LOGGER.error("Could not read block overlay {} from {}: {}", id, file.getValue().sourcePackId(), error.message()));
				} catch (Exception exception) {
					FrozenLibConstants.LOGGER.error("Could not read block overlay {} from {}", id, file.getValue().sourcePackId(), exception);
				}
			}

			return List.copyOf(found);
		}

		@Override
		protected void apply(List<Overlay> found, ResourceManager manager, ProfilerFiller profiler) {
			loaded = found;
			reach = reachOf(found);
			boolean anyTextures = false;
			for (Overlay overlay : found) anyTextures |= overlay.retextures();
			textured = anyTextures;
			GENERATION.incrementAndGet();
		}
	}
}
