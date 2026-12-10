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

package net.frozenblock.lib.embedding.impl.family;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class EmbedFamilyData {
	private static final Set<String> BLOCK_KEYS = Set.of("type", "replace", "embeds", "hosts", "when_encased", "when_unsupported", "rendering", "mixes", "open_top_layers");
	private static final Set<String> MIX_KEYS = Set.of("count");
	private static final Set<String> FLUID_KEYS = Set.of("type", "replace", "embeds", "embeds_like", "encases");
	private static final Set<String> FLUID_EMBED_KEYS = Set.of("in", "flows_through", "deny");
	private static final Set<String> RENDERING_KEYS = Set.of("when_encased", "shows_contents");
	private static final Set<String> GRANT_KEYS = Set.of("allow", "deny");
	private static final Set<String> ENCASES_KEYS = Set.of("native", "deny");

	/**
	 * Parses and stacks every pack's family files, dropping those with unresolved required entries and those below a loaded
	 * {@code replace: true} file.
	 *
	 * @param sources every pack's file, lowest pack first for each id
	 */
	public static Families load(List<Source> sources, ResolveCheck resolvable, Consumer<String> problems) {
		final Map<Identifier, List<Parsed>> byId = new LinkedHashMap<>();
		for (Source source : sources) {
			final Parsed parsed = parse(source, problems);
			if (parsed == null) continue;

			final List<Parsed> stack = byId.computeIfAbsent(source.id(), id -> new ArrayList<>());
			if (!stack.isEmpty() && (stack.getFirst().block() != null) != (parsed.block() != null)) {
				problems.accept(source.describe() + ": its type differs from the lower packs' files for " + source.id() + ", so it is skipped");
				continue;
			}

			stack.add(parsed);
		}

		final Set<Identifier> blockIds = new HashSet<>();
		final Set<Identifier> fluidIds = new HashSet<>();
		byId.forEach((id, stack) -> {
			if (stack.isEmpty()) return;

			if (stack.getFirst().block() != null) {
				blockIds.add(id);
			} else {
				fluidIds.add(id);
			}
		});

		final Map<Identifier, BlockFamily> blocks = new LinkedHashMap<>();
		final Map<Identifier, FluidFamily> fluids = new LinkedHashMap<>();
		byId.forEach((id, stack) -> {
			final List<Parsed> loaded = new ArrayList<>(stack.size());
			for (Parsed parsed : stack) {
				final Optional<Entry> missing = parsed.entries().stream().filter(entry -> entry.required() && !resolvable.test(entry, blockIds)).findFirst();
				if (missing.isPresent()) {
					problems.accept(parsed.source().describe() + ": " + missing.get().describe() + " does not exist, so this file is skipped");
					continue;
				}

				if (parsed.replace()) loaded.clear();
				loaded.add(parsed);
			}
			BlockFamily block = null;
			FluidFamily fluid = null;
			for (Parsed parsed : loaded) {
				if (parsed.fluid() != null) {
					for (Identifier like : parsed.fluid().embedsLike()) {
						if (!fluidIds.contains(like)) problems.accept(parsed.source().describe() + ": embeds_like names " + like + ", which is not a fluid family");
					}
				}
				if (parsed.block() != null) {
					block = block == null ? parsed.block() : block.merge(parsed.block());
				} else {
					fluid = fluid == null ? parsed.fluid() : fluid.merge(parsed.fluid());
				}
			}
			if (block != null) blocks.put(id, block);
			if (fluid != null) fluids.put(id, fluid);
		});
		return new Families(Map.copyOf(blocks), Map.copyOf(fluids));
	}

	public static List<String> check(Source source) {
		final List<String> problems = new ArrayList<>();
		parse(source, problems::add);
		return problems;
	}

	private static @Nullable Parsed parse(Source source, Consumer<String> problems) {
		final List<String> errors = new ArrayList<>();
		final Consumer<String> warn = message -> problems.accept(source.describe() + ": " + message);
		try {
			final JsonElement root = JsonParser.parseString(source.json());
			if (!root.isJsonObject()) throw new IllegalArgumentException("the file is not a JSON object");
			final JsonObject object = root.getAsJsonObject();
			final String type = string(object, "type", errors);
			final boolean replace = object.has("replace") && bool(object.get("replace"), "replace", errors);
			if ("block".equals(type)) {
				unknownKeys(object, BLOCK_KEYS, "", warn);
				final BlockFamily family = parseBlock(source, object, errors, warn);
				if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("; ", errors));
				return new Parsed(source, replace, family, null);
			} else if ("fluid".equals(type)) {
				unknownKeys(object, FLUID_KEYS, "", warn);
				final FluidFamily family = parseFluid(source, object, errors, warn);
				if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("; ", errors));
				return new Parsed(source, replace, null, family);
			}

			if (type != null) errors.add("type must be \"block\" or \"fluid\", not \"" + type + "\"");
			throw new IllegalArgumentException(String.join("; ", errors));
		} catch (RuntimeException exception) {
			problems.accept(source.describe() + ": " + exception.getMessage() + ", so this file is skipped");
			return null;
		}
	}

	private static BlockFamily parseBlock(Source source, JsonObject object, List<String> errors, Consumer<String> warn) {
		final Map<EmbedRole, Grant> embeds = roles(object, "embeds", errors, warn);
		final Map<EmbedRole, Grant> hosts = roles(object, "hosts", errors, warn);

		Optional<Boolean> breaks = Optional.empty();
		if (object.has("when_encased")) {
			final String value = asString(object.get("when_encased"), "when_encased", errors);
			if ("keep".equals(value)) {
				breaks = Optional.of(false);
			} else if ("break".equals(value)) {
				breaks = Optional.of(true);
			} else if (value != null) {
				errors.add("when_encased must be \"keep\" or \"break\"");
			}
		}

		Optional<Boolean> keeps = Optional.empty();
		if (object.has("when_unsupported")) {
			final String value = asString(object.get("when_unsupported"), "when_unsupported", errors);
			if ("keep".equals(value)) {
				keeps = Optional.of(true);
			} else if ("break".equals(value)) {
				keeps = Optional.of(false);
			} else if (value != null && !"auto".equals(value)) {
				errors.add("when_unsupported must be \"auto\", \"keep\" or \"break\"");
			}
		}

		Optional<Draw> draw = Optional.empty();
		Optional<Boolean> shows = Optional.empty();
		if (object.has("rendering")) {
			final JsonElement element = object.get("rendering");
			if (!element.isJsonObject()) {
				errors.add("rendering must be an object");
			} else {
				final JsonObject rendering = element.getAsJsonObject();
				unknownKeys(rendering, RENDERING_KEYS, "rendering.", warn);
				if (rendering.has("when_encased")) {
					final String value = asString(rendering.get("when_encased"), "rendering.when_encased", errors);
					if ("through_casing".equals(value)) {
						draw = Optional.of(Draw.THROUGH_CASING);
					} else if ("inside_casing".equals(value)) {
						draw = Optional.of(Draw.INSIDE_CASING);
					} else if (value != null && !"auto".equals(value)) {
						errors.add("rendering.when_encased must be \"auto\", \"through_casing\" or \"inside_casing\"");
					}
				}
				if (rendering.has("shows_contents")) {
					final JsonElement value = rendering.get("shows_contents");
					if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
						shows = Optional.of(value.getAsBoolean());
					} else if (!(value.isJsonPrimitive() && "auto".equals(value.getAsString()))) {
						errors.add("rendering.shows_contents must be \"auto\", true or false");
					}
				}
			}
		}

		Optional<String> mixCount = Optional.empty();
		if (object.has("mixes")) {
			final JsonElement element = object.get("mixes");
			if (!element.isJsonObject()) {
				errors.add("mixes must be an object");
			} else {
				final JsonObject mixes = element.getAsJsonObject();
				unknownKeys(mixes, MIX_KEYS, "mixes.", warn);
				final String count = mixes.has("count") ? asString(mixes.get("count"), "mixes.count", errors) : null;
				if (count == null) {
					errors.add("mixes needs a count property");
				} else {
					mixCount = Optional.of(count);
				}
			}
		}

		Optional<Integer> openTopLayers = Optional.empty();
		if (object.has("open_top_layers")) {
			final JsonElement element = object.get("open_top_layers");
			if (element.isJsonPrimitive()
				&& element.getAsJsonPrimitive().isNumber()
				&& element.getAsDouble() == element.getAsInt()
				&& element.getAsInt() >= 1
				&& element.getAsInt() <= 8
			) {
				openTopLayers = Optional.of(element.getAsInt());
			} else {
				errors.add("open_top_layers must be a whole number from 1 to 8");
			}
		}

		return new BlockFamily(source.id(), embeds, hosts, breaks, keeps, draw, shows, mixCount, openTopLayers, List.of(source.describe()));
	}

	private static FluidFamily parseFluid(Source source, JsonObject object, List<String> errors, Consumer<String> warn) {
		List<Entry> in = List.of();
		List<Entry> through = List.of();
		List<Entry> deny = List.of();
		if (object.has("embeds")) {
			final JsonElement element = object.get("embeds");
			if (!element.isJsonObject()) {
				errors.add("embeds must be an object with in, flows_through and deny");
			} else {
				final JsonObject embeds = element.getAsJsonObject();
				unknownKeys(embeds, FLUID_EMBED_KEYS, "embeds.", warn);
				if (embeds.has("in")) in = entries(embeds.get("in"), "embeds.in", errors);
				if (embeds.has("flows_through")) through = entries(embeds.get("flows_through"), "embeds.flows_through", errors);
				if (embeds.has("deny")) deny = entries(embeds.get("deny"), "embeds.deny", errors);
			}
		}

		final List<Identifier> like = new ArrayList<>();
		if (object.has("embeds_like")) {
			for (JsonElement element : list(object.get("embeds_like"))) {
				final String value = asString(element, "embeds_like", errors);
				if (value == null) continue;
				final Identifier id = Identifier.tryParse(value);
				if (id == null) {
					errors.add("embeds_like: \"" + value + "\" is not a valid id");
				} else {
					like.add(id);
				}
			}
		}

		boolean allNative = false;
		List<Entry> nativeHolders = List.of();
		List<Entry> denied = List.of();
		if (object.has("encases")) {
			final JsonElement element = object.get("encases");
			if (!element.isJsonObject()) {
				errors.add("encases must be an object with native and deny");
			} else {
				final JsonObject encases = element.getAsJsonObject();
				unknownKeys(encases, ENCASES_KEYS, "encases.", warn);
				if (encases.has("native")) {
					final JsonElement value = encases.get("native");
					if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
						allNative = value.getAsBoolean();
					} else {
						nativeHolders = entries(value, "encases.native", errors);
					}
				}
				if (encases.has("deny")) denied = entries(encases.get("deny"), "encases.deny", errors);
			}
		}

		return new FluidFamily(source.id(), in, through, deny, List.copyOf(like), allNative, nativeHolders, denied, List.of(source.describe()));
	}

	private static Map<EmbedRole, Grant> roles(JsonObject object, String key, List<String> errors, Consumer<String> warn) {
		final Map<EmbedRole, Grant> roles = new EnumMap<>(EmbedRole.class);
		if (!object.has(key)) return roles;

		final JsonElement element = object.get(key);
		if (!element.isJsonObject()) {
			errors.add(key + " must be an object keyed by inside, layer, on_top, on_side or under");
			return roles;
		}

		for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
			final Optional<EmbedRole> role = EmbedRole.byName(entry.getKey());
			if (role.isEmpty()) {
				warn.accept(key + "." + entry.getKey() + " is not a role (inside, layer, on_top, on_side, under), so it is ignored");
				continue;
			}

			final Grant grant = grant(entry.getValue(), key + "." + entry.getKey(), errors);
			if (grant != null) roles.put(role.get(), grant);
		}

		return roles;
	}

	private static @Nullable Grant grant(JsonElement element, String path, List<String> errors) {
		if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
			if (element.getAsBoolean()) return new Grant(true, List.of(), List.of());
			errors.add(path + ": false is not allowed");
			return null;
		}

		if (element.isJsonObject() && !element.getAsJsonObject().has("id")) {
			final JsonObject object = element.getAsJsonObject();
			for (String key : object.keySet()) {
				if (!GRANT_KEYS.contains(key)) errors.add(path + "." + key + " is not allow or deny");
			}
			final JsonElement allow = object.get("allow");
			final boolean any = allow != null && allow.isJsonPrimitive() && allow.getAsJsonPrimitive().isBoolean() && allow.getAsBoolean();
			final List<Entry> allowed = any || allow == null ? List.of() : entries(allow, path + ".allow", errors);
			final List<Entry> denied = object.has("deny") ? entries(object.get("deny"), path + ".deny", errors) : List.of();
			return new Grant(any, allowed, denied);
		}

		return new Grant(false, entries(element, path, errors), List.of());
	}

	private static List<Entry> entries(JsonElement element, String path, List<String> errors) {
		final List<Entry> entries = new ArrayList<>();
		for (JsonElement item : list(element)) {
			final Entry entry = entry(item, path, errors);
			if (entry != null) entries.add(entry);
		}

		return List.copyOf(entries);
	}

	private static @Nullable Entry entry(JsonElement element, String path, List<String> errors) {
		String value;
		boolean required = true;
		if (element.isJsonObject()) {
			final JsonObject object = element.getAsJsonObject();
			value = object.has("id") ? asString(object.get("id"), path + ".id", errors) : null;
			if (value == null) {
				errors.add(path + ": an entry object needs an \"id\"");
				return null;
			}
			if (object.has("required")) required = bool(object.get("required"), path + ".required", errors);
		} else {
			value = asString(element, path, errors);
			if (value == null) return null;
		}

		final EntryKind kind;
		if (value.startsWith("#")) {
			kind = EntryKind.TAG;
			value = value.substring(1);
		} else if (value.startsWith("@")) {
			kind = EntryKind.FAMILY;
			value = value.substring(1);
		} else if (value.startsWith("$")) {
			kind = EntryKind.SELECTOR;
			value = value.substring(1);
		} else {
			kind = EntryKind.BLOCK;
		}

		if (kind != EntryKind.SELECTOR) {
			final Identifier id = Identifier.tryParse(value);
			if (id == null) {
				errors.add(path + ": \"" + element + "\" is not a valid id");
				return null;
			}
			value = id.toString();
		}

		return new Entry(kind, value, required);
	}

	private static List<JsonElement> list(JsonElement element) {
		if (!element.isJsonArray()) return List.of(element);

		final JsonArray array = element.getAsJsonArray();
		final List<JsonElement> list = new ArrayList<>(array.size());
		array.forEach(list::add);
		return list;
	}

	private static @Nullable String string(JsonObject object, String key, List<String> errors) {
		if (!object.has(key)) {
			errors.add("\"" + key + "\" is missing");
			return null;
		}

		return asString(object.get(key), key, errors);
	}

	private static @Nullable String asString(JsonElement element, String path, List<String> errors) {
		if (element instanceof JsonPrimitive primitive && primitive.isString()) return primitive.getAsString();
		errors.add(path + " must be a string");
		return null;
	}

	private static boolean bool(JsonElement element, String path, List<String> errors) {
		if (element instanceof JsonPrimitive primitive && primitive.isBoolean()) return primitive.getAsBoolean();
		errors.add(path + " must be true or false");
		return false;
	}

	private static void unknownKeys(JsonObject object, Set<String> known, String prefix, Consumer<String> warn) {
		for (String key : object.keySet()) {
			if (!known.contains(key)) warn.accept(prefix + key + " is not a known field, so it is ignored");
		}
	}

	private static Map<EmbedRole, Grant> mergeGrants(Map<EmbedRole, Grant> lower, Map<EmbedRole, Grant> higher) {
		final Map<EmbedRole, Grant> merged = new EnumMap<>(EmbedRole.class);
		merged.putAll(lower);
		higher.forEach((role, grant) -> merged.merge(role, grant, Grant::merge));
		return merged;
	}

	private static <T> List<T> concat(List<T> first, List<T> second) {
		if (second.isEmpty()) return first;
		if (first.isEmpty()) return second;

		final List<T> joined = new ArrayList<>(first.size() + second.size());
		joined.addAll(first);
		joined.addAll(second);
		return List.copyOf(joined);
	}

	public record Source(Identifier id, String pack, String json) {
		public static final StreamCodec<ByteBuf, Source> STREAM_CODEC = StreamCodec.composite(
			Identifier.STREAM_CODEC, Source::id,
			ByteBufCodecs.STRING_UTF8, Source::pack,
			ByteBufCodecs.stringUtf8(Integer.MAX_VALUE), Source::json,
			Source::new
		);

		public String describe() {
			return this.pack + " data/" + this.id.getNamespace() + "/frozenlib/embed_family/" + this.id.getPath() + ".json";
		}
	}

	public enum EntryKind {
		BLOCK,
		TAG,
		FAMILY,
		SELECTOR
	}

	public record Entry(EntryKind kind, String value, boolean required) {
		public Identifier id() {
			return Identifier.parse(this.value);
		}

		public String describe() {
			return switch (this.kind) {
				case BLOCK -> this.value;
				case TAG -> "#" + this.value;
				case FAMILY -> "@" + this.value;
				case SELECTOR -> "$" + this.value;
			};
		}
	}

	public record Grant(boolean any, List<Entry> allow, List<Entry> deny) {
		private Grant merge(Grant other) {
			return new Grant(this.any || other.any, concat(this.allow, other.allow), concat(this.deny, other.deny));
		}
	}

	public enum Draw {
		THROUGH_CASING,
		INSIDE_CASING
	}

	public record BlockFamily(
		Identifier id,
		Map<EmbedRole, Grant> embeds,
		Map<EmbedRole, Grant> hosts,
		Optional<Boolean> breaksWhenEncased,
		Optional<Boolean> keepsWhenUnsupported,
		Optional<Draw> draw,
		Optional<Boolean> showsContents,
		Optional<String> mixCount,
		Optional<Integer> openTopLayers,
		List<String> files
	) {
		private BlockFamily merge(BlockFamily higher) {
			return new BlockFamily(
				this.id,
				mergeGrants(this.embeds, higher.embeds),
				mergeGrants(this.hosts, higher.hosts),
				higher.breaksWhenEncased.or(() -> this.breaksWhenEncased),
				higher.keepsWhenUnsupported.or(() -> this.keepsWhenUnsupported),
				higher.draw.or(() -> this.draw),
				higher.showsContents.or(() -> this.showsContents),
				higher.mixCount.or(() -> this.mixCount),
				higher.openTopLayers.or(() -> this.openTopLayers),
				concat(this.files, higher.files)
			);
		}

		private List<Entry> entries() {
			final List<Entry> entries = new ArrayList<>();
			for (Grant grant : this.embeds.values()) {
				entries.addAll(grant.allow());
				entries.addAll(grant.deny());
			}
			for (Grant grant : this.hosts.values()) {
				entries.addAll(grant.allow());
				entries.addAll(grant.deny());
			}
			return entries;
		}
	}

	public record FluidFamily(
		Identifier id,
		List<Entry> in,
		List<Entry> flowsThrough,
		List<Entry> deny,
		List<Identifier> embedsLike,
		boolean encasesAllNative,
		List<Entry> encasesNative,
		List<Entry> encasesDeny,
		List<String> files
	) {
		private FluidFamily merge(FluidFamily higher) {
			return new FluidFamily(
				this.id,
				concat(this.in, higher.in),
				concat(this.flowsThrough, higher.flowsThrough),
				concat(this.deny, higher.deny),
				concat(this.embedsLike, higher.embedsLike),
				this.encasesAllNative || higher.encasesAllNative,
				concat(this.encasesNative, higher.encasesNative),
				concat(this.encasesDeny, higher.encasesDeny),
				concat(this.files, higher.files)
			);
		}

		private List<Entry> entries() {
			final List<Entry> entries = new ArrayList<>(this.in);
			entries.addAll(this.flowsThrough);
			entries.addAll(this.deny);
			entries.addAll(this.encasesNative);
			entries.addAll(this.encasesDeny);
			return entries;
		}
	}

	public record Families(Map<Identifier, BlockFamily> blocks, Map<Identifier, FluidFamily> fluids) {
		public static final Families EMPTY = new Families(Map.of(), Map.of());
	}

	private record Parsed(Source source, boolean replace, @Nullable BlockFamily block, @Nullable FluidFamily fluid) {
		private List<Entry> entries() {
			return this.block != null ? this.block.entries() : this.fluid.entries();
		}
	}

	@FunctionalInterface
	public interface ResolveCheck {
		boolean test(Entry entry, Set<Identifier> blockFamilies);
	}
}
