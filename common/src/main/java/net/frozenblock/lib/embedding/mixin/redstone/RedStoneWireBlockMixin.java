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

package net.frozenblock.lib.embedding.mixin.redstone;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellLines;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(RedstoneWireBlock.class)
public abstract class RedStoneWireBlockMixin {

	@ModifyReturnValue(
		method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
		at = @At("RETURN")
	)
	private RedstoneSide frozenLib$climbPartialSteps(
		RedstoneSide original,
		@Local(argsOnly = true) BlockGetter getter,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) Direction direction,
		@Local(argsOnly = true) boolean canConnectUp
	) {
		if (original != RedstoneSide.SIDE || !canConnectUp || !CellPartContext.isOpen() || !(getter instanceof Level level)) return original;

		final BlockState dust = Block.class.cast(this).defaultBlockState();
		final CellLines.Reader reader = CellLines.reader(level);
		final BlockPos neighbor = pos.relative(direction);
		final double from = CellPartContext.heightAt(level, pos, dust);
		final double other = CellLines.levelIn(reader, neighbor, dust);
		if (!CellLines.isPartial(other - from)) return original;

		return CellLines.connects(reader, level, pos, from, neighbor, other, dust) ? RedstoneSide.UP : original;
	}

	@ModifyReturnValue(method = "getShape", at = @At("RETURN"))
	private VoxelShape frozenLib$partialRisers(
		VoxelShape original,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) BlockGetter getter,
		@Local(argsOnly = true) BlockPos pos
	) {
		if (!(getter instanceof Level level) || !EmbeddedBlocksImpl.partsNear(level, pos)) return original;

		BlockState flat = state;
		VoxelShape risers = Shapes.empty();
		final double base = CellPartContext.levelOf(level, pos, state);
		final CellLines.Reader reader = CellLines.reader(level);

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			final EnumProperty<RedstoneSide> side = RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(direction);
			if (state.getValue(side) != RedstoneSide.UP) continue;

			final double climb = CellLines.climb(reader, level, pos, base, state, direction);
			if (!CellLines.isPartial(climb)) continue;

			flat = flat.setValue(side, RedstoneSide.SIDE);
			risers = Shapes.or(risers, CellLines.riser(direction, 0D, climb));
		}

		return flat == state ? original : Shapes.or(flat.getShape(getter, pos), risers);
	}

	// TODO: use inject + localref
	@ModifyVariable(method = "getSignal", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginSignal(
		BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) BlockGetter level
	) {
		if (level instanceof LevelReader reader) CellPartContext.beginLines(reader, pos, state);
		return pos;
	}

	@ModifyReturnValue(method = "getSignal", at = @At("RETURN"))
	private int frozenLib$endSignal(
		int signal,
		@Local(argsOnly = true) BlockPos pos
	) {
		CellPartContext.endLines(pos);
		return signal;
	}

	@WrapMethod(method = "getStateForPlacement")
	private BlockState frozenLib$placeAmongParts(BlockPlaceContext context, Operation<BlockState> original) {
		return CellPartContext.readingLines(context.getLevel(), context.getClickedPos(), Block.class.cast(this).defaultBlockState(), () -> original.call(context));
	}

	@ModifyVariable(method = "updateShape", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private BlockPos frozenLib$beginShape(
		BlockPos pos,
		@Local(argsOnly = true, ordinal = 0) BlockState state,
		@Local(argsOnly = true) LevelReader level
	) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyReturnValue(method = "updateShape", at = @At("RETURN"))
	private BlockState frozenLib$endShape(
		BlockState shaped,
		@Local(argsOnly = true, ordinal = 0) BlockPos pos
	) {
		CellPartContext.endLines(pos);
		return shaped;
	}

	@ModifyVariable(method = "updateIndirectNeighbourShapes", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginCorners(
		BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) LevelAccessor level
	) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyVariable(method = "updateIndirectNeighbourShapes", at = @At("RETURN"), argsOnly = true)
	private BlockPos frozenLib$endCorners(BlockPos pos) {
		CellPartContext.endLines(pos);
		return pos;
	}

	@ModifyVariable(method = "onPlace", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginPlaced(
		BlockPos pos,
		@Local(argsOnly = true, ordinal = 0) BlockState state,
		@Local(argsOnly = true) Level level
	) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyVariable(method = "onPlace", at = @At("RETURN"), argsOnly = true)
	private BlockPos frozenLib$endPlaced(BlockPos pos) {
		CellPartContext.endLines(pos);
		return pos;
	}

	@ModifyVariable(method = "affectNeighborsAfterRemoval", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginRemoved(
		BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) ServerLevel level
	) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyVariable(method = "affectNeighborsAfterRemoval", at = @At("RETURN"), argsOnly = true)
	private BlockPos frozenLib$endRemoved(BlockPos pos) {
		CellPartContext.endLines(pos);
		return pos;
	}

	@ModifyVariable(method = "neighborChanged", at = @At("HEAD"), argsOnly = true)
	private BlockPos frozenLib$beginPowered(
		BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) Level level
	) {
		CellPartContext.beginLines(level, pos, state);
		return pos;
	}

	@ModifyVariable(method = "neighborChanged", at = @At("RETURN"), argsOnly = true)
	private BlockPos frozenLib$endPowered(BlockPos pos) {
		CellPartContext.endLines(pos);
		return pos;
	}

	@WrapMethod(method = "useWithoutItem")
	private InteractionResult frozenLib$toggledAmongParts(
		BlockState state,
		Level level,
		BlockPos pos,
		Player player,
		BlockHitResult hitResult,
		Operation<InteractionResult> original
	) {
		return CellPartContext.readingLines(level, pos, state, () -> original.call(state, level, pos, player, hitResult));
	}
}
