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

package net.frozenblock.lib.embedding.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.embedding.impl.CellBehaviourState;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.frozenblock.lib.embedding.impl.view.EncasedView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin implements CellBehaviourState {
	@Unique
	private int frozenLib$cellIndex;
	@Unique
	private volatile boolean frozenLib$mayHoldContent;

	@Shadow
	public abstract boolean isAir();

	@Shadow
	public abstract FluidState getFluidState();

	@ModifyReturnValue(
		method = "isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/block/SupportType;)Z",
		at = @At("RETURN")
	)
	private boolean frozenLib$supportedByParts(
		boolean original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) Direction direction,
		@Local(argsOnly = true) SupportType supportType
	) {
		final BlockState state = BlockState.class.cast(this);
		final boolean sturdy = original && (!BlockShapeOverrideHelper.hasFillerShape(state) || EmbeddedBlocksImpl.fillerFaceShown(level, pos, state, direction));
		return sturdy
			|| EmbeddedBlocksImpl.supports(level, pos, state, direction, supportType)
			|| CellPartContext.restsOn(level, pos, direction)
			|| CellPartContext.hangsFrom(level, pos, direction);
	}

	@ModifyReturnValue(method = "getBlockSupportShape", at = @At("RETURN"))
	private VoxelShape frozenLib$fillerSupportOnShownFaces(
		VoxelShape original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		final BlockState state = BlockState.class.cast(this);
		return original.isEmpty() || !BlockShapeOverrideHelper.hasFillerShape(state) ? original : EmbeddedBlocksImpl.shownFillerSupport(level, pos, state, original);
	}

	@WrapMethod(method = "getDrops")
	private List<ItemStack> frozenLib$dropMixedOnce(LootParams.Builder params, Operation<List<ItemStack>> original) {
		final BlockState state = BlockState.class.cast(this);
		final BlockState dropped = EmbeddedBlocksImpl.mixedDropState(state, params);
		return dropped == state ? original.call(params) : dropped.getDrops(params);
	}

	@ModifyVariable(method = "updateShape", at = @At("HEAD"), argsOnly = true)
	private BlockState frozenLib$seeEncasedNeighbor(
		BlockState neighborState,
		@Local(argsOnly = true) LevelReader level,
		@Local(argsOnly = true, ordinal = 1) BlockPos neighborPos
	) {
		if (!EmbedRulesImpl.get(BlockState.class.cast(this)).seesEncased()) return neighborState;
		EncasedView.open();
		return EmbeddedBlocksImpl.throughCasing(level, neighborPos, neighborState);
	}

	@ModifyVariable(method = "canSurvive", at = @At("HEAD"), argsOnly = true)
	private LevelReader frozenLib$openEncasedView(LevelReader level) {
		if (EmbedRulesImpl.get(BlockState.class.cast(this)).seesEncased()) EncasedView.open();
		return level;
	}

	@ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
	private boolean frozenLib$closeEncasedView(
		boolean original,
		@Local(argsOnly = true) LevelReader level,
		@Local(argsOnly = true) BlockPos pos
	) {
		final BlockState state = BlockState.class.cast(this);
		if (EmbedRulesImpl.get(state).seesEncased()) EncasedView.close();
		return original
			|| CellPartContext.heldByHost(level, pos, state)
			|| EmbeddedBlocksImpl.survivesOnContents(level, pos, state);
	}

	@ModifyReturnValue(method = "updateShape", at = @At("RETURN"))
	private BlockState frozenLib$updateCell(
		BlockState updated,
		@Local(argsOnly = true) LevelReader level,
		@Local(argsOnly = true) ScheduledTickAccess ticks,
		@Local(argsOnly = true, ordinal = 0) BlockPos pos,
		@Local(argsOnly = true) Direction directionToNeighbor,
		@Local(argsOnly = true, ordinal = 1) BlockPos neighborPos,
		@Local(argsOnly = true) BlockState neighborState,
		@Local(argsOnly = true) RandomSource random
	) {
		final BlockState state = BlockState.class.cast(this);
		if (EmbedRulesImpl.get(state).seesEncased()) EncasedView.close();
		final LevelChunkSection section = this.frozenLib$mayHoldContent ? EmbeddedBlocksImpl.section(level, pos) : null;
		final BlockState result = EmbeddedBlocksImpl.updateShapes(
			level,
			ticks,
			pos,
			state,
			updated,
			directionToNeighbor,
			neighborPos,
			neighborState,
			random,
			section
		);
		if (section == null || this.isAir() || !this.getFluidState().isEmpty()) return result;

		final LoggedFluidSection storage = LoggedFluidStorage.of(section);
		final int x = pos.getX() & 15;
		final int y = pos.getY() & 15;
		final int z = pos.getZ() & 15;
		final FluidState logged = storage.frozenLib$getLoggedFluid(x, y, z);
		if (logged.isEmpty()) return result;

		ticks.scheduleTick(pos, logged.getType(), EmbeddedFluidsImpl.tickDelay(level, pos, logged));
		if (!logged.isSource()) EmbeddedFluidsImpl.scheduleOtherSides(ticks, level, pos, logged.getType(), storage.frozenLib$getSides(x, y, z));
		return result;
	}

	@Inject(method = "handleNeighborChanged", at = @At("TAIL"))
	private void frozenLib$handlePartsNeighborChanged(
		Level level,
		BlockPos pos,
		Block block,
		@Nullable Orientation orientation,
		boolean movedByPiston,
		CallbackInfo info
	) {
		if (this.frozenLib$mayHoldContent && level instanceof ServerLevel serverLevel) {
			EmbeddedBlocksImpl.neighbourChanged(serverLevel, pos, block, orientation, movedByPiston);
		}
	}

	@Unique
	@Override
	public int frozenLib$getCellIndex() {
		return this.frozenLib$cellIndex;
	}

	@Unique
	@Override
	public void frozenLib$setCellIndex(int index) {
		this.frozenLib$cellIndex = index;
	}

	@Unique
	@Override
	public boolean frozenLib$mayHoldContent() {
		return this.frozenLib$mayHoldContent;
	}

	@Unique
	@Override
	public void frozenLib$markMayHoldContent() {
		this.frozenLib$mayHoldContent = true;
	}
}
