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
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.function.BiPredicate;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.feature.LoadedBlockShapeFeatures;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "ca.spottedleaf.moonrise.patches.collisions.CollisionUtil")
public abstract class CollisionUtilMixin {

	@Unique
	private static final int FROZENLIB$CHECK_ONLY = 8;

	@ModifyExpressionValue(
		method = "getCollisionsForBlocksOrWorldBorder(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/List;Ljava/util/List;ILjava/util/function/BiPredicate;)Z",
		at = @At(
			value = "INVOKE",
			target = "Lca/spottedleaf/moonrise/patches/block_counting/BlockCountingChunkSection;moonrise$hasSpecialCollidingBlocks()Z"
		),
		require = 0
	)
	private static boolean frozenLib$collisionsFromFiles(
		boolean original,
		@Local(name = "section") LevelChunkSection section
	) {
		return original || BlockShapeOverrideHelper.sectionHasAnyWithLargeShape(section);
	}

	@ModifyVariable(
		method = "getCollisionsForBlocksOrWorldBorder(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/List;Ljava/util/List;ILjava/util/function/BiPredicate;)Z",
		at = @At("STORE"),
		name = "edgeCount",
		require = 0
	)
	private static int frozenLib$meetDiagonalCollisions(int edgeCount) {
		return edgeCount >= 2 && LoadedBlockShapeFeatures.hasDiagonalCollisions() ? 1 : edgeCount;
	}

	@ModifyExpressionValue(
		method = "getCollisionsForBlocksOrWorldBorder(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/List;Ljava/util/List;ILjava/util/function/BiPredicate;)Z",
		at = @At(
			value = "INVOKE",
			target = "Lca/spottedleaf/moonrise/patches/collisions/shape/CollisionVoxelShape;moonrise$getSingleAABBRepresentation()Lnet/minecraft/world/phys/AABB;"
		),
		require = 0
	)
	private static @Nullable AABB frozenLib$keepTurnedBoxes(
		@Nullable AABB original,
		@Local(name = "blockCollision") VoxelShape shape
	) {
		return shape instanceof OrientedShape ? null : original;
	}

	@ModifyVariable(method = "isJoinNonEmpty", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private static VoxelShape frozenLib$meetTurnedBoxesExactly(
		VoxelShape first,
		@Local(argsOnly = true, ordinal = 1) VoxelShape second,
		@Local(argsOnly = true) BooleanOp op
	) {
		return OrientedShape.joinStandIn(first, second, op);
	}

	@ModifyReturnValue(method = "voxelShapeIntersectNoEmpty", at = @At("RETURN"), require = 0)
	private static boolean frozenLib$overlapTurnedBoxes(
		boolean original,
		@Local(argsOnly = true) VoxelShape shape,
		@Local(argsOnly = true) AABB box
	) {
		return shape instanceof OrientedShape oriented ? oriented.intersects(box) : original;
	}

	@ModifyReturnValue(
		method = "collideX(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/AABB;D)D",
		at = @At("RETURN"),
		require = 0
	)
	private static double frozenLib$collideTurnedBoxesX(
		double original,
		@Local(argsOnly = true) VoxelShape shape,
		@Local(argsOnly = true) AABB box,
		@Local(argsOnly = true) double move
	) {
		return shape instanceof OrientedShape oriented ? oriented.collide(Direction.Axis.X, box, move) : original;
	}

	@ModifyReturnValue(
		method = "collideY(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/AABB;D)D",
		at = @At("RETURN"),
		require = 0
	)
	private static double frozenLib$collideTurnedBoxesY(
		double original,
		@Local(argsOnly = true) VoxelShape shape,
		@Local(argsOnly = true) AABB box,
		@Local(argsOnly = true) double move
	) {
		return shape instanceof OrientedShape oriented ? oriented.collide(Direction.Axis.Y, box, move) : original;
	}

	@ModifyReturnValue(
		method = "collideZ(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/AABB;D)D",
		at = @At("RETURN"),
		require = 0
	)
	private static double frozenLib$collideTurnedBoxesZ(
		double original,
		@Local(argsOnly = true) VoxelShape shape,
		@Local(argsOnly = true) AABB box,
		@Local(argsOnly = true) double move
	) {
		return shape instanceof OrientedShape oriented ? oriented.collide(Direction.Axis.Z, box, move) : original;
	}

	@ModifyReturnValue(
		method = "getCollisionsForBlocksOrWorldBorder(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/List;Ljava/util/List;ILjava/util/function/BiPredicate;)Z",
		at = @At("RETURN"),
		require = 0
	)
	private static boolean frozenLib$addMemberCollisions(
		boolean original,
		@Local(argsOnly = true) Level level,
		@Local(argsOnly = true) Entity entity,
		@Local(argsOnly = true) AABB box,
		@Local(argsOnly = true, ordinal = 0) List<VoxelShape> shapes,
		@Local(argsOnly = true) int flags,
		@Local(argsOnly = true) BiPredicate<BlockState, BlockPos> predicate
	) {
		if (predicate != null) return original;

		final boolean checkOnly = (flags & FROZENLIB$CHECK_ONLY) != 0;
		if (original && checkOnly) return true;

		return EmbeddedBlocksImpl.collideMembers(level, entity, box, checkOnly ? null : shapes) || original;
	}
}
