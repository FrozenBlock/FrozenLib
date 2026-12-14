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
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.BlockShapeCompilerHelper;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Util;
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
	Vec3 pivot
) implements ShapeDefinition {
	private static final double BLOCK_SHAPE_COORDINATE_SCALE = 16D;
	private static final double BLOCK_SHAPE_TO_WORLD_COORDINATE_SCALE = 1D / BLOCK_SHAPE_COORDINATE_SCALE;
	private static final double MIN_COORDINATE = -BLOCK_SHAPE_COORDINATE_SCALE;
	private static final double MAX_COORDINATE = BLOCK_SHAPE_COORDINATE_SCALE * 2D;
	private static final Vec3 DEFAULT_PIVOT = Vec3.atCenterOf(BlockPos.ZERO);
	private static final Codec<Vec3> PIVOT_CODEC = Codec.doubleRange(MIN_COORDINATE, MAX_COORDINATE)
		.listOf()
		.comapFlatMap(
			input -> Util.fixedSize(input, 3)
				.map(doubles -> new Vec3(doubles.get(0), doubles.get(1), doubles.get(2))),
			pos -> List.of(pos.x(), pos.y(), pos.z())
		).flatComapMap(
			pivot -> pivot,
			pivot -> DataResult.success(pivot.scale(BLOCK_SHAPE_TO_WORLD_COORDINATE_SCALE))
		);
	public static final MapCodec<BoxShapeDefinition> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		Box.COMPACT_LIST_CODEC.fieldOf("boxes").forGetter(BoxShapeDefinition::boxes),
		Angle.CODEC.optionalFieldOf("x").forGetter(BoxShapeDefinition::xAngle),
		Angle.CODEC.optionalFieldOf("y").forGetter(BoxShapeDefinition::yAngle),
		Angle.CODEC.optionalFieldOf("z").forGetter(BoxShapeDefinition::zAngle),
		PIVOT_CODEC.optionalFieldOf("pivot", DEFAULT_PIVOT).forGetter(BoxShapeDefinition::pivot)
	).apply(instance, BoxShapeDefinition::new));

	public BoxShapeDefinition {
		boxes = List.copyOf(boxes);
	}

	/**
	 * @return A Box from its corners, defined in pixels from 0 to 16 across the Block.
	 */
	public static BoxShapeDefinition box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		return of(new Box(minX, minY, minZ, maxX, maxY, maxZ));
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

	public BoxShapeDefinition turnedX(Angle angle) {
		return new BoxShapeDefinition(this.boxes, Optional.of(angle), this.yAngle, this.zAngle, this.pivot);
	}

	public BoxShapeDefinition turnedX(double degrees) {
		return this.turnedX(Angle.ofRotation(degrees));
	}

	public BoxShapeDefinition turnedY(Angle angle) {
		return new BoxShapeDefinition(this.boxes, this.xAngle, Optional.of(angle), this.zAngle, this.pivot);
	}

	public BoxShapeDefinition turnedY(double degrees) {
		return this.turnedY(Angle.ofRotation(degrees));
	}

	public BoxShapeDefinition turnedZ(Angle angle) {
		return new BoxShapeDefinition(this.boxes, this.xAngle, this.yAngle, Optional.of(angle), this.pivot);
	}

	public BoxShapeDefinition turnedZ(double degrees) {
		return this.turnedZ(Angle.ofRotation(degrees));
	}

	public BoxShapeDefinition pivoted(double x, double y, double z) {
		return new BoxShapeDefinition(this.boxes, this.xAngle, this.yAngle, this.zAngle, new Vec3(x, y, z));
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
			() -> ShapeGetter.fixed(BlockShapeCompilerHelper.getVoxelShapeFromBoxDefinition(this, xAngle, yAngle, zAngle), role, false)
		);
	}

	/**
	 * @return the point the boxes turn around, in block units
	 */
	public Vec3 getPivot() {
		return this.pivot;
	}

	boolean isBare() {
		return this.xAngle.isEmpty() && this.yAngle.isEmpty() && this.zAngle.isEmpty() && this.pivot.equals(DEFAULT_PIVOT);
	}

	private static BoxShapeDefinition of(List<Box> boxes) {
		return new BoxShapeDefinition(boxes, Optional.empty(), Optional.empty(), Optional.empty(), DEFAULT_PIVOT);
	}

	private static BoxShapeDefinition of(Box box) {
		return new BoxShapeDefinition(List.of(box), Optional.empty(), Optional.empty(), Optional.empty(), DEFAULT_PIVOT);
	}

	private static double round(double blocks) {
		return Math.round(blocks * BLOCK_SHAPE_COORDINATE_SCALE * 100000D) / 100000D / BLOCK_SHAPE_COORDINATE_SCALE;
	}

	public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		private static final double EPSILON = 1.0E-7;
		private static final int ARGUMENT_COUNT = 6;
		private static final Codec<Box> CODEC = Codec.doubleRange(MIN_COORDINATE, MAX_COORDINATE)
			.listOf(ARGUMENT_COUNT, ARGUMENT_COUNT)
			.flatXmap(
				input -> Util.fixedSize(input, ARGUMENT_COUNT)
					.map(doubles -> new Box(doubles.get(0), doubles.get(1), doubles.get(2), doubles.get(3), doubles.get(4), doubles.get(5))),
				box -> DataResult.success(box.toDoubleList())
			).validate(box -> {
				if (box.getXSize() < EPSILON && box.getYSize() < EPSILON && box.getZSize() < EPSILON) {
					return DataResult.error(
						() -> "Box's x, y, and z sizes cannot all be less than " + EPSILON
							+ ", was: [ "
							+ box.getXSize()
							+ ", " + box.getYSize()
							+ ", " + box.getZSize()
							+ " ]"
					);
				}

				if (box.maxX < box.minX) return DataResult.error(() -> "Box's min x cannot be greater than its max x: min[ " + box.minX + " ], max[ " + box.maxX + " ]");
				if (box.maxY < box.minY) return DataResult.error(() -> "Box's min y cannot be greater than its max y: min[ " + box.minY + " ], max[ " + box.maxY + " ]");
				if (box.maxZ < box.minZ) return DataResult.error(() -> "Box's min z cannot be greater than its max z: min[ " + box.minZ + " ], max[ " + box.maxZ + " ]");
				return DataResult.success(box);
			}).flatComapMap(
				box -> box,
				box -> DataResult.success(box.scaled(BLOCK_SHAPE_TO_WORLD_COORDINATE_SCALE))
			);
		private static final Codec<List<Box>> LIST_CODEC = CODEC.listOf(1, Integer.MAX_VALUE);
		private static final Codec<List<Box>> COMPACT_LIST_CODEC = ExtraCodecs.compactListCodec(CODEC, LIST_CODEC);

		public AABB toAABB() {
			return new AABB(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
		}

		private double getXSize() {
			return this.maxX - this.minX;
		}

		private double getYSize() {
			return this.maxY - this.minY;
		}

		private double getZSize() {
			return this.maxZ - this.minZ;
		}

		private List<Double> toDoubleList() {
			return List.of(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
		}

		private Box scaled(double scalar) {
			return new Box(
				this.minX * scalar,
				this.minY * scalar,
				this.minZ * scalar,
				this.maxX * scalar,
				this.maxY * scalar,
				this.maxZ * scalar
			);
		}
	}

	/**
	 * A turn in degrees, fixed or following a block state property.
	 *
	 * @param offset The base offset, in degrees, of the angle.
	 * <p>
	 * This applies irrespective of {@link rotationProperty} and {@link rotationStep}.
	 * @param rotationProperty The name of the {@link Property}
	 * (an {@link IntegerProperty}, {@link Direction} {@link EnumProperty}, or {@link Direction.Axis} {@link EnumProperty})
	 * to rotate with if present.
	 * @param rotationStep How many degrees to rotate by per-{@link IntegerProperty} step.
	 * <p>
	 * If not present, {@link MAX_ROTATION} (split evenly amongst each {@link IntegerProperty} value) will be used instead.
	 */
	public record Angle(double offset, Optional<String> rotationProperty, Optional<Double> rotationStep) {
		private static final double MIN_ROTATION = -360D;
		private static final double MAX_ROTATION = 360D;
		private static final double DEFAULT_ROTATION = 0D;
		private static final Codec<Double> ROTATION_CODEC = Codec.doubleRange(MIN_ROTATION, MAX_ROTATION);
		private static final Codec<Angle> ONLY_OFFSET_CODEC = ROTATION_CODEC.xmap(Angle::ofRotation, Angle::offset);
		private static final Codec<Angle> WITH_PROPERTY_CODEC = RecordCodecBuilder.<Angle>create(instance -> instance.group(
			ROTATION_CODEC.optionalFieldOf("offset", DEFAULT_ROTATION).forGetter(Angle::offset),
			Codec.STRING.optionalFieldOf("property").forGetter(angle -> angle.rotationProperty),
			ROTATION_CODEC.optionalFieldOf("step").forGetter(Angle::rotationStep)
		).apply(instance, Angle::new)).validate(angle -> {
			if (angle.rotationProperty.isEmpty()) return DataResult.error(() -> "Angle's property cannot be empty");
			return DataResult.success(angle);
		});
		public static final Codec<Angle> CODEC = Codec.withAlternative(WITH_PROPERTY_CODEC, ONLY_OFFSET_CODEC);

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
		 * An {@link IntegerProperty} such as {@link net.minecraft.world.level.block.StandingSignBlock#ROTATION ROTATION}
		 * turns by {@link MAX_ROTATION}, split evenly between its values.
		 * <p>
		 * If {@link rotationStep} is present, it will be used per-step instead.
		 * <p>
		 * // FIXME: what? north yRot -> 90, and you're adding 180 so it ends up being 270....
		 * A horizontal {@link Direction} {@link EnumProperty} turns boxes written facing north to face it.
		 */
		public static Angle of(Property<?> property) {
			return new Angle(DEFAULT_ROTATION, Optional.of(property.getName()), Optional.empty());
		}

		public Angle step(double degrees) {
			if (this.rotationProperty.isEmpty()) throw new IllegalStateException("Only property angles have a step");
			return new Angle(this.offset, this.rotationProperty, Optional.of(degrees));
		}

		public Angle offset(double degrees) {
			return new Angle(this.offset + degrees, this.rotationProperty, this.rotationStep);
		}

		static double tryResolve(Optional<Angle> angle, BlockState state, Consumer<String> onBlockStatePropertyMissing) {
			return angle.map(value -> value.resolve(state, onBlockStatePropertyMissing)).orElse(Angle.DEFAULT_ROTATION);
		}

		public double resolve(BlockState state, Consumer<String> onPropertyMissing) {
			if (this.rotationProperty.isEmpty()) return this.offset;

			final @Nullable Property<?> property = state.getBlock().getStateDefinition().getProperty(this.rotationProperty.get());
			switch (property) {
				case null -> {
					onPropertyMissing.accept(this.rotationProperty.get());
					return this.offset;
				}
				case IntegerProperty integerProperty -> {
					final List<Integer> values = integerProperty.getPossibleValues();
					final double rotationStep = this.rotationStep.orElseGet(() -> MAX_ROTATION / values.size());
					return this.offset + ((state.getValue(integerProperty) - values.getFirst()) * rotationStep);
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
						return this.offset + ((direction.toYRot() + 180D) % 360D);
					} else {
						break;
					}
				}
				default -> {}
			}

			return this.offset;
		}
	}

	private record Key(BoxShapeDefinition definition, double xAngle, double yAngle, double zAngle, ShapeGetter.Role role) {
		// FIXME: is this necessary?
		@Override
		public boolean equals(Object object) {
			return object instanceof Key other
				&& other.definition == this.definition
				&& other.xAngle == this.xAngle
				&& other.yAngle == this.yAngle
				&& other.zAngle == this.zAngle
				&& other.role == this.role;
		}

		// FIXME: is this necessary?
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
