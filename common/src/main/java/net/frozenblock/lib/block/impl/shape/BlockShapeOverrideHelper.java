package net.frozenblock.lib.block.impl.shape;

import java.util.Map;
import java.util.function.Function;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.load.StateShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@UtilityClass
@ApiStatus.Internal
public final class BlockShapeOverrideHelper {

	private static @Nullable Map<BlockState, StateShapes> tryGetStateShapes(Block block) {
		return block.frozenLib$getAttached(StateShapes.ATTACHMENT_KEY);
	}

	private static @Nullable StateShapes tryGetStateShapes(BlockState state) {
		final Map<BlockState, StateShapes> stateShapes = tryGetStateShapes(state.getBlock());
		if (stateShapes == null) return null;

		return stateShapes.get(state);
	}

	public static VoxelShape getShapeForTypeOrOriginal(
		BlockState state,
		Function<StateShapes, ShapeGetter> shapeSelector,
		BlockGetter level,
		BlockPos pos,
		CollisionContext context,
		VoxelShape original
	) {
		final StateShapes stateShapes = tryGetStateShapes(state);
		if (stateShapes == null) return original;

		final ShapeGetter shape = shapeSelector.apply(stateShapes);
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

	public static VoxelShape getSurface(
		BlockState state,
		BlockGetter level,
		BlockPos pos,
		CollisionContext context,
		VoxelShape original
	) {
		return getShapeForTypeOrOriginal(state, StateShapes::surfaceShape, level, pos, context, original);
	}

}
