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

package net.frozenblock.lib.embedding.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.frozenblock.lib.embedding.impl.client.CellPartsClient;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

	@ModifyExpressionValue(
		method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/prediction/BlockStatePredictionHandler;isPredicting()Z"
		)
	)
	private boolean frozenLib$setPartWithoutPrediction(boolean predicting, @Local(argsOnly = true) BlockPos pos) {
		return predicting && CellPartContext.owner(ClientLevel.class.cast(this), pos) == null;
	}

	@Inject(
		method = "doAnimateTick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;animateTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V",
			shift = At.Shift.AFTER
		)
	)
	private void frozenLib$animateParts(
		int xt,
		int yt,
		int zt,
		int r,
		RandomSource animateRandom,
		@Nullable Block markerParticleTarget,
		BlockPos.MutableBlockPos pos,
		CallbackInfo info
	) {
		CellPartsClient.animateParts(ClientLevel.class.cast(this), pos, animateRandom);
	}

	@ModifyExpressionValue(
		method = "doAnimateTick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$animateFillerFluid(FluidState fluid, @Local(argsOnly = true) BlockPos.MutableBlockPos pos) {
		return fluid.isEmpty() ? EmbeddedBlocksImpl.fillerFluid(ClientLevel.class.cast(this), pos) : fluid;
	}

	@ModifyVariable(method = "doAddParticle", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private double frozenLib$offsetPartParticleX(double x) {
		return x + CellPartsClient.particleOffset().x;
	}

	@ModifyVariable(method = "doAddParticle", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private double frozenLib$offsetPartParticleY(double y) {
		return y + CellPartsClient.particleOffset().y;
	}

	@ModifyVariable(method = "doAddParticle", at = @At("HEAD"), argsOnly = true, ordinal = 2)
	private double frozenLib$offsetPartParticleZ(double z) {
		return z + CellPartsClient.particleOffset().z;
	}

	@WrapOperation(
		method = "addBreakingBlockEffects",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$hitPartState(ClientLevel level, BlockPos pos, Operation<BlockState> original) {
		final Embed part = CellPartsClient.breakingPartAt(level, pos);
		return part == null ? original.call(level, pos) : part.state();
	}

	@WrapOperation(
		method = "addBreakingParticles",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		)
	)
	private VoxelShape frozenLib$hitPartShape(BlockState state, BlockGetter level, BlockPos pos, Operation<VoxelShape> original) {
		final VoxelShape shape = original.call(state, level, pos);
		final Embed part = CellPartsClient.breakingPartAt(ClientLevel.class.cast(this), pos);
		return part == null || part.offset().equals(Vec3.ZERO) ? shape : StepSurfaces.cut(level, pos, part, shape.move(part.offset()));
	}

	@WrapOperation(
		method = "addDestroyBlockEffect",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		)
	)
	private VoxelShape frozenLib$destroyPartShape(BlockState state, BlockGetter level, BlockPos pos, Operation<VoxelShape> original) {
		final VoxelShape shape = original.call(state, level, pos);
		final Embed shown = CellPartsClient.shownPart(pos);
		final Embed part = shown != null ? shown : CellPartsClient.partOf(ClientLevel.class.cast(this), pos, state);
		return part == null || part.offset().equals(Vec3.ZERO) ? shape : StepSurfaces.cut(level, pos, part, shape.move(part.offset()));
	}
}
