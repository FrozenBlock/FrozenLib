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

package net.frozenblock.lib.embedding.mixin.client.fluid;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	@Final
	private BlockPos.MutableBlockPos blockPosition;
	@Shadow
	private Level level;
	@Shadow
	private Vec3 position;

	@ModifyExpressionValue(
		method = "calculateFogType",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;",
			ordinal = 0
		)
	)
	private FluidState frozenLib$cameraInItsSide(FluidState original) {
		return DividedFluids.at(this.level, this.blockPosition, original, this.position.x, this.position.z);
	}

	@ModifyExpressionValue(
		method = "calculateFogType",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;",
			ordinal = 1
		)
	)
	private FluidState frozenLib$nearPlaneInItsSide(
		FluidState original,
		@Local(name = "offsetPos") Vec3 offsetPos,
		@Local(name = "checkPos") BlockPos checkPos
	) {
		return DividedFluids.at(this.level, checkPos, original, offsetPos.x, offsetPos.z);
	}
}
