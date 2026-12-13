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

package net.frozenblock.lib.embedding.mixin.mod_compat.lithium.collision;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.block.impl.shape.feature.LoadedBlockShapeFeatures;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = {
	"net.caffeinemc.mods.lithium.common.entity.movement.ChunkAwareBlockCollisionSweeperVoxelShape",
	"net.caffeinemc.mods.lithium.common.entity.movement.ChunkAwareBlockCollisionSweeperBlockPos"
})
public abstract class CollisionSweeperComputeNextMixin {

	@ModifyVariable(
		method = {"computeNext()Lnet/minecraft/world/phys/shapes/VoxelShape;", "computeNext()Lnet/minecraft/core/BlockPos$MutableBlockPos;"},
		at = @At("STORE"),
		name = "edgesHit",
		require = 0
	)
	private int frozenLib$meetDiagonalCollisions(int edgesHit) {
		return edgesHit >= 2 && LoadedBlockShapeFeatures.hasDiagonalCollisions() ? 1 : edgesHit;
	}

	@ModifyExpressionValue(
		method = {"computeNext()Lnet/minecraft/world/phys/shapes/VoxelShape;", "computeNext()Lnet/minecraft/core/BlockPos$MutableBlockPos;"},
		at = @At(
			value = "INVOKE",
			target = "canInteractWithBlock(Lnet/minecraft/world/level/block/state/BlockState;I)Z"
		),
		require = 0
	)
	private boolean frozenLib$largeMembers(
		boolean original,
		@Local(name = "state") BlockState state,
		@Local(name = "edgesHit") int edgesHit,
		@Local(name = "x") int x,
		@Local(name = "y") int y,
		@Local(name = "z") int z
	) {
		if (original || edgesHit != 1 || !EmbedRulesImpl.mayHoldContent(state)) return original;

		final LevelChunkSection section = ((CollisionSweeperAccessor) this).frozenLib$getCachedChunkSection();
		return section != null && EmbeddedBlocksImpl.hasLargeMember(section, x & 15, y & 15, z & 15);
	}

	@ModifyExpressionValue(
		method = {"computeNext()Lnet/minecraft/world/phys/shapes/VoxelShape;", "computeNext()Lnet/minecraft/core/BlockPos$MutableBlockPos;"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/phys/shapes/CollisionContext;getCollisionShape(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/CollisionGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		),
		require = 0
	)
	private VoxelShape frozenLib$addMemberCollisions(
		VoxelShape shape,
		@Local(name = "state") BlockState state
	) {
		if (!EmbedRulesImpl.mayHoldContent(state)) return shape;

		final CollisionSweeperAccessor sweeper = (CollisionSweeperAccessor) this;
		final LevelChunkSection section = sweeper.frozenLib$getCachedChunkSection();
		return section == null
			? shape
			: EmbeddedBlocksImpl.withMembers(section, sweeper.frozenLib$getWorld(), sweeper.frozenLib$getPos(), shape, sweeper.frozenLib$getContext());
	}
}
