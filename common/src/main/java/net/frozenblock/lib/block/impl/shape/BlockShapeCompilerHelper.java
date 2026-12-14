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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.api.shape.definition.BoxShapeDefinition;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.mixin.shape.BlockBehaviourAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;

@ApiStatus.Internal
@UtilityClass
public final class BlockShapeCompilerHelper {

	// TODO: completely abolish generations upon making embeds properly data-driven
 	@Deprecated
	public static int generation() {
		return 1;
	}

	public static ShapeGetter compileAndMaybeWrapShape(ShapeDefinition shapeDefinition, BlockState state, Compile compile, boolean supportsRandomOffset) {
		final ShapeGetter getter = compile(shapeDefinition, state, compile);
		return maybeWrapForOffset(getter, state, supportsRandomOffset, compile.compiled());
	}

	public static ShapeGetter maybeWrapForOffset(ShapeGetter getter, BlockState state, boolean supportsRandomOffset, Map<Object, ShapeGetter> compiled) {
		if (!supportsRandomOffset || !state.hasOffsetFunction()) return getter;

		final double horizontal = horizontalOffset(state);
		final double down = downwardOffset(state);
		return compiled.computeIfAbsent(new OffsetKey(getter, horizontal, down), key -> ShapeGetter.offset(getter, horizontal, down));
	}

	public static double horizontalOffset(BlockState state) {
		if (!state.hasOffsetFunction()) return 0D;

		final float max = ((BlockBehaviourAccessor) state.getBlock()).frozenLib$getMaxHorizontalOffset();
		return max >= 0F ? Math.min(0.25D, max) : -max;
	}

	/**
	 * @return the most the random offset moves the block down; negative means up
	 */
	public static double downwardOffset(BlockState state) {
		return state.hasOffsetFunction() ? ((BlockBehaviourAccessor) state.getBlock()).frozenLib$getMaxVerticalOffset() : 0D;
	}

	public static ShapeGetter compile(ShapeDefinition shapeDefinition, BlockState state, Compile compile) {
		final ShapeGetter.Role role = compile.role();
		final Map<Object, ShapeGetter> compiled = compile.compiled();
		if (shapeDefinition.isSpecialCompileCase(state, role)) {
			return shapeDefinition.compileSpecialCase(state, compile);
		} else {
			return shapeDefinition.compile(
				state,
				role,
				(key, shapeGetterSupplier) -> compiled.computeIfAbsent(key, o -> shapeGetterSupplier.get()),
				compile.reportMissingProblem
			);
		}
	}

	public static VoxelShape getVoxelShapeFromBoxDefinition(BoxShapeDefinition boxDefinition, double xAngle, double yAngle, double zAngle) {
		final Matrix3d rotation = new Matrix3d()
			.rotateY(Math.toRadians(-yAngle))
			.rotateX(Math.toRadians(-xAngle))
			.rotateZ(Math.toRadians(-zAngle));
		final Vec3 pivot = boxDefinition.getPivot();
		final double pivotX = pivot.x;
		final double pivotY = pivot.y;
		final double pivotZ = pivot.z;

		if (snap(rotation)) {
			VoxelShape shape = Shapes.empty();
			for (BoxShapeDefinition.Box box : boxDefinition.boxes()) {
				shape = Shapes.or(shape, Shapes.create(new AABB(
					turn(rotation, box.minX(), box.minY(), box.minZ(), pivotX, pivotY, pivotZ, 0),
					turn(rotation, box.minX(), box.minY(), box.minZ(), pivotX, pivotY, pivotZ, 1),
					turn(rotation, box.minX(), box.minY(), box.minZ(), pivotX, pivotY, pivotZ, 2),
					turn(rotation, box.maxX(), box.maxY(), box.maxZ(), pivotX, pivotY, pivotZ, 0),
					turn(rotation, box.maxX(), box.maxY(), box.maxZ(), pivotX, pivotY, pivotZ, 1),
					turn(rotation, box.maxX(), box.maxY(), box.maxZ(), pivotX, pivotY, pivotZ, 2)
				)));
			}
			return shape.optimize();
		}

		final List<OrientedBox> orientedBoxes = new ArrayList<>(boxDefinition.boxes().size());
		for (BoxShapeDefinition.Box box : boxDefinition.boxes()) orientedBoxes.add(OrientedBox.of(box.toAABB(), rotation, pivotX, pivotY, pivotZ, null));
		return OrientedShape.of(orientedBoxes);
	}

	private static double turn(Matrix3d rotation, double x, double y, double z, double pivotX, double pivotY, double pivotZ, int axis) {
		final double dx = x - pivotX;
		final double dy = y - pivotY;
		final double dz = z - pivotZ;
		return switch (axis) {
			case 0 -> pivotX + rotation.m00 * dx + rotation.m10 * dy + rotation.m20 * dz;
			case 1 -> pivotY + rotation.m01 * dx + rotation.m11 * dy + rotation.m21 * dz;
			default -> pivotZ + rotation.m02 * dx + rotation.m12 * dy + rotation.m22 * dz;
		};
	}

	/**
	 * Snaps entries within rounding error of 0 or 1.
	 *
	 * @return whether the rotation keeps boxes axis-aligned
	 */
	private static boolean snap(Matrix3d rotation) {
		rotation.m00 = snap(rotation.m00);
		rotation.m01 = snap(rotation.m01);
		rotation.m02 = snap(rotation.m02);
		rotation.m10 = snap(rotation.m10);
		rotation.m11 = snap(rotation.m11);
		rotation.m12 = snap(rotation.m12);
		rotation.m20 = snap(rotation.m20);
		rotation.m21 = snap(rotation.m21);
		rotation.m22 = snap(rotation.m22);
		return unit(rotation.m00) && unit(rotation.m01) && unit(rotation.m02)
			&& unit(rotation.m10) && unit(rotation.m11) && unit(rotation.m12)
			&& unit(rotation.m20) && unit(rotation.m21) && unit(rotation.m22);
	}

	private static double snap(double value) {
		if (Math.abs(value) < 1.0E-9D) return 0D;
		if (Math.abs(value - 1D) < 1.0E-9D) return 1D;
		if (Math.abs(value + 1D) < 1.0E-9D) return -1D;
		return value;
	}

	private static boolean unit(double value) {
		return value == 0D || value == 1D || value == -1D;
	}

	public record Compile(
		ShapeGetter.Role role,
		Map<Object, ShapeGetter> compiled,
		Consumer<String> reportMissingProblem,
		Runnable onReachesTooFar,
		@Nullable ShapeDefinition selection,
		boolean supportsRandomOffset
	) {}

	private record OffsetKey(ShapeGetter getter, double horizontal, double down) {
		@Override
		public boolean equals(Object object) {
			return object instanceof OffsetKey other && other.getter == this.getter && other.horizontal == this.horizontal && other.down == this.down;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(this.getter) * 31 + Double.hashCode(this.horizontal) * 17 + Double.hashCode(this.down);
		}
	}
}
