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

package net.frozenblock.lib.block.mixin.shape;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.ReachingState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin implements ReachingState {

	@Shadow
	@Nullable
	private BlockBehaviour.BlockStateBase.Cache cache;
	@Shadow
	private VoxelShape occlusionShape;
	@Unique
	private boolean frozenLib$reachesOut;

	@Unique
	@Override
	public boolean frozenLib$reachesOut() {
		return this.frozenLib$reachesOut;
	}

	@Unique
	@Override
	public void frozenLib$setReachesOut(boolean reachesOut) {
		this.frozenLib$reachesOut = reachesOut;
	}

	@ModifyReturnValue(
		method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
		at = @At("RETURN")
	)
	private VoxelShape frozenLib$collisionFromFiles(
		VoxelShape original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) CollisionContext context
	) {
		return BlockShapes.collision(BlockState.class.cast(this), level, pos, context, original);
	}

	@WrapOperation(
		method = "initCache",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase;occlusionShapesByFace:[Lnet/minecraft/world/phys/shapes/VoxelShape;",
			opcode = Opcodes.PUTFIELD,
			ordinal = 2
		)
	)
	private void frozenLib$publishFilledFaces(BlockBehaviour.BlockStateBase state, VoxelShape[] faces, Operation<Void> original) {
		for (Direction direction : Direction.values()) faces[direction.ordinal()] = this.occlusionShape.getFaceShape(direction);
		original.call(state, faces);
	}

	@Inject(method = "initCache", at = @At("HEAD"))
	private void frozenLib$forgetMovingCollision(CallbackInfo info) {
		if (BlockShapes.movingCollision(BlockState.class.cast(this))) this.cache = null;
	}

	@ModifyExpressionValue(
		method = "initCache",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;hasDynamicShape()Z"
		)
	)
	private boolean frozenLib$movingCollisionIsDynamic(boolean original) {
		return original || BlockShapes.movingCollision(BlockState.class.cast(this));
	}
}
