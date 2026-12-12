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
import lombok.experimental.UtilityClass;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class AnimatedSelections {
	private static final Vec3 BOTTOM_CENTER = Vec3.atBottomCenterOf(BlockPos.ZERO);
	private static final Direction[] DIRECTIONS = Direction.values();
	private static final ShapeGetter[] MOVED = new ShapeGetter[DIRECTIONS.length];
	private static final ShapeGetter[] LIDS = new ShapeGetter[DIRECTIONS.length];
	private static volatile float partialTick = 1F;
	@Nullable
	private static List<BlockState> states;

	static {
		for (Direction direction : DIRECTIONS) {
			MOVED[direction.ordinal()] = ShapeGetter.animated(
				ShapeGetter.FULL_BLOCK_BOX.inflate(
					Math.abs(direction.getStepX()),
					Math.abs(direction.getStepY()),
					Math.abs(direction.getStepZ())
				)
			);
			LIDS[direction.ordinal()] = ShapeGetter.animated(
				ShapeGetter.FULL_BLOCK_BOX.expandTowards(
					direction.getStepX() * 0.5D,
					direction.getStepY() * 0.5D,
					direction.getStepZ() * 0.5D
				)
			);
		}
	}

	public static void updatePartialTicks(float partialTicks) {
		AnimatedSelections.partialTick = partialTicks;
	}

	static @Nullable ShapeGetter getter(BlockState state) {
		if (!state.hasBlockEntity()) return null;

		final Block block = state.getBlock();
		if (block instanceof MovingPistonBlock) return MOVED[state.getValue(MovingPistonBlock.FACING).ordinal()];
		if (block instanceof ShulkerBoxBlock) return LIDS[state.getValue(ShulkerBoxBlock.FACING).ordinal()];
		return null;
	}

	static synchronized List<BlockState> states() {
		List<BlockState> known = states;
		if (known == null) {
			known = new ArrayList<>();
			for (Block block : BuiltInRegistries.BLOCK) {
				if (block instanceof MovingPistonBlock || block instanceof ShulkerBoxBlock) known.addAll(block.getStateDefinition().getPossibleStates());
			}
			known = List.copyOf(known);
			states = known;
		}
		return known;
	}

	static VoxelShape shape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		final BlockEntity entity = level.getBlockEntity(pos);
		final float patrialTicks = level instanceof Level world && world.isClientSide() ? partialTick : 1F;
		if (entity instanceof PistonMovingBlockEntity moving) return moving(moving, level, pos, context, patrialTicks);
		if (entity instanceof ShulkerBoxBlockEntity box && state.getBlock() instanceof ShulkerBoxBlock) {
			final AABB lid = Shulker.getProgressAabb(1F, state.getValue(ShulkerBoxBlock.FACING), 0.5F * box.getProgress(patrialTicks), BOTTOM_CENTER);
			return Shapes.create(lid);
		}
		return state.getShape(level, pos, context);
	}

	private static VoxelShape moving(PistonMovingBlockEntity moving, BlockGetter level, BlockPos pos, CollisionContext context, float partialTicks) {
		final float progress = moving.getProgress(partialTicks);
		BlockState shown = moving.getMovedState();
		VoxelShape base = Shapes.empty();
		if (shown.is(Blocks.PISTON_HEAD)) {
			shown = shown.setValue(PistonHeadBlock.SHORT, progress <= 0.5F);
		} else if (moving.isSourcePiston() && !moving.isExtending() && shown.getBlock() instanceof PistonBaseBlock) {
			final BlockState extended = shown.setValue(PistonBaseBlock.EXTENDED, true);
			base = BlockShapes.getSelectionShape(extended, level, pos, context, extended.getShape(level, pos, context));
			shown = Blocks.PISTON_HEAD.defaultBlockState()
				.setValue(PistonHeadBlock.TYPE, shown.is(Blocks.STICKY_PISTON) ? PistonType.STICKY : PistonType.DEFAULT)
				.setValue(PistonHeadBlock.FACING, shown.getValue(PistonBaseBlock.FACING))
				.setValue(PistonHeadBlock.SHORT, progress >= 0.5F);
		}
		if (shown.isAir()) return base;

		final VoxelShape own = BlockShapes.getSelectionShape(shown, level, pos, context, shown.getShape(level, pos, context));
		final VoxelShape moved = own.move(moving.getXOff(partialTicks), moving.getYOff(partialTicks), moving.getZOff(partialTicks));
		return base.isEmpty() ? moved : OrientedShape.or(base, moved);
	}
}
