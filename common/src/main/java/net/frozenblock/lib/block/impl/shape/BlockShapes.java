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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.block.api.BlockList;
import net.frozenblock.lib.block.api.shape.BlockShapeOverride;
import net.frozenblock.lib.block.api.shape.definition.BoxShapeDefinition;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.api.shape.definition.TypedShapeDefinition;
import net.frozenblock.lib.block.mixin.shape.BlockBehaviourAccessor;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;

@ApiStatus.Internal
@UtilityClass
public final class BlockShapes {
	private static final String[] RANGE_BOUNDS = {"min", "max"};
	private static final Object[] NO_STATES = new Object[0];
	private static final boolean[] NO_LOCKS = new boolean[0];
	private static final boolean[] NO_FILLERS = new boolean[0];

	private static volatile Table<ShapeGetter> selections = Table.empty();
	private static volatile Table<ShapeGetter> collisions = Table.empty();
	private static volatile Table<ShapeGetter> bodies = Table.empty();
	private static volatile boolean[] fillers = NO_FILLERS;
	private static volatile Table<ShapeGetter> surfaces = Table.empty();
	private static volatile Locks locks = Locks.NONE;
	private static volatile Table<ShapeGetter> drawnSelections = Table.empty();
	private static volatile Table<Outline> outlines = Table.empty();
	private static volatile int generation;

	/**
	 * @return the block's selection, from data pack shape files, then unlocked resource pack outline files, then vanilla
	 */
	public static VoxelShape getSelectionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape outline) {
		final ShapeGetter getter = selectionGetter(state);
		return getter == null ? outline : getter.get(state, level, pos, context, outline);
	}

	public static VoxelShape cellSelection(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape outline) {
		final ShapeGetter getter = selectionGetter(state);
		return getter == null ? outline : getter.cell(state, level, pos, context, outline);
	}

	static @Nullable ShapeGetter selectionGetter(BlockState state) {
		final ShapeGetter getter = selections.get(state);
		if (getter != null) return getter;

		final ShapeGetter drawn = locks.locked(state) ? null : drawnSelections.get(state);
		return drawn != null ? drawn : AnimatedSelections.getter(state);
	}

	public static VoxelShape collision(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape own) {
		final ShapeGetter getter = collisions.get(state);
		return getter == null ? own : getter.get(state, level, pos, context, own);
	}

	/**
	 * @return the body from shape files, or null to use the block's outline
	 */
	public static @Nullable VoxelShape body(BlockState state) {
		return placed(bodies.get(state), state);
	}

	/**
	 * @return The surface from {@link BlockShapeOverride}s, or null to use the Block's own shapes.
	 */
	public static @Nullable VoxelShape surface(BlockState state) {
		return placed(surfaces.get(state), state);
	}

	private static @Nullable VoxelShape placed(@Nullable ShapeGetter getter, BlockState state) {
		if (getter == null) return null;
		final CollisionContext context = CollisionContext.empty();
		return getter.get(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, context, vanillaCollision(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, context));
	}

	public static VoxelShape vanillaCollision(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return ((BlockBehaviourAccessor) state.getBlock()).frozenLib$getCollisionShape(state, level, pos, context);
	}

	public static @Nullable Outline outline(BlockState state) {
		return outlines.get(state);
	}

	public static int generation() {
		return generation;
	}

	public static int outlineFiles() {
		return outlines.files();
	}

	public static synchronized List<String> rebuildData(List<BlockShapeData.Raw> files) {
		final List<String> problems = new ArrayList<>();
		final Map<Object, ShapeGetter> compiled = new HashMap<>();
		final List<Loaded> read = new ArrayList<>();
		for (BlockShapeData.Raw raw : files) {
			final BlockShapeOverride file = BlockShapeData.read(raw, BlockShapeOverride.CODEC, problems);
			if (file != null) read.add(new Loaded(raw.where(), file));
		}

		final int count = EmbedRulesImpl.stateCount();
		Object[] selectionTable = null;
		ShapeDefinition[] selectionSpecs = null;
		boolean[] selectionOffsets = null;
		ShapeDefinition[] collisionSpecs = null;
		boolean[] collisionOffsets = null;
		String[] collisionFiles = null;
		final Pending bodySpecs = new Pending(count);
		final Pending surfaceSpecs = new Pending(count);
		boolean lockAll = false;
		boolean[] locked = null;

		Object[] collisionTable = null;

		final Object[] bodyTable = bodySpecs.compile(compiled, selectionSpecs, selectionOffsets, BlockShapeOverride.BODY_DEFINITION_KEY, problems);
		final Object[] surfaceTable = surfaceSpecs.compile(compiled, selectionSpecs, selectionOffsets, BlockShapeOverride.SURFACE_DEFINITION_KEY, problems);

		final Table<ShapeGetter> before = collisions;
		selections = new Table<>(selectionTable == null ? NO_STATES : selectionTable, read.size(), List.copyOf(problems));
		collisions = new Table<>(collisionTable == null ? NO_STATES : collisionTable, read.size(), List.of());
		bodies = new Table<>(bodyTable == null ? NO_STATES : bodyTable, read.size(), List.of());
		fillers = bodyTable == null ? NO_FILLERS : fillerStates(count);
		wetFillers = anyWetFiller();
		surfaces = new Table<>(surfaceTable == null ? NO_STATES : surfaceTable, read.size(), List.of());
		locks = lockAll || locked != null ? new Locks(lockAll, locked == null ? NO_LOCKS : locked) : Locks.NONE;
		reach = reach(selections, drawnSelections, locks);
		generation++;
		refresh(before, collisions);
		return problems;
	}

	public static synchronized List<String> rebuildOutlines(List<BlockShapeData.Raw> files) {

		for (BlockShapeData.Raw raw : files) {
			for (Block block : blocks(where, file.blocks(), problems)) {

				if (covers(file.connections(), state)) {
						if (connects == null) connects = new Direction[EmbedRulesImpl.stateCount()][];
						connects[index] = directions(file.connections(), state, missing);
					}
				}

				whens(where, block, predicates, missing, problems);
				missing(where, block, missing, problems);
				far(where, block, far, BlockShapeOverride.BASE_DEFINITION_KEY, problems);

				if (!unshaped.isEmpty()) {
					problems.add(
						where + ": " + BuiltInRegistries.BLOCK.getKey(block)
						+ " has " + BlockShapeOverride.BASE_DEFINITION_KEY
						+ ": \"same\" but no outline shape of its own in "
						+ unshaped.size() + " state(s), such as " + unshaped.iterator().next()
					);
				}

				if (!circular.isEmpty()) {
					problems.add(
						where + ": " + BuiltInRegistries.BLOCK.getKey(block)
							+ " has " + BlockShapeOverride.BASE_DEFINITION_KEY
							+ ": \"same\" with an outline shape that draws the selection,"
							+ " so it would aim at itself, in " + circular.size() + " state(s), such as "
							+ circular.iterator().next() + "; its selection shape is left as it was"
					);
				}
			}

		Object[] table = NO_STATES;
		if (shapes != null || connects != null) {
			table = new Object[EmbedRulesImpl.stateCount()];
			for (int index = 0; index < table.length; index++) {
				final ShapeGetter shape = shapes == null ? null : shapes[index];
				final Direction[] connect = connects == null ? null : connects[index];
				if (shape != null || connect != null) table[index] = new Outline(shape, connect == null ? NO_DIRECTIONS : connect);
			}
		}

		outlines = new Table<>(table, read, List.copyOf(problems));
		drawnSelections = new Table<>(drawn == null ? NO_STATES : drawn, read, List.of());
		reach = reach(selections, drawnSelections, locks);
		generation++;
		return problems;
	}



	private static @Nullable ShapeGetter tableGetter(Table<ShapeGetter> data, Table<ShapeGetter> drawn, Locks locks, int index) {
		final ShapeGetter getter = index < data.byState().length ? (ShapeGetter) data.byState()[index] : null;
		if (getter != null || index >= drawn.byState().length || locks.locked(index)) return getter;

		return (ShapeGetter) drawn.byState()[index];
	}

	private static boolean covers(List<BlockShapeOverride.Connection> connections, BlockState state) {
		for (BlockShapeOverride.Connection connection : connections) {
			if (connection.when().isEmpty() || connection.when().get().matches(state)) return true;
		}
		return false;
	}

	private static Direction[] directions(List<BlockShapeOverride.Connection> connections, BlockState state, Set<String> missing) {
		final Set<Direction> directions = new LinkedHashSet<>();
		for (BlockShapeOverride.Connection connection : connections) {
			if (connection.property().isPresent() && state.getBlock().getStateDefinition().getProperty(connection.property().get()) == null) {
				missing.add(connection.property().get());
				continue;
			}
			final Direction direction = connection.resolve(state);
			if (direction != null) directions.add(direction);
		}
		return directions.isEmpty() ? NO_DIRECTIONS : directions.toArray(Direction[]::new);
	}

	public static ShapeGetter shape(ShapeDefinition shapeDefinition, BlockState state, Compile compile, boolean supportsRandomOffset) {
		final ShapeGetter getter = compile(shapeDefinition, state, compile);
		return moving(getter, state, supportsRandomOffset, compile.compiled());
	}

	public static ShapeGetter moving(ShapeGetter getter, BlockState state, boolean supportsRandomOffset, Map<Object, ShapeGetter> compiled) {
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

	public static void log(String kind, int count, List<String> problems) {
		if (problems.isEmpty()) return;

		FrozenLibConstants.LOGGER.warn("{} overrides: {} problem(s) in {} file(s)", kind, problems.size(), count);
		for (String problem : problems) FrozenLibConstants.LOGGER.warn("  {}", problem);
	}

	/**
	 * @param shape the outline, or null to use the selection shape
	 */
	public record Outline(@Nullable ShapeGetter shape, Direction[] connect) {}

	private record Locks(boolean all, boolean[] states) {
		private static final Locks NONE = new Locks(false, NO_LOCKS);

		private boolean locked(BlockState state) {
			if (this.all) return true;
			if (this.states.length == 0) return false;
			return this.locked(EmbedRulesImpl.stateIndex(state));
		}

		private boolean locked(int index) {
			return this.all || index < this.states.length && this.states[index];
		}
	}

	private record Table<T>(Object[] byState, int files, List<String> problems) {
		private static <T> Table<T> empty() {
			return new Table<>(NO_STATES, 0, List.of());
		}

		@SuppressWarnings("unchecked")
		private @Nullable T get(BlockState state) {
			final Object[] byState = this.byState;
			if (byState.length == 0) return null;
			final int index = EmbedRulesImpl.stateIndex(state);
			return index < byState.length ? (T) byState[index] : null;
		}
	}

	public record Compile(
		ShapeGetter.Role role,
		Map<Object, ShapeGetter> compiled,
		Consumer<String> reportMissingProblem,
		Runnable onReachesTooFar,
		@Nullable ShapeDefinition selection,
		boolean supportsRandomOffset
	) {}

	private record Loaded(String where, BlockShapeOverride file) {}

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
