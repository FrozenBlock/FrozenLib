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

package net.frozenblock.lib.embedding.mixin.piston;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.MovingCellContents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PistonMovingBlockEntity.class)
public abstract class PistonMovingBlockEntityMixin implements MovingCellContents {

	@Unique
	private static final String FROZENLIB$ENCASED = "frozenlib:encased";
	@Unique
	@Nullable private EmbeddedBlocksImpl.Contents frozenLib$contents;

	@Unique
	@Override
	public void frozenLib$setContents(EmbeddedBlocksImpl.Contents contents) {
		this.frozenLib$contents = contents.isEmpty() ? null : contents;
	}

	@Unique
	@Override
	public @Nullable EmbeddedBlocksImpl.Contents frozenLib$getContents() {
		return this.frozenLib$contents;
	}

	@Unique
	@Override
	public void frozenLib$placeContents(Level level, BlockPos pos) {
		final EmbeddedBlocksImpl.Contents contents = this.frozenLib$contents;
		this.frozenLib$contents = null;
		if (contents != null && !level.isClientSide()) EmbeddedBlocksImpl.placeMoved(level, pos, contents);
	}

	@WrapOperation(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"
		)
	)
	private static boolean frozenLib$placeMovedContents(
		Level level,
		BlockPos pos,
		BlockState state,
		int flags,
		Operation<Boolean> original,
		@Local(argsOnly = true) PistonMovingBlockEntity entity
	) {
		final boolean placed = original.call(level, pos, state, flags);
		((MovingCellContents) entity).frozenLib$placeContents(level, pos);
		return placed;
	}

	@WrapOperation(
		method = "finalTick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$placeFinishedContents(Level level, BlockPos pos, BlockState state, Operation<Boolean> original) {
		final boolean placed = original.call(level, pos, state);
		this.frozenLib$placeContents(level, pos);
		return placed;
	}

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void frozenLib$loadContents(ValueInput input, CallbackInfo info) {
		final List<Embed> parts = input.read(CellPartStorage.KEY, CellPartStorage.LIST_CODEC).orElse(List.of());
		final EncasedTile encased = input.read(FROZENLIB$ENCASED, EncasedTile.CODEC).orElse(null);
		this.frozenLib$setContents(new EmbeddedBlocksImpl.Contents(parts, encased));
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void frozenLib$saveContents(ValueOutput output, CallbackInfo info) {
		final EmbeddedBlocksImpl.Contents contents = this.frozenLib$contents;
		if (contents == null) return;

		if (!contents.parts().isEmpty()) output.store(CellPartStorage.KEY, CellPartStorage.LIST_CODEC, contents.parts());
		if (contents.encased() != null) output.store(FROZENLIB$ENCASED, EncasedTile.CODEC, contents.encased());
	}

	@ModifyReturnValue(method = "getUpdateTag", at = @At("RETURN"))
	private CompoundTag frozenLib$keepEncasedDataOnServer(CompoundTag tag) {
		tag.getCompound(FROZENLIB$ENCASED).ifPresent(encased -> encased.remove("block_entity"));
		return tag;
	}
}
