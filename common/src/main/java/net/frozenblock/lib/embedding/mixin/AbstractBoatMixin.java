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
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractBoat.class)
public abstract class AbstractBoatMixin {

	@Unique
	private static final double FROZENLIB$BOTTOM_DEPTH = 0.001D;
	@Unique
	private Level frozenLib$footingLevel;
	@Unique
	private BlockPos frozenLib$footingPos;
	@Unique
	private BlockGetter frozenLib$hullLevel;
	@Unique
	private BlockPos frozenLib$hullPos;

	@ModifyReceiver(
		method = "getGroundFriction",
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
		method = "getGroundFriction",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$standOnSurface(BlockState state) {
		return EmbeddedBlocksImpl.footing(this.frozenLib$footingLevel, this.frozenLib$footingPos, state, Entity.class.cast(this), FROZENLIB$BOTTOM_DEPTH);
	}

	@ModifyReceiver(
		method = "getGroundFriction",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		)
	)
	private BlockState frozenLib$noteHull(BlockState state, BlockGetter level, BlockPos pos) {
		this.frozenLib$hullLevel = level;
		this.frozenLib$hullPos = pos;
		return state;
	}

	@ModifyExpressionValue(
		method = "getGroundFriction",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		)
	)
	private VoxelShape frozenLib$membersUnderHull(VoxelShape shape) {
		return EmbeddedBlocksImpl.withMembers(this.frozenLib$hullLevel, this.frozenLib$hullPos, shape, CollisionContext.empty());
	}

	@ModifyExpressionValue(
		method = {"getWaterLevelAbove", "checkInWater", "isUnderwater"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$onlySidesUnderHull(
		FluidState original,
		@Local(name = "pos") BlockPos.MutableBlockPos pos
	) {
		final Entity boat = Entity.class.cast(this);
		return DividedFluids.touching(boat.level(), pos, original, boat.getBoundingBox());
	}
}
