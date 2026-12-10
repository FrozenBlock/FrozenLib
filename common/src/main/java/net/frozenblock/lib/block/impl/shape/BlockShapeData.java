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

package net.frozenblock.lib.block.impl.shape;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.experimental.UtilityClass;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class BlockShapeData {
	private static final Set<String> FILE_KEYS = Set.of("blocks", "shape", "cases", "connect", "selection", "random_offset");
	private static final Set<String> DATA_FILE_KEYS = Set.of("blocks", "selection", "collision", "body", "surface", "cases", "random_offset", "client_selections");
	private static final Set<String> CASE_KEYS = Set.of("when", "shape", "selection", "random_offset");
	private static final Set<String> DATA_CASE_KEYS = Set.of("when", "selection", "collision", "body", "surface", "random_offset");
	private static final Set<String> BOX_KEYS = Set.of("boxes", "x", "y", "z", "pivot");

	public static boolean refers(Spec spec, Kind kind) {
		if (spec instanceof Named named) return named.kind() == kind;
		if (spec instanceof Union union) {
			for (Spec part : union.parts()) {
				if (refers(part, kind)) return true;
			}
		}
		return false;
	}

	/**
	 * @return the parsed file, or null if it can't be read, with the reasons added to {@code problems}
	 */
	public static @Nullable File read(RawFile raw, boolean outline, List<String> problems) {
		final String where = raw.id() + " (" + raw.pack() + ")";
		final JsonElement root;
		try {
			root = JsonParser.parseString(raw.text());
		} catch (JsonParseException exception) {
			problems.add(where + ": not valid JSON: " + exception.getMessage());
			return null;
		}

		if (!(root instanceof JsonObject object)) {
			problems.add(where + ": must be an object");
			return null;
		}

		final Reader reader = new Reader(where, outline, problems);
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			if ((outline ? FILE_KEYS : DATA_FILE_KEYS).contains(entry.getKey())) continue;

			final boolean drawn = !outline && entry.getKey().equals("shape");
			problems.add(where + ": unknown field \"" + entry.getKey() + "\"" + (drawn ? "; shape files give a \"selection\" and a \"collision\"" : ""));
		}

		final List<String> blocks = reader.blocks(object.get("blocks"));
		final Spec shape = outline && object.has("shape")
			? reader.spec(object.get("shape"), "shape", true)
			: null;
		final Spec selection = !object.has("selection")
			? null
			: outline
				? reader.selection(object.get("selection"), "selection")
				: reader.spec(object.get("selection"), "selection", false);
		final Spec collision = !outline && object.has("collision")
			? reader.spec(object.get("collision"), "collision", true)
			: null;
		final Spec body = !outline && object.has("body")
			? reader.spec(object.get("body"), "body", true)
			: null;
		final Spec surface = !outline && object.has("surface")
			? reader.spec(object.get("surface"), "surface", true)
			: null;
		final Boolean randomOffset = object.has("random_offset")
			? reader.flag(object.get("random_offset"), "random_offset")
			: null;
		final Boolean clientSelections = !outline && object.has("client_selections")
			? reader.flag(object.get("client_selections"), "client_selections")
			: null;
		final List<Case> cases = object.has("cases")
			? reader.cases(object.get("cases"))
			: List.of();
		final List<Connection> connections = outline && object.has("connect")
			? reader.connections(object.get("connect"))
			: List.of();
		final boolean shaped = shape != null
			|| selection != null
			|| collision != null
			|| body != null
			|| surface != null
			|| !cases.isEmpty()
			|| !connections.isEmpty();
		final boolean asked = object.has("shape")
			|| object.has("selection")
			|| object.has("collision")
			|| object.has("body")
			|| object.has("surface")
			|| object.has("cases")
			|| object.has("connect")
			|| object.has("client_selections");
		final boolean everyBlock = !outline
			&& !object.has("blocks")
			&& object.has("client_selections")
			&& !object.has("selection")
			&& !object.has("collision")
			&& !object.has("body")
			&& !object.has("surface")
			&& !object.has("cases");

		if (blocks.isEmpty() && !everyBlock) problems.add(where + ": \"blocks\" names no blocks");
		if (!asked) {
			problems.add(
				where + ": needs " + (
					outline ?
						"\"shape\", \"selection\", \"cases\" or \"connect\""
						: "\"selection\", \"collision\", \"body\", \"surface\", \"cases\" or \"client_selections\""
				)
			);
		}

		if (blocks.isEmpty() && !everyBlock || !shaped && clientSelections == null) return null;
		return new File(
			raw.id(), raw.pack(), List.copyOf(blocks), shape, selection, collision, body, surface,
			randomOffset == Boolean.TRUE, List.copyOf(cases), List.copyOf(connections), clientSelections
		);
	}

	public enum Kind {
		OUTLINE,
		COLLISION,
		INTERACTION,
		FULL,
		EMPTY,
		SELECTION,
		SAME
	}

	public enum Turn {
		NONE,
		OPPOSITE,
		CLOCKWISE,
		COUNTERCLOCKWISE
	}

	public sealed interface Spec permits Named, Boxes, Union {}

	public record Named(Kind kind) implements Spec {}

	/**
	 * @param boxes the boxes, in block units
	 * @param pivot the point the boxes turn around, in block units
	 */
	public record Boxes(List<AABB> boxes, Angle x, Angle y, Angle z, double[] pivot) implements Spec {}

	public record Union(List<Spec> parts) implements Spec {}

	/**
	 * An angle in degrees, fixed or read from a property of the block state.
	 *
	 * @param step degrees per value of an integer property, or NaN for a full turn split evenly between its values
	 */
	public record Angle(double degrees, @Nullable String property, double step) {
		public static final Angle ZERO = new Angle(0D, null, Double.NaN);

		public double resolve(BlockState state) {
			if (this.property == null) return this.degrees;

			final Property<?> property = state.getBlock().getStateDefinition().getProperty(this.property);
			if (property instanceof IntegerProperty integer) {
				final List<Integer> values = integer.getPossibleValues();
				final double step = Double.isNaN(this.step) ? 360D / values.size() : this.step;
				return this.degrees + (state.getValue(integer) - values.getFirst()) * step;
			} else if (property instanceof EnumProperty<?> enumProperty && state.getValue(enumProperty) instanceof Direction direction && direction.getAxis().isHorizontal()) {
				return this.degrees + (direction.toYRot() + 180D) % 360D;
			}

			return this.degrees;
		}
	}

	public record Case(
		@Nullable StatePropertiesPredicate when,
		@Nullable Spec shape,
		@Nullable Spec selection,
		@Nullable Spec collision,
		@Nullable Spec body,
		@Nullable Spec surface,
		@Nullable Boolean randomOffset
	) {
		private boolean matches(BlockState state) {
			return this.when == null || this.when.matches(state);
		}
	}

	public record Connection(@Nullable StatePropertiesPredicate when, @Nullable Direction direction, @Nullable String property, Turn turn) {
		@Nullable
		public Direction resolve(BlockState state) {
			if (this.when != null && !this.when.matches(state)) return null;

			Direction direction = this.direction;
			if (direction == null) {
				final Property<?> property = this.property == null ? null : state.getBlock().getStateDefinition().getProperty(this.property);
				if (!(property instanceof EnumProperty<?> enumProperty) || !(state.getValue(enumProperty) instanceof Direction value)) return null;
				direction = value;
			}

			return switch (this.turn) {
				case NONE -> direction;
				case OPPOSITE -> direction.getOpposite();
				case CLOCKWISE -> direction.getAxis().isHorizontal() ? direction.getClockWise() : null;
				case COUNTERCLOCKWISE -> direction.getAxis().isHorizontal() ? direction.getCounterClockWise() : null;
			};
		}
	}

	/**
	 * A parsed shape or outline file. Each value comes from the first matching case that sets it, falling back to the file's own.
	 *
	 * @param blocks block ids and {@code #}tags; empty for a file that only locks selections
	 * @param shape outline files only: the drawn outline
	 * @param selection the shape the block is aimed at by; {@link Kind#SAME} in outline files for the outline itself
	 * @param clientSelections shape files only: whether resource packs may change these blocks' selections, or every block's when none are named
	 */
	public record File(
		Identifier id,
		String pack,
		List<String> blocks,
		@Nullable Spec shape,
		@Nullable Spec selection,
		@Nullable Spec collision,
		@Nullable Spec body,
		@Nullable Spec surface,
		boolean randomOffset,
		List<Case> cases,
		List<Connection> connections,
		@Nullable Boolean clientSelections
	) {
		public @Nullable Spec shapeFor(BlockState state) {
			for (Case entry : this.cases) {
				if (entry.shape() != null && entry.matches(state)) return entry.shape();
			}
			return this.shape;
		}

		public @Nullable Spec selectionFor(BlockState state) {
			for (Case entry : this.cases) {
				if (entry.selection() != null && entry.matches(state)) return entry.selection();
			}
			return this.selection;
		}

		public @Nullable Spec collisionFor(BlockState state) {
			for (Case entry : this.cases) {
				if (entry.collision() != null && entry.matches(state)) return entry.collision();
			}
			return this.collision;
		}

		public @Nullable Spec bodyFor(BlockState state) {
			for (Case entry : this.cases) {
				if (entry.body() != null && entry.matches(state)) return entry.body();
			}
			return this.body;
		}

		public @Nullable Spec surfaceFor(BlockState state) {
			for (Case entry : this.cases) {
				if (entry.surface() != null && entry.matches(state)) return entry.surface();
			}
			return this.surface;
		}

		public boolean randomOffsetFor(BlockState state) {
			for (Case entry : this.cases) {
				if (entry.randomOffset() != null && entry.matches(state)) return entry.randomOffset();
			}
			return this.randomOffset;
		}
	}

	public record RawFile(Identifier id, String pack, String text) {
		public static final StreamCodec<ByteBuf, RawFile> STREAM_CODEC = StreamCodec.composite(
			Identifier.STREAM_CODEC, RawFile::id,
			ByteBufCodecs.STRING_UTF8, RawFile::pack,
			ByteBufCodecs.stringUtf8(1 << 20), RawFile::text,
			RawFile::new
		);
	}

	private record Reader(String where, boolean outline, List<String> problems) {
		private List<String> blocks(@Nullable JsonElement element) {
			if (element == null) return Collections.emptyList();

			final List<String> blocks = new ArrayList<>();
			final JsonArray entries;
			if (element instanceof JsonArray array) {
				entries = array;
			} else {
				entries = new JsonArray();
				entries.add(element);
			}

			for (int i = 0; i < entries.size(); i++) {
				final JsonElement entry = entries.get(i);
				if (!(entry instanceof JsonPrimitive primitive) || !primitive.isString()) {
					this.problem("blocks[" + i + "]", "must be a block id or a #tag");
					continue;
				}

				final String name = primitive.getAsString();
				if (Identifier.tryParse(name.startsWith("#") ? name.substring(1) : name) == null) {
					this.problem("blocks[" + i + "]", "\"" + name + "\" is not a valid id");
					continue;
				}

				blocks.add(name);
			}

			return blocks;
		}

		private List<Case> cases(JsonElement element) {
			if (!(element instanceof JsonArray array)) {
				this.problem("cases", "must be a list");
				return Collections.emptyList();
			}

			final List<Case> cases = new ArrayList<>();
			for (int i = 0; i < array.size(); i++) {
				final String path = "cases[" + i + "]";
				if (!(array.get(i) instanceof JsonObject entry)) {
					this.problem(path, "must be an object");
					continue;
				}

				for (String key : entry.keySet()) {
					if (!(this.outline ? CASE_KEYS : DATA_CASE_KEYS).contains(key)) this.problem(path, "unknown field \"" + key + "\"");
				}
				final Optional<StatePropertiesPredicate> read = this.when(entry.get("when"), path);
				if (read == null) continue;
				final StatePropertiesPredicate when = read.orElse(null);
				final Spec shape = this.outline && entry.has("shape")
					? this.spec(entry.get("shape"), path + ".shape", true)
					: null;
				final Spec selection = !entry.has("selection")
					? null
					: this.outline
						? this.selection(entry.get("selection"), path + ".selection")
						: this.spec(entry.get("selection"), path + ".selection", false);
				final Spec collision = !this.outline && entry.has("collision")
					? this.spec(entry.get("collision"), path + ".collision", true)
					: null;
				final Spec body = !this.outline && entry.has("body")
					? this.spec(entry.get("body"), path + ".body", true)
					: null;
				final Spec surface = !this.outline && entry.has("surface")
					? this.spec(entry.get("surface"), path + ".surface", true)
					: null;
				final Boolean randomOffset = entry.has("random_offset")
					? this.flag(entry.get("random_offset"), path + ".random_offset")
					: null;

				if (shape == null
					&& selection == null
					&& collision == null
					&& body == null
					&& surface == null
					&& randomOffset == null
				) {
					if (!entry.has("shape")
						&& !entry.has("selection")
						&& !entry.has("collision")
						&& !entry.has("body")
						&& !entry.has("surface")
						&& !entry.has("random_offset")
					) {
						this.problem(
							path,
							"needs "
								+ (
									this.outline
										? "a \"shape\", a \"selection\""
										: "a \"selection\", a \"collision\", a \"body\", a \"surface\""
								)
								+ " or \"random_offset\""
						);
					}
					continue;
				}
				cases.add(new Case(when, shape, selection, collision, body, surface, randomOffset));
			}

			return cases;
		}

		private @Nullable Spec selection(JsonElement element, String path) {
			if (element instanceof JsonPrimitive primitive && primitive.isString()) {
				final String name = primitive.getAsString().toLowerCase(Locale.ROOT);
				if (name.equals("same")) return new Named(Kind.SAME);
				if (name.equals("selection")) {
					this.problem(path, "the selection can't be the selection itself; \"same\" takes the outline's own shape");
					return null;
				}
			}

			return this.spec(element, path, false);
		}

		private @Nullable Boolean flag(JsonElement element, String path) {
			if (element instanceof JsonPrimitive primitive && primitive.isBoolean()) return primitive.getAsBoolean();
			this.problem(path, "must be true or false");
			return null;
		}

		private List<Connection> connections(JsonElement element) {
			if (!(element instanceof JsonArray array)) {
				this.problem("connect", "must be a list");
				return Collections.emptyList();
			}

			final List<Connection> connections = new ArrayList<>();
			for (int i = 0; i < array.size(); i++) {
				final String path = "connect[" + i + "]";
				if (!(array.get(i) instanceof JsonObject entry)) {
					this.problem(path, "must be an object");
					continue;
				}

				final Optional<StatePropertiesPredicate> read = this.when(entry.get("when"), path);
				if (read == null) continue;

				final StatePropertiesPredicate when = read.orElse(null);
				final JsonElement to = entry.get("to");
				if (to instanceof JsonPrimitive primitive && primitive.isString()) {
					final Direction direction = Direction.byName(primitive.getAsString().toLowerCase(Locale.ROOT));
					if (direction == null) {
						this.problem(path + ".to", "\"" + primitive.getAsString() + "\" is not a direction");
						continue;
					}

					connections.add(new Connection(when, direction, null, Turn.NONE));
				} else if (to instanceof JsonObject object && object.get("property") instanceof JsonPrimitive property && property.isString()) {
					Turn turn = Turn.NONE;
					if (object.has("turn")) {
						try {
							turn = Turn.valueOf(object.get("turn").getAsString().toUpperCase(Locale.ROOT));
						} catch (RuntimeException exception) {
							this.problem(path + ".to.turn", "must be opposite, clockwise or counterclockwise");
							continue;
						}
					}

					connections.add(new Connection(when, null, property.getAsString(), turn));
				} else {
					this.problem(path + ".to", "must be a direction or {\"property\": ..., \"turn\": ...}");
				}
			}
			return connections;
		}

		/**
		 * @return empty when there is no {@code when}, or null if it can't be read
		 */
		private @Nullable Optional<StatePropertiesPredicate> when(@Nullable JsonElement element, String path) {
			if (element == null) return Optional.empty();

			final DataResult<StatePropertiesPredicate> read = StatePropertiesPredicate.CODEC.parse(JsonOps.INSTANCE, element);
			if (read.error().isPresent()) {
				this.problem(path + ".when", read.error().get().message() + "; the entry is left out");
				return null;
			}

			return read.result();
		}

		private @Nullable Spec spec(JsonElement element, String path, boolean selectable) {
			if (element instanceof JsonPrimitive primitive && primitive.isString()) {
				final String name = primitive.getAsString().toLowerCase(Locale.ROOT);
				for (Kind kind : Kind.values()) {
					if (!kind.name().toLowerCase(Locale.ROOT).equals(name)) continue;

					if (kind == Kind.SAME) {
						this.problem(path, "\"same\" is only for the \"selection\" of outline files");
						return null;
					}

					if (kind == Kind.SELECTION && !selectable) {
						this.problem(path, "a selection can't be made of the selection itself");
						return null;
					}

					return new Named(kind);
				}
				this.problem(
					path,
					"\"" + primitive.getAsString() + "\" is not a shape (outline, collision, interaction, full, empty" + (selectable ? ", selection" : "") + ")"
				);
				return null;
			}

			if (element instanceof JsonArray array) return this.boxes(array, null, path);

			if (!(element instanceof JsonObject object)) {
				this.problem(path, "must be a shape name, a list of boxes or an object");
				return null;
			}

			if (object.has("union")) {
				for (String key : object.keySet()) {
					if (!key.equals("union")) this.problem(path, "\"" + key + "\" is ignored beside \"union\"");
				}

				if (!(object.get("union") instanceof JsonArray parts)) {
					this.problem(path + ".union", "must be a list of shapes");
					return null;
				}

				final List<Spec> specs = new ArrayList<>();
				for (int i = 0; i < parts.size(); i++) {
					final Spec part = this.spec(parts.get(i), path + ".union[" + i + "]", selectable);
					if (part != null) specs.add(part);
				}
				return specs.isEmpty() ? null : new Union(List.copyOf(specs));
			}

			if (object.get("boxes") instanceof JsonArray boxes) return this.boxes(boxes, object, path);
			this.problem(path, "an object shape needs \"boxes\" or \"union\"");
			return null;
		}

		private @Nullable Spec boxes(JsonArray array, @Nullable JsonObject object, String path) {
			final String boxesPath = object == null ? path : path + ".boxes";
			final List<AABB> boxes = new ArrayList<>();
			for (int i = 0; i < array.size(); i++) {
				final double[] box = this.numbers(array.get(i), 6, boxesPath + "[" + i + "]");
				if (box == null) continue;
				if (box[0] == box[3] || box[1] == box[4] || box[2] == box[5]) {
					this.problem(boxesPath + "[" + i + "]", "has no volume");
					continue;
				}
				boxes.add(new AABB(box[0] / 16D, box[1] / 16D, box[2] / 16D, box[3] / 16D, box[4] / 16D, box[5] / 16D));
			}

			if (boxes.isEmpty()) {
				this.problem(boxesPath, "has no boxes");
				return null;
			}

			Angle x = Angle.ZERO;
			Angle y = Angle.ZERO;
			Angle z = Angle.ZERO;
			double[] pivot = {0.5D, 0.5D, 0.5D};
			if (object != null) {
				x = this.angle(object.get("x"), path + ".x");
				y = this.angle(object.get("y"), path + ".y");
				z = this.angle(object.get("z"), path + ".z");

				if (object.has("pivot")) {
					final double[] read = this.numbers(object.get("pivot"), 3, path + ".pivot");
					if (read != null) pivot = new double[]{read[0] / 16D, read[1] / 16D, read[2] / 16D};
				}

				for (String key : object.keySet()) {
					if (!BOX_KEYS.contains(key)) this.problem(path, "unknown field \"" + key + "\"");
				}
			}

			return new Boxes(List.copyOf(boxes), x, y, z, pivot);
		}

		private Angle angle(@Nullable JsonElement element, String path) {
			if (element == null) return Angle.ZERO;

			if (element instanceof JsonPrimitive primitive && primitive.isNumber()) {
				if (Double.isFinite(primitive.getAsDouble())) return new Angle(primitive.getAsDouble(), null, Double.NaN);
				this.problem(path, "must be a finite number of degrees");
				return Angle.ZERO;
			}

			if (element instanceof JsonObject object && object.get("property") instanceof JsonPrimitive property && property.isString()) {
				final double step = object.get("step") instanceof JsonPrimitive value && value.isNumber() ? value.getAsDouble() : Double.NaN;
				final double offset = object.get("offset") instanceof JsonPrimitive value && value.isNumber() ? value.getAsDouble() : 0D;
				if (Double.isInfinite(step) || !Double.isFinite(offset)) {
					this.problem(path, "\"step\" and \"offset\" must be finite numbers");
					return Angle.ZERO;
				}

				return new Angle(offset, property.getAsString(), step);
			}

			this.problem(path, "must be degrees or {\"property\": ..., \"step\": ..., \"offset\": ...}");
			return Angle.ZERO;
		}

		private double @Nullable [] numbers(JsonElement element, int count, String path) {
			if (!(element instanceof JsonArray array) || array.size() != count) {
				this.problem(path, "must be a list of " + count + " numbers");
				return null;
			}

			final double[] numbers = new double[count];
			for (int i = 0; i < count; i++) {
				if (!(array.get(i) instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
					this.problem(path, "must be a list of " + count + " numbers");
					return null;
				}

				numbers[i] = primitive.getAsDouble();
				if (!Double.isFinite(numbers[i])) {
					this.problem(path, "must be a list of " + count + " finite numbers");
					return null;
				}
			}
			return numbers;
		}

		private void problem(String path, String message) {
			this.problems.add(this.where + ": " + path + ": " + message);
		}
	}
}
