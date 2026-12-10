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

package net.frozenblock.lib.gravity.mixin.client;

import net.frozenblock.lib.gravity.api.GravityAPI;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Particle.class)
public class ParticleMixin {

	@Unique
	private static final double BASE_GRAVITY = 0.04D;

	@Shadow
	protected double xd;
	@Shadow
	protected double yd;
	@Shadow
	protected double zd;
	@Shadow
	@Final
	protected ClientLevel level;
	@Shadow
	public double y;
	@Shadow
	protected float gravity;

	@Inject(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/particle/Particle;move(DDD)V",
			ordinal = 0
		)
	)
	private void frozenLib$useGravity(CallbackInfo info) {
		final Vec3 direction = GravityAPI.calculateGravity(this.level, this.y);
		if (direction == GravityAPI.DEFAULT_GRAVITY) return;

		final double gravity = this.gravity * BASE_GRAVITY;
		this.xd -= direction.x * gravity;
		this.yd += gravity - direction.y * gravity;
		this.zd -= direction.z * gravity;
	}
}
