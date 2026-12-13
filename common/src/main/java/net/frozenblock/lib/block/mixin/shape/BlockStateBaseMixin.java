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
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.CustomShapeBlockStateBase;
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
public abstract class BlockStateBaseMixin implements CustomShapeBlockStateBase {
	@Shadow
	@Nullable private BlockBehaviour.BlockStateBase.Cache cache;
	@Shadow
	private VoxelShape occlusionShape;

	@Shadow
	protected abstract BlockState asState();

	@Unique
	private boolean frozenLib$reachesOut;
	@Unique
	private boolean frozenLib$hasFillerShape;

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

	@Unique
	@Override
	public boolean frozenLib$hasFillerShape() {
		return this.frozenLib$hasFillerShape;
	}

	@Unique
	@Override
	public void frozenLib$setHasFillerShape(boolean hasFillerShape) {
		this.frozenLib$hasFillerShape = hasFillerShape;
	}

	@ModifyReturnValue(
		method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
		at = @At("RETURN")
	)
	private VoxelShape frozenLib$tryGetOverrideCollisionShape(
		VoxelShape original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) CollisionContext context
	) {
		return BlockShapeOverrideHelper.getCollision(this.asState(), level, pos, context, original);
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
	// FIXME: what's the purpose of this? please add comments or docs as it isn't immediately clear
	private void frozenLib$publishFilledFaces(BlockBehaviour.BlockStateBase state, VoxelShape[] faces, Operation<Void> original) {
		for (Direction direction : Direction.values()) faces[direction.ordinal()] = this.occlusionShape.getFaceShape(direction);
		original.call(state, faces);
	}

	@Inject(method = "initCache", at = @At("HEAD"))
	private void frozenLib$nullifyCacheIfHasOffsetAndCustomCollision(
		CallbackInfo info,
		@Share("frozenLib$hasOffsetAndCustomCollision") LocalBooleanRef hasOffsetAndCustomCollision
	) {
		hasOffsetAndCustomCollision.set(BlockShapeOverrideHelper.hasOffsetAndCustomCollision(this.asState()));
		if (hasOffsetAndCustomCollision.get()) this.cache = null;
	}

	@ModifyExpressionValue(
		method = "initCache",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;hasDynamicShape()Z"
		)
	)
	private boolean frozenLib$actAsDynamicShapeIfHasOffsetAndCustomCollision(
		boolean original,
		@Share("frozenLib$hasOffsetAndCustomCollision") LocalBooleanRef hasOffsetAndCustomCollision
	) {
		return original || (hasOffsetAndCustomCollision != null
			? hasOffsetAndCustomCollision.get()
			: BlockShapeOverrideHelper.hasOffsetAndCustomCollision(this.asState())
		);
	}
}
