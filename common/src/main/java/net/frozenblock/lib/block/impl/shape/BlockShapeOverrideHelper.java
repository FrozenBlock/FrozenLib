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

import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.load.StateShapes;
import net.frozenblock.lib.block.mixin.shape.BlockBehaviourAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@UtilityClass
@ApiStatus.Internal
public final class BlockShapeOverrideHelper {
	private static final Predicate<BlockState> BLOCK_STATE_REACHES_OUT = state -> ((ReachingState) state).frozenLib$reachesOut();

	private static @Nullable Map<BlockState, StateShapes> tryGetStateShapes(Block block) {
		return block.frozenLib$getAttached(StateShapes.ATTACHMENT_KEY);
	}

	private static @Nullable StateShapes tryGetStateShapes(BlockState state) {
		final Map<BlockState, StateShapes> stateShapes = tryGetStateShapes(state.getBlock());
		if (stateShapes == null) return null;

		return stateShapes.get(state);
	}

	private static @Nullable ShapeGetter tryGetShapeGetter(BlockState state, Function<StateShapes, ShapeGetter> shapeSelector) {
		final StateShapes stateShapes = tryGetStateShapes(state);
		if (stateShapes == null) return null;

		return shapeSelector.apply(stateShapes);
	}

	public static VoxelShape getShapeForTypeOrOriginal(
		BlockState state,
		Function<StateShapes, ShapeGetter> shapeSelector,
		BlockGetter level,
		BlockPos pos,
		CollisionContext context,
		VoxelShape original
	) {
		final ShapeGetter shape = tryGetShapeGetter(state, shapeSelector);
		if (shape == null) return original;

		return shape.get(state, level, pos, context, original);
	}

	public static boolean hasCustomShapeForType(
		BlockState state,
		Function<StateShapes, ShapeGetter> shapeSelector
	) {
		final StateShapes stateShapes = tryGetStateShapes(state);
		if (stateShapes == null) return false;

		return shapeSelector.apply(stateShapes) != null;
	}

	public static VoxelShape getBase(
		BlockState state,
		BlockGetter level,
		BlockPos pos,
		CollisionContext context,
		VoxelShape original
	) {
		return getShapeForTypeOrOriginal(state, StateShapes::baseShape, level, pos, context, original);
	}

	public static VoxelShape getCollision(
		BlockState state,
		BlockGetter level,
		BlockPos pos,
		CollisionContext context,
		VoxelShape original
	) {
		return getShapeForTypeOrOriginal(state, StateShapes::collisionShape, level, pos, context, original);
	}

	public static boolean hasCustomCollision(BlockState state) {
		return hasCustomShapeForType(state, StateShapes::collisionShape);
	}

	public static boolean hasOffsetAndCustomCollision(BlockState state) {
		return state.hasOffsetFunction() && hasCustomCollision(state);
	}

	public static VoxelShape getBody(
		BlockState state,
		BlockGetter level,
		BlockPos pos,
		CollisionContext context,
		VoxelShape original
	) {
		return getShapeForTypeOrOriginal(state, StateShapes::bodyShape, level, pos, context, original);
	}

	// TODO: convert to a mixined-interface for easy caching
	public static boolean isFiller(BlockState state) {
		@Nullable final VoxelShape artificiallyPlacedBodyShape = getAsArtificiallyPlaced(tryGetShapeGetter(state, StateShapes::bodyShape), state);
		if (artificiallyPlacedBodyShape == null) return false;
		return artificiallyPlacedBodyShape.isEmpty();
	}

	public static VoxelShape getSurface(
		BlockState state,
		BlockGetter level,
		BlockPos pos,
		CollisionContext context,
		VoxelShape original
	) {
		return getShapeForTypeOrOriginal(state, StateShapes::surfaceShape, level, pos, context, original);
	}

	public static VoxelShape getCollisionShapeFromVanillaMethod(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return ((BlockBehaviourAccessor) state.getBlock()).frozenLib$getCollisionShape(state, level, pos, context);
	}

	private static @Nullable VoxelShape getAsArtificiallyPlaced(@Nullable ShapeGetter getter, BlockState state) {
		if (getter == null) return null;

		final CollisionContext context = CollisionContext.empty();
		return getter.get(
			state,
			EmptyBlockGetter.INSTANCE,
			BlockPos.ZERO,
			context,
			getCollisionShapeFromVanillaMethod(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, context)
		);
	}

	public static boolean sectionHasAnyWithLargeShape(@Nullable LevelChunkSection section) {
		return LoadedBlockShapeFeatures.hasLargeShapes() && section != null && section.getStates().maybeHas(BLOCK_STATE_REACHES_OUT);
	}

}
