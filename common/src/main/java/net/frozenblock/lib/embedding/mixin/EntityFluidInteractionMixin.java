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
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntityFluidInteraction.class)
public abstract class EntityFluidInteractionMixin {

	@ModifyExpressionValue(
		method = {
			"update(Lnet/minecraft/world/entity/Entity;Z)Z",
			"update(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;)Z"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/BlockGetter;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$onlySidesReached(
		FluidState original,
		@Local(argsOnly = true) Entity entity,
		@Local BlockPos.MutableBlockPos pos,
		@Local AABB box
	) {
		return DividedFluids.touching(entity.level(), pos, original, box);
	}

	@ModifyVariable(
		method = {
			"update(Lnet/minecraft/world/entity/Entity;Z)Z",
			"update(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;)Z"
		},
		at = @At("LOAD"),
		ordinal = 1
	)
	private double frozenLib$eyeInItsSide(
		double eyeY,
		@Local(argsOnly = true) Entity entity,
		@Local BlockPos.MutableBlockPos pos,
		@Local FluidState fluid
	) {
		return DividedFluids.eyeInside(entity.level(), pos, fluid, entity.getX(), eyeY, entity.getZ()) ? eyeY : Double.NaN;
	}
}
