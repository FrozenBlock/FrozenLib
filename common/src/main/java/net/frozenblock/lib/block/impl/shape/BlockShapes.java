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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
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
import net.minecraft.world.level.chunk.LevelChunkSection;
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
	private static final double ON_SELECTION = 1.0E-4D;
	private static final Direction[] NO_DIRECTIONS = new Direction[0];
	private static final Predicate<BlockState> REACHES_OUT = state -> ((ReachingState) state).frozenLib$reachesOut();
	private static final int DIAGONALS = diagonals();
	private static volatile Table<ShapeGetter> selections = Table.empty();
	private static volatile Table<ShapeGetter> collisions = Table.empty();
	private static volatile Table<ShapeGetter> bodies = Table.empty();
	private static volatile boolean[] fillers = NO_FILLERS;
	private static volatile boolean wetFillers;
	private static volatile Table<ShapeGetter> surfaces = Table.empty();
	private static volatile Locks locks = Locks.NONE;
	private static volatile Table<ShapeGetter> drawnSelections = Table.empty();
	private static volatile Table<Outline> outlines = Table.empty();
	private static volatile Reach reach = Reach.NONE;
	private static volatile boolean reachingStates;
	private static volatile boolean diagonalCollisions;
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

	public static boolean hasSelection(BlockState state) {
		return selectionGetter(state) != null;
	}

	public static boolean selectionLocked(BlockState state) {
		return locks.locked(state);
	}

	public static Reach reach() {
		return reach;
	}

	public static boolean onReachingSelection(BlockGetter level, BlockPos pos, Vec3 location, CollisionContext context) {
		final BlockState state = level.getBlockState(pos);
		if (reach.of(state) == 0) return false;

		final VoxelShape shape = getSelectionShape(state, level, pos, context, state.getShape(level, pos, context));
		return !shape.isEmpty() && OrientedShape.distanceSqr(shape, location.subtract(pos.getX(), pos.getY(), pos.getZ())) <= ON_SELECTION * ON_SELECTION;
	}

	public static VoxelShape collision(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape own) {
		final ShapeGetter getter = collisions.get(state);
		return getter == null ? own : getter.get(state, level, pos, context, own);
	}

	public static boolean hasCollision(BlockState state) {
		return collisions.get(state) != null;
	}

	public static boolean movingCollision(BlockState state) {
		return state.hasOffsetFunction() && collisions.get(state) != null;
	}

	/**
	 * @return the body from shape files, or null to use the block's outline
	 */
	public static @Nullable VoxelShape body(BlockState state) {
		return placed(bodies.get(state), state);
	}

	/**
	 * @return whether the block has an empty body: embedded inside a tile, it fills the space around the rest
	 */
	public static boolean isFiller(BlockState state) {
		final boolean[] known = fillers;
		if (known.length == 0) return false;

		final int index = EmbedRulesImpl.stateIndex(state);
		return index < known.length && known[index];
	}

	public static boolean wetFillers() {
		return wetFillers;
	}

	private static boolean[] fillerStates(int count) {
		final boolean[] found = new boolean[count];
		boolean any = false;
		for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
			final VoxelShape body = body(state);
			final int index = EmbedRulesImpl.stateIndex(state);
			if (body == null || !body.isEmpty() || index >= count) continue;
			found[index] = true;
			any = true;
		}
		return any ? found : NO_FILLERS;
	}

	private static boolean anyWetFiller() {
		if (fillers.length == 0) return false;
		for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
			if (isFiller(state) && !state.getFluidState().isEmpty()) return true;
		}
		return false;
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

	public static boolean mayReachOut(@Nullable LevelChunkSection section) {
		return reachingStates && section != null && section.getStates().maybeHas(REACHES_OUT);
	}

	public static boolean diagonalCollisions() {
		return diagonalCollisions;
	}

	public static @Nullable Outline outline(BlockState state) {
		return outlines.get(state);
	}

	public static VoxelShape ownOutline(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape outline) {
		final Outline own = outlines.get(state);
		if (own == null || own.shape() == null) return getSelectionShape(state, level, pos, context, outline);
		return own.shape().get(state, level, pos, context, outline);
	}

	public static VoxelShape partOutline(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape outline) {
		final Outline own = outlines.get(state);
		if (own == null || own.shape() == null) return cellSelection(state, level, pos, context, outline);
		return own.shape().get(state, level, pos, context, outline);
	}

	public static int generation() {
		return generation;
	}

	public static List<String> dataProblems() {
		return selections.problems();
	}

	public static List<String> outlineProblems() {
		return outlines.problems();
	}

	public static int dataFiles() {
		return selections.files();
	}

	public static int outlineFiles() {
		return outlines.files();
	}

	public static synchronized List<String> rebuildData(List<BlockShapeData.Raw> files) {
		final List<String> problems = new ArrayList<>();
		final Map<Object, ShapeGetter> compiled = new HashMap<>();
		final List<Loaded> read = new ArrayList<>();
		for (BlockShapeData.Raw raw : files) {
			final BlockShapeOverride file = BlockShapeData.read(raw, BlockShapeOverride.SHAPE_CODEC, problems);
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
		for (Loaded loaded : read) {
			final BlockShapeOverride file = loaded.file();
			final boolean locking = !file.clientSelections().orElse(true);
			if (locking && file.blocks().isEmpty()) lockAll = true;
			final List<StatePropertiesPredicate> predicates = new ArrayList<>();
			for (BlockShapeOverride.Case entry : file.cases()) entry.when().ifPresent(predicates::add);
			for (Block block : blocks(loaded.where(), file.blocks(), problems)) {
				final Set<String> missing = new LinkedHashSet<>();
				final Set<String> far = new LinkedHashSet<>();
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					final int index = EmbedRulesImpl.stateIndex(state);
					final ShapeDefinition selection = file.selectionFor(state).orElse(null);
					if (selection != null) {
						if (selectionTable == null) {
							selectionTable = new Object[count];
							selectionSpecs = new ShapeDefinition[count];
							selectionOffsets = new boolean[count];
						}
						final boolean offset = file.randomOffsetFor(state);
						selectionTable[index] = shape(selection, state, new Compile(ShapeGetter.Role.SELECTION, compiled, missing, far, null, false), offset);
						selectionSpecs[index] = selection;
						selectionOffsets[index] = offset;
					}
					final ShapeDefinition collision = file.collisionFor(state).orElse(null);
					if (collision != null) {
						if (collisionSpecs == null) {
							collisionSpecs = new ShapeDefinition[count];
							collisionOffsets = new boolean[count];
							collisionFiles = new String[count];
						}
						collisionSpecs[index] = collision;
						collisionOffsets[index] = file.randomOffsetFor(state);
						collisionFiles[index] = loaded.where();
					}
					bodySpecs.take(index, file.bodyFor(state).orElse(null), loaded, state);
					surfaceSpecs.take(index, file.surfaceFor(state).orElse(null), loaded, state);
					if (locking) {
						if (locked == null) locked = new boolean[count];
						locked[index] = true;
					}
				}
				whens(loaded.where(), block, predicates, missing, problems);
				missing(loaded.where(), block, missing, problems);
				far(loaded.where(), block, far, BlockShapeOverride.SELECTION_DEFINITION_KEY, problems);
			}
		}

		Object[] collisionTable = null;
		if (collisionSpecs != null) {
			collisionTable = new Object[count];
			for (Block block : BuiltInRegistries.BLOCK) {
				Map<String, Set<String>> missing = null;
				Map<String, Set<String>> far = null;
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					final int index = EmbedRulesImpl.stateIndex(state);
					final ShapeDefinition spec = collisionSpecs[index];
					if (spec == null) continue;
					if (missing == null) {
						missing = new LinkedHashMap<>();
						far = new LinkedHashMap<>();
					}
					final String file = collisionFiles[index];
					final Compile compile = new Compile(
						ShapeGetter.Role.COLLISION,
						compiled,
						missing.computeIfAbsent(file, key -> new LinkedHashSet<>()),
						far.computeIfAbsent(file, key -> new LinkedHashSet<>()),
						selectionSpecs == null ? null : selectionSpecs[index],
						selectionOffsets != null && selectionOffsets[index]
					);
					collisionTable[index] = shape(spec, state, compile, collisionOffsets[index]);
				}
				if (missing == null) continue;
				for (Map.Entry<String, Set<String>> entry : missing.entrySet()) missing(entry.getKey(), block, entry.getValue(), problems);
				for (Map.Entry<String, Set<String>> entry : far.entrySet()) far(entry.getKey(), block, entry.getValue(), BlockShapeOverride.COLLISION_DEFINITION_KEY, problems);
			}
		}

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
		final List<String> problems = new ArrayList<>();
		final Map<Object, ShapeGetter> compiled = new HashMap<>();
		ShapeGetter[] shapes = null;
		ShapeGetter[] drawn = null;
		Direction[][] connects = null;
		int read = 0;
		for (BlockShapeData.Raw raw : files) {
			final BlockShapeOverride file = BlockShapeData.read(raw, BlockShapeOverride.OUTLINE_CODEC, problems);
			if (file == null) continue;

			read++;
			final String where = raw.where();
			final List<StatePropertiesPredicate> predicates = new ArrayList<>();
			for (BlockShapeOverride.Case entry : file.cases()) entry.when().ifPresent(predicates::add);
			for (BlockShapeOverride.Connection connection : file.connections()) connection.when().ifPresent(predicates::add);
			for (Block block : blocks(where, file.blocks(), problems)) {
				final Set<String> missing = new LinkedHashSet<>();
				final Set<String> unshaped = new LinkedHashSet<>();
				final Set<String> circular = new LinkedHashSet<>();
				final Set<String> far = new LinkedHashSet<>();
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					final int index = EmbedRulesImpl.stateIndex(state);
					final ShapeDefinition spec = file.shapeFor(state).orElse(null);
					final boolean offset = file.randomOffsetFor(state);
					if (spec != null) {
						if (shapes == null) shapes = new ShapeGetter[EmbedRulesImpl.stateCount()];
						shapes[index] = shape(spec, state, new Compile(ShapeGetter.Role.OUTLINE, compiled, missing, far, null, false), offset);
					}

					final ShapeDefinition selection = file.selectionFor(state).orElse(null);
					if (selection != null) {
						final ShapeDefinition source = TypedShapeDefinition.SAME.equals(selection) ? spec : selection;
						if (source == null) {
							unshaped.add(state.toString());
						} else if (source.refersTo(TypedShapeDefinition.Type.SELECTION)) {
							circular.add(state.toString());
						} else {
							if (drawn == null) drawn = new ShapeGetter[EmbedRulesImpl.stateCount()];
							drawn[index] = shape(source, state, new Compile(ShapeGetter.Role.SELECTION, compiled, missing, far, null, false), offset);
						}
					}

					if (covers(file.connections(), state)) {
						if (connects == null) connects = new Direction[EmbedRulesImpl.stateCount()][];
						connects[index] = directions(file.connections(), state, missing);
					}
				}

				whens(where, block, predicates, missing, problems);
				missing(where, block, missing, problems);
				far(where, block, far, BlockShapeOverride.SELECTION_DEFINITION_KEY, problems);

				if (!unshaped.isEmpty()) {
					problems.add(
						where + ": " + BuiltInRegistries.BLOCK.getKey(block)
						+ " has " + BlockShapeOverride.SELECTION_DEFINITION_KEY
						+ ": \"same\" but no outline shape of its own in "
						+ unshaped.size() + " state(s), such as " + unshaped.iterator().next()
					);
				}

				if (!circular.isEmpty()) {
					problems.add(
						where + ": " + BuiltInRegistries.BLOCK.getKey(block)
							+ " has " + BlockShapeOverride.SELECTION_DEFINITION_KEY
							+ ": \"same\" with an outline shape that draws the selection,"
							+ " so it would aim at itself, in " + circular.size() + " state(s), such as "
							+ circular.iterator().next() + "; its selection shape is left as it was"
					);
				}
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

	private static Reach reach(Table<ShapeGetter> data, Table<ShapeGetter> drawn, Locks locks) {
		final int length = Math.max(Math.max(data.byState().length, drawn.byState().length), EmbedRulesImpl.stateCount());
		final double[] reached = new double[27 * 6];
		for (int bit = 0; bit < 27; bit++) {
			Arrays.fill(reached, bit * 6, bit * 6 + 3, Double.POSITIVE_INFINITY);
			Arrays.fill(reached, bit * 6 + 3, bit * 6 + 6, Double.NEGATIVE_INFINITY);
		}

		final int[] masks = new int[length];
		int union = 0;
		for (int index = 0; index < length; index++) {
			final ShapeGetter getter = tableGetter(data, drawn, locks, index);
			if (getter != null) union |= reaching(masks, reached, index, getter.reachBounds());
		}

		for (BlockState state : AnimatedSelections.states()) {
			final int index = EmbedRulesImpl.stateIndex(state);
			final ShapeGetter animated = AnimatedSelections.getter(state);
			if (index < length && animated != null && tableGetter(data, drawn, locks, index) == null) union |= reaching(masks, reached, index, animated.reachBounds());
		}
		if (union == 0) return Reach.NONE;

		final int[] offsets = new int[Integer.bitCount(union)];
		final double[] regions = new double[offsets.length * 6];
		int next = 0;
		for (int bits = union; bits != 0; bits &= bits - 1) {
			final int bit = Integer.numberOfTrailingZeros(bits);
			System.arraycopy(reached, bit * 6, regions, next * 6, 6);
			offsets[next++] = bit;
		}

		return new Reach(masks, offsets, regions);
	}

	private static @Nullable ShapeGetter tableGetter(Table<ShapeGetter> data, Table<ShapeGetter> drawn, Locks locks, int index) {
		final ShapeGetter getter = index < data.byState().length ? (ShapeGetter) data.byState()[index] : null;
		if (getter != null || index >= drawn.byState().length || locks.locked(index)) return getter;

		return (ShapeGetter) drawn.byState()[index];
	}

	private static int reaching(int[] masks, double[] reached, int index, @Nullable AABB bounds) {
		final int mask = ShapeGetter.reach(bounds);
		if (mask == 0) return 0;
		masks[index] = mask;
		for (int bits = mask; bits != 0; bits &= bits - 1) {
			final int bit = Integer.numberOfTrailingZeros(bits);
			final int x = bit / 9 - 1;
			final int y = bit / 3 % 3 - 1;
			final int z = bit % 3 - 1;
			final int at = bit * 6;
			reached[at] = Math.min(reached[at], Math.max(bounds.minX - x, 0D));
			reached[at + 1] = Math.min(reached[at + 1], Math.max(bounds.minY - y, 0D));
			reached[at + 2] = Math.min(reached[at + 2], Math.max(bounds.minZ - z, 0D));
			reached[at + 3] = Math.max(reached[at + 3], Math.min(bounds.maxX - x, 1D));
			reached[at + 4] = Math.max(reached[at + 4], Math.min(bounds.maxY - y, 1D));
			reached[at + 5] = Math.max(reached[at + 5], Math.min(bounds.maxZ - z, 1D));
		}
		
		return mask;
	}

	/**
	 * Recomputes vanilla's cached collision data for states whose collision changed.
	 */
	private static void refresh(Table<ShapeGetter> before, Table<ShapeGetter> after) {
		if (before.byState().length == 0 && after.byState().length == 0) return;
		final List<BlockState> changed = new ArrayList<>();
		for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
			if (before.get(state) != null || after.get(state) != null) changed.add(state);
		}

		boolean reaching = false;
		boolean diagonal = false;
		for (BlockState state : changed) {
			state.initCache();
			final ShapeGetter getter = after.get(state);
			if (getter != null && (ShapeGetter.reach(getter.reachBounds()) & DIAGONALS) != 0) diagonal = true;
			final boolean reachesOut = state.hasLargeCollisionShape() && !vanillaLarge(state);
			((ReachingState) state).frozenLib$setReachesOut(reachesOut);
			reaching |= reachesOut;
		}
		ShapeCompat.refresh(changed);
		reachingStates = reaching;
		diagonalCollisions = diagonal;
	}

	private static boolean vanillaLarge(BlockState state) {
		if (state.getBlock().hasDynamicShape()) return true;
		final VoxelShape shape = vanillaCollision(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
		for (Direction.Axis axis : Direction.Axis.values()) {
			if (shape.min(axis) < 0D || shape.max(axis) > 1D) return true;
		}
		return false;
	}

	private static int diagonals() {
		int mask = 0;
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (Math.abs(x) + Math.abs(y) + Math.abs(z) >= 2) mask |= 1 << ShapeGetter.bit(x, y, z);
				}
			}
		}
		return mask;
	}

	private static boolean covers(List<BlockShapeOverride.Connection> connections, BlockState state) {
		for (BlockShapeOverride.Connection connection : connections) {
			if (connection.when().isEmpty() || connection.when().get().matches(state)) return true;
		}
		return false;
	}

	private static void whens(String where, Block block, List<StatePropertiesPredicate> whens, Set<String> missing, List<String> problems) {
		final Set<String> values = new LinkedHashSet<>();
		for (StatePropertiesPredicate when : whens) when(when, block, missing, values);
		for (String value : values) problems.add(where + ": " + BuiltInRegistries.BLOCK.getKey(block) + " has no " + value);
	}

	private static void when(StatePropertiesPredicate when, Block block, Set<String> missing, Set<String> values) {
		if (!(StatePropertiesPredicate.CODEC.encodeStart(JsonOps.INSTANCE, when).result().orElse(null) instanceof JsonObject object)) return;
		final StateDefinition<Block, BlockState> definition = block.getStateDefinition();
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			final Property<?> property = definition.getProperty(entry.getKey());
			if (property == null) {
				missing.add(entry.getKey());
			} else if (entry.getValue() instanceof JsonPrimitive exact) {
				value(property, entry.getKey(), exact.getAsString(), values);
			} else if (entry.getValue() instanceof JsonObject range) {
				for (String bound : RANGE_BOUNDS) {
					if (range.get(bound) instanceof JsonPrimitive value) value(property, entry.getKey(), value.getAsString(), values);
				}
			}
		}
	}

	private static void value(Property<?> property, String name, String value, Set<String> values) {
		if (property.getValue(value).isEmpty()) values.add("value \"" + value + "\" for property \"" + name + "\"");
	}

	private static void missing(String where, Block block, Set<String> missing, List<String> problems) {
		for (String property : missing) problems.add(where + ": " + BuiltInRegistries.BLOCK.getKey(block) + " has no property \"" + property + "\"");
	}

	private static void far(String where, Block block, Set<String> far, String what, List<String> problems) {
		if (far.isEmpty()) return;
		problems.add(where + ": " + BuiltInRegistries.BLOCK.getKey(block) + " has a " + what + " reaching more than a block past its own block in "
			+ far.size() + " state(s), such as " + far.iterator().next() + "; it is cut there");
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

	private static Set<Block> blocks(String where, BlockList list, List<String> problems) {
		final Set<Block> blocks = new LinkedHashSet<>();
		for (ExtraCodecs.TagOrElementLocation entry : list.entries()) {
			if (entry.tag()) {
				final Optional<HolderSet.Named<Block>> members = BuiltInRegistries.BLOCK.get(TagKey.create(Registries.BLOCK, entry.id()));
				if (members.isEmpty()) {
					problems.add(where + ": unknown block tag " + entry);
					continue;
				}
				for (Holder<Block> member : members.get()) blocks.add(member.value());
			} else {
				final Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(entry.id());
				if (block.isEmpty()) {
					problems.add(where + ": unknown block " + entry);
					continue;
				}
				blocks.add(block.get());
			}
		}
		return blocks;
	}

	private static ShapeGetter shape(ShapeDefinition shapeDefinition, BlockState state, Compile compile, boolean offset) {
		final ShapeGetter getter = compile(shapeDefinition, state, compile);
		if (compile.role() != ShapeGetter.Role.OUTLINE && getter.cutAtReach()) compile.far().add(state.toString());
		return moving(getter, state, offset, compile.compiled());
	}

	public static ShapeGetter moving(ShapeGetter getter, BlockState state, boolean offset, Map<Object, ShapeGetter> compiled) {
		if (!offset || !state.hasOffsetFunction()) return getter;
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
				compile.missingProperties::add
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

	/**
	 * Which neighboring blocks each block state's selection reaches into.
	 *
	 * @param masks per block state, the neighbors its selection may reach, as {@link ShapeGetter#bit} bits
	 * @param offsets every neighbor any selection may reach
	 * @param regions per offset, the box in that neighbor holding every selection that reaches it, as min and max corners
	 */
	public record Reach(int[] masks, int[] offsets, double[] regions) {
		private static final Reach NONE = new Reach(new int[0], new int[0], new double[0]);

		public int of(BlockState state) {
			final int[] masks = this.masks;
			if (masks.length == 0) return 0;
			final int index = EmbedRulesImpl.stateIndex(state);
			return index < masks.length ? masks[index] : 0;
		}
	}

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

	private static final class Pending {
		private final int count;
		@Nullable private ShapeDefinition[] shapeDefinition;
		@Nullable private boolean[] offsets;
		@Nullable private String[] overrides;
		@Nullable private BlockState[] states;

		private Pending(int count) {
			this.count = count;
		}

		private void take(int index, @Nullable ShapeDefinition shapeDefinition, Loaded file, BlockState state) {
			if (shapeDefinition == null) return;

			if (this.shapeDefinition == null) {
				this.shapeDefinition = new ShapeDefinition[this.count];
				this.offsets = new boolean[this.count];
				this.overrides = new String[this.count];
				this.states = new BlockState[this.count];
			}

			this.shapeDefinition[index] = shapeDefinition;
			this.offsets[index] = file.file().randomOffsetFor(state);
			this.overrides[index] = file.where();
			this.states[index] = state;
		}

		private Object @Nullable [] compile(
			Map<Object, ShapeGetter> compiled,
			ShapeDefinition @Nullable [] selections,
			boolean @Nullable [] selectionOffsets,
			String field,
			List<String> problems
		) {
			if (this.shapeDefinition == null) return null;

			final Object[] table = new Object[this.count];
			final Map<String, Map<Block, Set<String>>> missing = new LinkedHashMap<>();
			final Map<String, Map<Block, Set<String>>> far = new LinkedHashMap<>();
			for (int index = 0; index < this.count; index++) {
				final ShapeDefinition shapeDefinition = this.shapeDefinition[index];
				if (shapeDefinition == null) continue;

				final BlockState state = this.states[index];
				final String file = this.overrides[index];
				final Compile compile = new Compile(
					ShapeGetter.Role.COLLISION,
					compiled,
					missing.computeIfAbsent(file, key -> new LinkedHashMap<>()).computeIfAbsent(state.getBlock(), key -> new LinkedHashSet<>()),
					far.computeIfAbsent(file, key -> new LinkedHashMap<>()).computeIfAbsent(state.getBlock(), key -> new LinkedHashSet<>()),
					selections == null ? null : selections[index],
					selectionOffsets != null && selectionOffsets[index]
				);
				table[index] = shape(shapeDefinition, state, compile, this.offsets[index]);
			}

			missing.forEach((file, blocks) -> blocks.forEach((block, names) -> missing(file, block, names, problems)));
			far.forEach((file, blocks) -> blocks.forEach((block, names) -> far(file, block, names, field, problems)));
			return table;
		}
	}

	public record Compile(
		ShapeGetter.Role role,
		Map<Object, ShapeGetter> compiled,
		Set<String> missingProperties,
		Set<String> far,
		@Nullable ShapeDefinition selection,
		boolean selectionOffset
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
