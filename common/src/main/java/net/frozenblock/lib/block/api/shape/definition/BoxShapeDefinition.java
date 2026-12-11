package net.frozenblock.lib.block.api.shape.definition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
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

public record BoxShapeDefinition(
	List<Box> boxes,
	Optional<Angle> xAngle,
	Optional<Angle> yAngle,
	Optional<Angle> zAngle,
	Vec3 pivot
) implements ShapeDefinition {
	private static final Vec3 DEFAULT_PIVOT = Vec3.atCenterOf(BlockPos.ZERO);
	public static final MapCodec<BoxShapeDefinition> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		Box.CODEC.listOf().fieldOf("boxes").forGetter(BoxShapeDefinition::boxes),
		Angle.CODEC.optionalFieldOf("x_angle").forGetter(BoxShapeDefinition::xAngle),
		Angle.CODEC.optionalFieldOf("y_angle").forGetter(BoxShapeDefinition::yAngle),
		Angle.CODEC.optionalFieldOf("z_angle").forGetter(BoxShapeDefinition::zAngle),
		Vec3.CODEC.optionalFieldOf("pivot", DEFAULT_PIVOT).forGetter(BoxShapeDefinition::pivot)
	).apply(instance, BoxShapeDefinition::new));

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

	public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		public static final Codec<Box> CODEC = RecordCodecBuilder.<Box>create(instance -> instance.group(
			Codec.DOUBLE.fieldOf("min_x").forGetter(Box::minX),
			Codec.DOUBLE.fieldOf("min_y").forGetter(Box::minY),
			Codec.DOUBLE.fieldOf("min_z").forGetter(Box::minZ),
			Codec.DOUBLE.fieldOf("max_x").forGetter(Box::maxX),
			Codec.DOUBLE.fieldOf("max_y").forGetter(Box::maxY),
			Codec.DOUBLE.fieldOf("max_z").forGetter(Box::maxZ)
		).apply(instance, Box::new)).validate(Box::validate);

		public static Box of(AABB aabb) {
			return new Box(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
		}

		public static List<Box> of(VoxelShape shape) {
			return shape.toAabbs().stream().map(Box::of).toList();
		}

		public AABB toAABB() {
			return new AABB(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
		}

		private static DataResult<Box> validate(Box box) {
			if (box.minX > box.maxX) return DataResult.error(() -> "Box min_x cannot be larger than max_x: " + box.minX + " > " + box.maxX);
			if (box.minY > box.maxY) return DataResult.error(() -> "Box min_y cannot be larger than max_y: " + box.minY + " > " + box.maxY);
			if (box.minZ > box.maxZ) return DataResult.error(() -> "Box min_z cannot be larger than max_z: " + box.minZ + " > " + box.maxZ);
			return DataResult.success(box);
		}
	}

	/**
	 * @param baseRotation The base amount of degrees to rotate along the given axis.
	 * @param rotationPropertyName The name of the {@link Property} (must be an Integer, Direction, or Axis property) to apply further rotation with if present.
	 * @param rotationPerProperty The amount of degrees to apply per-integer if {@code rotationPropertyName} resolves to an Integer property.
	 */
	record Angle(double baseRotation, Optional<String> rotationPropertyName, Optional<Double> rotationPerProperty) {
		private static final double MIN_ROTATION = 0D;
		private static final double MAX_ROTATION = 360D;
		private static final double DEFAULT_ROTATION = MIN_ROTATION;
		public static Codec<Angle> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.doubleRange(MIN_ROTATION, MAX_ROTATION).optionalFieldOf("base_rotation", DEFAULT_ROTATION).forGetter(Angle::baseRotation),
			Codec.STRING.optionalFieldOf("rotation_property").forGetter(Angle::rotationPropertyName),
			Codec.DOUBLE.optionalFieldOf("rotation_per_property").forGetter(Angle::rotationPerProperty)
		).apply(instance, Angle::new));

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

	private record Key(BoxShapeDefinition definition, double xAngle, double yAngle, double zAngle, ShapeGetter.Role role) {}
}
