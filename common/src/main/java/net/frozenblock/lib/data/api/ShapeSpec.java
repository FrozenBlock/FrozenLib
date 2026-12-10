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
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A shape as block shape and outline files write it: one of vanilla's named shapes, boxes in pixels (turned by any angle) or a
 * union of shapes.
 */
public final class ShapeSpec {
	private static final double[] CENTER = {8D, 8D, 8D};
	public static final ShapeSpec OUTLINE = named("outline");
	public static final ShapeSpec COLLISION = named("collision");
	public static final ShapeSpec INTERACTION = named("interaction");
	public static final ShapeSpec FULL = named("full");
	public static final ShapeSpec EMPTY = named("empty");
	/**
	 * The block's selection, for collisions and outline files' drawn shapes.
	 */
	public static final ShapeSpec SELECTION = named("selection");
	@Nullable
	private final String name;
	private final List<double[]> boxes;
	private final List<ShapeSpec> union;
	@Nullable
	private final Angle x;
	@Nullable
	private final Angle y;
	@Nullable
	private final Angle z;
	private final double[] pivot;

	private ShapeSpec(
		@Nullable String name,
		List<double[]> boxes,
		List<ShapeSpec> union,
		@Nullable Angle x,
		@Nullable Angle y,
		@Nullable Angle z,
		double[] pivot
	) {
		this.name = name;
		this.boxes = boxes;
		this.union = union;
		this.x = x;
		this.y = y;
		this.z = z;
		this.pivot = pivot;
	}

	private static ShapeSpec named(String name) {
		return new ShapeSpec(name, List.of(), List.of(), null, null, null, CENTER);
	}

	/**
	 * @return a box from its corners, in pixels from 0 to 16 across the block
	 */
	public static ShapeSpec box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		return new ShapeSpec(null, List.of(box(new double[]{minX, minY, minZ, maxX, maxY, maxZ})), List.of(), null, null, null, CENTER);
	}

	/**
	 * @return the boxes of a shape in block units, such as one made with {@code Block.box}
	 */
	public static ShapeSpec boxes(VoxelShape shape) {
		final List<double[]> boxes = new ArrayList<>();
		for (AABB box : shape.toAabbs()) {
			boxes.add(box(new double[]{pixels(box.minX), pixels(box.minY), pixels(box.minZ), pixels(box.maxX), pixels(box.maxY), pixels(box.maxZ)}));
		}
		if (boxes.isEmpty()) throw new IllegalArgumentException("The shape has no boxes; use ShapeSpec.EMPTY");
		return new ShapeSpec(null, List.copyOf(boxes), List.of(), null, null, null, CENTER);
	}

	public static ShapeSpec union(ShapeSpec... parts) {
		if (parts.length == 0) throw new IllegalArgumentException("A union needs shapes");
		return new ShapeSpec(null, List.of(), List.of(parts), null, null, null, CENTER);
	}

	public ShapeSpec and(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		final List<double[]> boxes = new ArrayList<>(this.boxed());
		boxes.add(box(new double[]{minX, minY, minZ, maxX, maxY, maxZ}));
		return new ShapeSpec(null, List.copyOf(boxes), List.of(), this.x, this.y, this.z, this.pivot);
	}

	/**
	 * @return these boxes turned about the x axis. Boxes turn about z first, then x, then y.
	 */
	public ShapeSpec turnX(Angle angle) {
		return new ShapeSpec(null, this.boxed(), List.of(), angle, this.y, this.z, this.pivot);
	}

	public ShapeSpec turnX(double degrees) {
		return this.turnX(Angle.degrees(degrees));
	}

	/**
	 * @return these boxes turned about the y axis, clockwise seen from above
	 */
	public ShapeSpec turnY(Angle angle) {
		return new ShapeSpec(null, this.boxed(), List.of(), this.x, angle, this.z, this.pivot);
	}

	public ShapeSpec turnY(double degrees) {
		return this.turnY(Angle.degrees(degrees));
	}

	public ShapeSpec turnZ(Angle angle) {
		return new ShapeSpec(null, this.boxed(), List.of(), this.x, this.y, angle, this.pivot);
	}

	public ShapeSpec turnZ(double degrees) {
		return this.turnZ(Angle.degrees(degrees));
	}

	/**
	 * @return these boxes turning about this point, in pixels. Default the block's center.
	 */
	public ShapeSpec pivot(double x, double y, double z) {
		return new ShapeSpec(null, this.boxed(), List.of(), this.x, this.y, this.z, new double[]{x, y, z});
	}

	private List<double[]> boxed() {
		if (this.boxes.isEmpty()) throw new IllegalStateException("Only boxes can be added to or turned");
		return this.boxes;
	}

	JsonElement toJson() {
		if (this.name != null) return new JsonPrimitive(this.name);
		if (!this.union.isEmpty()) {
			final JsonArray parts = new JsonArray(this.union.size());
			for (ShapeSpec part : this.union) parts.add(part.toJson());
			final JsonObject json = new JsonObject();
			json.add("union", parts);
			return json;
		}
		final JsonArray boxes = new JsonArray(this.boxes.size());
		for (double[] box : this.boxes) boxes.add(numbers(box));
		final boolean centered = this.pivot == CENTER;
		if (this.x == null && this.y == null && this.z == null && centered) return boxes;
		final JsonObject json = new JsonObject();
		json.add("boxes", boxes);
		if (this.x != null) json.add("x", this.x.toJson());
		if (this.y != null) json.add("y", this.y.toJson());
		if (this.z != null) json.add("z", this.z.toJson());
		if (!centered) json.add("pivot", numbers(this.pivot));
		return json;
	}

	private static double[] box(double[] box) {
		for (double value : box) {
			if (!Double.isFinite(value)) throw new IllegalArgumentException("A box's corners must be finite numbers");
		}
		if (box[0] == box[3] || box[1] == box[4] || box[2] == box[5]) throw new IllegalArgumentException("A box needs volume");
		return box;
	}

	private static double pixels(double blocks) {
		return Math.round(blocks * 16D * 100000D) / 100000D;
	}

	private static JsonArray numbers(double[] values) {
		final JsonArray array = new JsonArray(values.length);
		for (double value : values) array.add(FrozenLibJsonProvidewr.number(value));
		return array;
	}

	public static final class Angle {
		private final double degrees;
		@Nullable
		private final String property;
		private final double step;

		private Angle(double degrees, @Nullable String property, double step) {
			this.degrees = degrees;
			this.property = property;
			this.step = step;
		}

		public static Angle degrees(double degrees) {
			if (!Double.isFinite(degrees)) throw new IllegalArgumentException("An angle must be a finite number of degrees");
			return new Angle(degrees, null, Double.NaN);
		}

		/**
		 * An integer property such as a sign's {@code rotation} turns by a full turn split evenly between its values. A
		 * horizontal direction property turns boxes written facing north to face it.
		 */
		public static Angle of(Property<?> property) {
			return new Angle(0D, property.getName(), Double.NaN);
		}

		/**
		 * @return this property angle turning by these degrees per value of its integer property
		 */
		public Angle step(double degrees) {
			if (this.property == null) throw new IllegalStateException("Only property angles have a step");
			if (!Double.isFinite(degrees)) throw new IllegalArgumentException("A step must be a finite number of degrees");
			return new Angle(this.degrees, this.property, degrees);
		}

		public Angle offset(double degrees) {
			if (!Double.isFinite(degrees)) throw new IllegalArgumentException("An offset must be a finite number of degrees");
			return new Angle(this.degrees + degrees, this.property, this.step);
		}

		private JsonElement toJson() {
			if (this.property == null) return FrozenLibJsonProvidewr.number(this.degrees);
			final JsonObject json = new JsonObject();
			json.addProperty("property", this.property);
			if (!Double.isNaN(this.step)) json.add("step", FrozenLibJsonProvidewr.number(this.step));
			if (this.degrees != 0D) json.add("offset", FrozenLibJsonProvidewr.number(this.degrees));
			return json;
		}
	}
}
