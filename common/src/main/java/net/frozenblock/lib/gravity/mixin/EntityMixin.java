/*
 * Copyright (C) 2024-2026 FrozenBlock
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

package net.frozenblock.lib.gravity.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.gravity.api.GravityAPI;
import net.frozenblock.lib.gravity.impl.EntityGravityInterface;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin implements EntityGravityInterface {

	@Shadow
	public double fallDistance;

	// TODO: convert to directional
	/*@WrapOperation(method = "getGravity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getDefaultGravity()D"))
	private double getGravity(Entity instance, Operation<Double> original) {
		return original.call(instance) * GravityAPI.calculateGravity(instance).length();
	}*/

	@Inject(method = "checkFallDamage", at = @At("TAIL"))
	private void frozenLib$checkFallDamage(boolean onGround, BlockState onState, BlockPos pos, CallbackInfo info) {
		final Vec3 gravity = GravityAPI.calculateGravity(Entity.class.cast(this));
		if (gravity != GravityAPI.DEFAULT_GRAVITY) this.fallDistance *= gravity.length();
	}

	@WrapOperation(
		method = "applyGravity",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;addDeltaMovement(DDD)V"
		)
	)
	public void frozenLib$applyGravity(
		Entity instance, double xd, double yd, double zd, Operation<Void> original,
		@Local(name = "gravity") double gravity
	) {
		final Vec3 direction = GravityAPI.calculateGravity(Entity.class.cast(this));
		if (direction == GravityAPI.DEFAULT_GRAVITY) {
			original.call(instance, xd, yd, zd);
			return;
		}

		original.call(instance, xd - direction.x * gravity, yd + gravity - direction.y * gravity, zd - direction.z * gravity);
	}

	@Unique
	@Override
	public double frozenLib$getGravity() {
		return 0.04D;
	}

	@Unique
	@Override
	public Vec3 frozenLib$getEffectiveGravity() {
		final Entity entity = Entity.class.cast(this);
		return GravityAPI.calculateGravity(entity).scale(this.frozenLib$getGravity());
	}
}
