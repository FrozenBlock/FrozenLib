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

package net.frozenblock.lib.block.api.shape.definition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.PrimitiveCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Boxes in block units, turned about their pivot (the block's center unless set): about z first, then x, then y. Positive y
 * angles turn clockwise seen from above. Files and the builders give boxes and pivots in pixels.
 */
public record BoxShapeDefinition(
	List<Box> boxes,
	Optional<Angle> xAngle,
	Optional<Angle> yAngle,
	Optional<Angle> zAngle,
	Optional<Vec3> pivot
) implements ShapeDefinition {
	private static final Vec3 DEFAULT_PIVOT = Vec3.atCenterOf(BlockPos.ZERO);
	private static final Codec<Double> NUMBER = new PrimitiveCodec<>() {
		@Override
		public <T> DataResult<Double> read(DynamicOps<T> ops, T input) {
			return ops.getNumberValue(input).flatMap(number -> Double.isFinite(number.doubleValue())
				? DataResult.success(number.doubleValue())
				: DataResult.error(() -> "Not a finite number: " + number)
			);
		}

		@Override
		public <T> T write(DynamicOps<T> ops, Double value) {
			return value == Math.rint(value) && Math.abs(value) < 1.0E15D
				? ops.createLong(value.longValue())
				: ops.createDouble(value);
		}
	};
	private static final Codec<List<Box>> BOXES = FormatCodecs.nonEmptyList(Box.CODEC.listOf());
	private static final Codec<Vec3> PIVOT = FormatCodecs.checked(
		NUMBER.listOf(),
		pixels -> pixels.size() == 3
			? DataResult.success(new Vec3(pixels.get(0) / 16D, pixels.get(1) / 16D, pixels.get(2) / 16D))
			: DataResult.error(() -> "A pivot needs 3 numbers, not " + pixels.size()),
		pivot -> List.of(pivot.x * 16D, pivot.y * 16D, pivot.z * 16D)
	);
	public static final MapCodec<BoxShapeDefinition> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		BOXES.fieldOf("boxes").forGetter(BoxShapeDefinition::boxes),
		Angle.CODEC.optionalFieldOf("x").forGetter(BoxShapeDefinition::xAngle),
		Angle.CODEC.optionalFieldOf("y").forGetter(BoxShapeDefinition::yAngle),
		Angle.CODEC.optionalFieldOf("z").forGetter(BoxShapeDefinition::zAngle),
		PIVOT.optionalFieldOf("pivot").forGetter(BoxShapeDefinition::pivot)
	).apply(instance, BoxShapeDefinition::new));
	static final Codec<ShapeDefinition> SHORT = FormatCodecs.upcast(MAP_CODEC.codec(), BoxShapeDefinition.class);
	static final Codec<ShapeDefinition> LIST = FormatCodecs.upcast(BOXES.xmap(BoxShapeDefinition::of, BoxShapeDefinition::boxes), BoxShapeDefinition.class);

	public BoxShapeDefinition {
		boxes = List.copyOf(boxes);
	}

	/**
	 * @return a box from its corners, in pixels from 0 to 16 across the block
	 */
	public static BoxShapeDefinition box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		return of(List.of(Box.of(new AABB(minX / 16D, minY / 16D, minZ / 16D, maxX / 16D, maxY / 16D, maxZ / 16D))));
	}

	public static BoxShapeDefinition of(VoxelShape shape) {
		final List<Box> boxes = new ArrayList<>();
		for (AABB box : shape.toAabbs()) {
			boxes.add(new Box(round(box.minX), round(box.minY), round(box.minZ), round(box.maxX), round(box.maxY), round(box.maxZ)));
		}
		return of(boxes);
	}

	public BoxShapeDefinition and(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		final List<Box> boxes = new ArrayList<>(this.boxes);
		boxes.addAll(box(minX, minY, minZ, maxX, maxY, maxZ).boxes());
		return new BoxShapeDefinition(boxes, this.xAngle, this.yAngle, this.zAngle, this.pivot);
	}

	public BoxShapeDefinition turnX(Angle angle) {
		return new BoxShapeDefinition(this.boxes, Optional.of(angle), this.yAngle, this.zAngle, this.pivot);
	}

	public BoxShapeDefinition turnX(double degrees) {
		return this.turnX(Angle.ofRotation(degrees));
	}

	public BoxShapeDefinition turnY(Angle angle) {
		return new BoxShapeDefinition(this.boxes, this.xAngle, Optional.of(angle), this.zAngle, this.pivot);
	}

	public BoxShapeDefinition turnY(double degrees) {
		return this.turnY(Angle.ofRotation(degrees));
	}

	public BoxShapeDefinition turnZ(Angle angle) {
		return new BoxShapeDefinition(this.boxes, this.xAngle, this.yAngle, Optional.of(angle), this.pivot);
	}

	public BoxShapeDefinition turnZ(double degrees) {
		return this.turnZ(Angle.ofRotation(degrees));
	}

	public BoxShapeDefinition pivot(double x, double y, double z) {
		return new BoxShapeDefinition(this.boxes, this.xAngle, this.yAngle, this.zAngle, Optional.of(new Vec3(x / 16D, y / 16D, z / 16D)));
	}

	@Override
	public MapCodec<? extends ShapeDefinition> codec() {
		return MAP_CODEC;
	}

	@Override
	public ShapeGetter compile(
		BlockState state,
		ShapeGetter.Role role,
		BiFunction<Object, Supplier<ShapeGetter>, ShapeGetter> getFromCacheOrCreate,
		Consumer<String> onBlockStatePropertyMissing
	) {
		final double xAngle = Angle.tryResolve(this.xAngle, state, onBlockStatePropertyMissing);
		final double yAngle = Angle.tryResolve(this.yAngle, state, onBlockStatePropertyMissing);
		final double zAngle = Angle.tryResolve(this.zAngle, state, onBlockStatePropertyMissing);
		return getFromCacheOrCreate.apply(
			new Key(this, xAngle, yAngle, zAngle, role),
			() -> ShapeGetter.fixed(BlockShapes.getVoxelShapeFromBoxDefinition(this, xAngle, yAngle, zAngle), role, false)
		);
	}

	/**
	 * @return the point the boxes turn around, in block units
	 */
	public Vec3 pivotPoint() {
		return this.pivot.orElse(DEFAULT_PIVOT);
	}

	boolean isBare() {
		return this.xAngle.isEmpty() && this.yAngle.isEmpty() && this.zAngle.isEmpty() && this.pivot.isEmpty();
	}

	private static BoxShapeDefinition of(List<Box> boxes) {
		return new BoxShapeDefinition(boxes, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
	}

	private static double round(double blocks) {
		return Math.round(blocks * 16D * 100000D) / 100000D / 16D;
	}

	public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		public static final Codec<Box> CODEC = FormatCodecs.checked(NUMBER.listOf(), Box::read, Box::write);

		public static Box of(AABB aabb) {
			return new Box(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
		}

		public AABB toAABB() {
			return new AABB(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
		}

		private static DataResult<Box> read(List<Double> pixels) {
			if (pixels.size() != 6) return DataResult.error(() -> "A box needs 6 numbers, not " + pixels.size());
			final AABB box = new AABB(
				pixels.get(0) / 16D, pixels.get(1) / 16D, pixels.get(2) / 16D,
				pixels.get(3) / 16D, pixels.get(4) / 16D, pixels.get(5) / 16D
			);
			return box.getXsize() == 0D || box.getYsize() == 0D || box.getZsize() == 0D
				? DataResult.error(() -> "The box " + pixels + " has no volume")
				: DataResult.success(of(box));
		}

		private static List<Double> write(Box box) {
			return List.of(box.minX * 16D, box.minY * 16D, box.minZ * 16D, box.maxX * 16D, box.maxY * 16D, box.maxZ * 16D);
		}
	}

	/**
	 * A turn in degrees, fixed or following a block state property.
	 *
	 * @param baseRotation The degrees to turn by, or to add to what the property gives.
	 * @param rotationPropertyName The name of the {@link Property} (an Integer, Direction, or Axis property) to turn with if present.
	 * @param rotationPerProperty The degrees per value of an Integer property; a full turn split evenly between its values if absent.
	 */
	public record Angle(double baseRotation, Optional<String> rotationPropertyName, Optional<Double> rotationPerProperty) {
		private static final double MAX_ROTATION = 360D;
		private static final double DEFAULT_ROTATION = 0D;
		private static final Codec<Angle> FIXED = NUMBER.xmap(Angle::ofRotation, Angle::baseRotation);
		private static final Codec<Angle> BY_PROPERTY = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("property").forGetter(angle -> angle.rotationPropertyName.orElseThrow()),
			NUMBER.optionalFieldOf("step").forGetter(Angle::rotationPerProperty),
			NUMBER.optionalFieldOf("offset", DEFAULT_ROTATION).forGetter(Angle::baseRotation)
		).apply(instance, (property, step, offset) -> new Angle(offset, Optional.of(property), step)));
		public static final Codec<Angle> CODEC = FormatCodecs.byInput(
			input -> input.asNumber().isSuccess() ? FIXED : BY_PROPERTY,
			angle -> angle.rotationPropertyName.isPresent() ? BY_PROPERTY : FIXED
		);

		public static Angle ofRotation(double baseRotation) {
			return new Angle(baseRotation, Optional.empty(), Optional.empty());
		}

		public static Angle ofPropertyRotation(Property<Integer> rotationProperty, double rotationPerProperty) {
			return new Angle(DEFAULT_ROTATION, Optional.of(rotationProperty.getName()), Optional.of(rotationPerProperty));
		}

		public static Angle ofDirectionalRotation(Property<Direction> rotationProperty) {
			return new Angle(DEFAULT_ROTATION, Optional.of(rotationProperty.getName()), Optional.empty());
		}

		public static Angle ofAxisRotation(Property<Direction.Axis> rotationProperty) {
			return new Angle(DEFAULT_ROTATION, Optional.of(rotationProperty.getName()), Optional.empty());
		}

		/**
		 * An integer property such as a sign's {@code rotation} turns by a full turn split evenly between its values, unless given
		 * a step. A horizontal direction property turns boxes written facing north to face it.
		 */
		public static Angle of(Property<?> property) {
			return new Angle(DEFAULT_ROTATION, Optional.of(property.getName()), Optional.empty());
		}

		public Angle step(double degrees) {
			if (this.rotationPropertyName.isEmpty()) throw new IllegalStateException("Only property angles have a step");
			return new Angle(this.baseRotation, this.rotationPropertyName, Optional.of(degrees));
		}

		public Angle offset(double degrees) {
			return new Angle(this.baseRotation + degrees, this.rotationPropertyName, this.rotationPerProperty);
		}

		static double tryResolve(Optional<Angle> angle, BlockState state, Consumer<String> onBlockStatePropertyMissing) {
			return angle.map(value -> value.resolve(state, onBlockStatePropertyMissing)).orElse(Angle.DEFAULT_ROTATION);
		}

		public double resolve(BlockState state, Consumer<String> onPropertyMissing) {
			if (this.rotationPropertyName.isEmpty()) return this.baseRotation;

			final @Nullable Property<?> property = state.getBlock().getStateDefinition().getProperty(this.rotationPropertyName.get());
			switch (property) {
				case null -> {
					onPropertyMissing.accept(this.rotationPropertyName.get());
					return this.baseRotation;
				}
				case IntegerProperty integerProperty -> {
					final List<Integer> values = integerProperty.getPossibleValues();
					final double rotationStep = this.rotationPerProperty.orElseGet(() -> MAX_ROTATION / values.size());
					return this.baseRotation + ((state.getValue(integerProperty) - values.getFirst()) * rotationStep);
				}
				case EnumProperty<?> enumProperty -> {
					@Nullable Direction direction = null;

					final Object value = state.getValue(enumProperty);
					if (value instanceof Direction facing && facing.getAxis().isHorizontal()) {
						direction = facing;
					} else if (value instanceof Direction.Axis axis && axis.isHorizontal()) {
						direction = axis.getPositive();
					}

					if (direction != null) {
						return this.baseRotation + ((direction.toYRot() + 180D) % 360D);
					} else {
						break;
					}
				}
				default -> {}
			}

			return this.baseRotation;
		}
	}

	private record Key(BoxShapeDefinition definition, double xAngle, double yAngle, double zAngle, ShapeGetter.Role role) {
		@Override
		public boolean equals(Object object) {
			return object instanceof Key other
				&& other.definition == this.definition
				&& other.xAngle == this.xAngle
				&& other.yAngle == this.yAngle
				&& other.zAngle == this.zAngle
				&& other.role == this.role;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(this.definition) * 31
				+ Double.hashCode(this.xAngle) * 17
				+ Double.hashCode(this.yAngle) * 13
				+ Double.hashCode(this.zAngle) * 7
				+ this.role.ordinal();
		}
	}
}
