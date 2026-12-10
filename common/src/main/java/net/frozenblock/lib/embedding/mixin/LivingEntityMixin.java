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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Optional;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Shadow
	private Optional<BlockPos> lastClimbablePos;

	@Unique
	private Level frozenLib$footingLevel;
	@Unique
	private BlockPos frozenLib$footingPos;

	@ModifyReceiver(
		method = {"travelInAir", "playBlockFallSound"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private Level frozenLib$noteFooting(Level level, BlockPos pos) {
		this.frozenLib$footingLevel = level;
		this.frozenLib$footingPos = pos;
		return level;
	}

	@ModifyExpressionValue(
		method = "travelInAir",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$memberBelow(BlockState state) {
		return EmbeddedBlocksImpl.footing(this.frozenLib$footingLevel, this.frozenLib$footingPos, state, Entity.class.cast(this), EmbeddedBlocksImpl.MOVEMENT_DEPTH);
	}

	@ModifyExpressionValue(
		method = "playBlockFallSound",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$memberLandedOn(BlockState state) {
		return EmbeddedBlocksImpl.footing(this.frozenLib$footingLevel, this.frozenLib$footingPos, state, Entity.class.cast(this), EmbeddedBlocksImpl.EFFECT_DEPTH);
	}

	@ModifyReturnValue(method = "onClimbable", at = @At("RETURN"))
	private boolean frozenLib$climbParts(boolean original) {
		final LivingEntity entity = LivingEntity.class.cast(this);
		if (original || entity.isSpectator()) return original;

		final BlockPos climbable = EmbeddedBlocksImpl.climbable(entity.level(), entity);
		if (climbable == null) return false;

		this.lastClimbablePos = Optional.of(climbable);
		return true;
	}
}
