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

package net.frozenblock.lib.embedding.mixin.mod_compat.moonrise;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.block.impl.clipgroup.ClipGroup;
import net.frozenblock.lib.block.impl.clipgroup.ClipGroupContext;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.frozenblock.lib.block.impl.shape.SelectionReach;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.CellSpace;
import net.frozenblock.lib.embedding.impl.ClipSections;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = Level.class, priority = 1100)
public abstract class MoonriseLevelMixin {

	@ModifyVariable(
		method = "getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
		at = @At("HEAD"),
		argsOnly = true,
		require = 0
	)
	private AABB frozenLib$classEntitiesAroundPart(AABB box) {
		return CellPartContext.offsetBox(Level.class.cast(this), box);
	}

	@ModifyVariable(method = "fastClip", at = @At("HEAD"), argsOnly = true, require = 0)
	private static ClipContext frozenLib$beginClip(
		ClipContext context,
		@Local(argsOnly = true) Level level
	) {
		((ClipSections) context).frozenLib$forgetSections();
		ClipGroup.start(level, context);
		return context;
	}

	@ModifyArg(
		method = "fastClip",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;clipWithInteractionOverride(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/phys/BlockHitResult;"
		),
		index = 3,
		require = 0
	)
	private static VoxelShape frozenLib$passThroughClipGroups(
		Vec3 from,
		Vec3 to,
		BlockPos pos,
		VoxelShape shape,
		BlockState state,
		@Local(argsOnly = true) ClipContext context
	) {
		return ((ClipGroupContext) context).frozenLib$passesThrough(state) ? Shapes.empty() : shape;
	}

	@ModifyExpressionValue(
		method = "fastClip",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;clipWithInteractionOverride(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/phys/BlockHitResult;"
		),
		require = 0
	)
	@Nullable
	private static BlockHitResult frozenLib$clipPartsReachingIn(
		@Nullable BlockHitResult hit,
		@Local(argsOnly = true) Level level,
		@Local(argsOnly = true) ClipContext context,
		@Local BlockPos.MutableBlockPos pos
	) {
		return SelectionReach.clip(level, context, pos, CellSpace.clipReaching(level, context.getFrom(), context.getTo(), pos, hit, context));
	}

	@ModifyExpressionValue(
		method = "findSupportingBlock",
		at = @At(
			value = "INVOKE",
			target = "Lca/spottedleaf/moonrise/patches/collisions/shape/CollisionVoxelShape;moonrise$getSingleAABBRepresentation()Lnet/minecraft/world/phys/AABB;"
		),
		require = 0
	)
	@Nullable
	private AABB frozenLib$supportOnTurnedBoxes(
		@Nullable AABB original,
		@Local(name = "blockCollision") VoxelShape shape
	) {
		return shape instanceof OrientedShape ? null : original;
	}

	@ModifyExpressionValue(
		method = "fastClip",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z"
		),
		require = 0
	)
	private static boolean frozenLib$visitTilesPartsReachInto(
		boolean original,
		@Local(argsOnly = true) Level level,
		@Local(argsOnly = true) ClipContext context,
		@Local BlockPos.MutableBlockPos pos
	) {
		return original && !SelectionReach.mayReach(context) && !CellSpace.mayIntrude(level, pos, context);
	}

	@ModifyExpressionValue(
		method = "fastClip",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/phys/shapes/VoxelShape;isEmpty()Z"
		),
		require = 0
	)
	private static boolean frozenLib$clipTilesPartsReachInto(
		boolean original,
		@Local(argsOnly = true) Level level,
		@Local(argsOnly = true) ClipContext context,
		@Local BlockPos.MutableBlockPos pos
	) {
		return original && !SelectionReach.mayReach(context) && !CellSpace.mayIntrude(level, pos, context);
	}

	@ModifyExpressionValue(
		method = "fastClip",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		),
		require = 0
	)
	private static FluidState frozenLib$seeLoggedFluid(
		FluidState original,
		@Local(argsOnly = true) Level level,
		@Local BlockPos.MutableBlockPos pos
	) {
		return original.isEmpty() ? level.getFluidState(pos) : original;
	}
}
