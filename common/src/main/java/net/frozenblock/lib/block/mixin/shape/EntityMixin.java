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
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.frozenblock.lib.block.impl.shape.TurnedSlides;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = Entity.class, priority = 1100)
public abstract class EntityMixin implements TurnedSlides.Sliding {

	@Shadow
	public boolean verticalCollisionBelow;
	@Unique
	private double @Nullable [] frozenLib$met;
	@Unique
	private double @Nullable [] frozenLib$kept;
	@Unique
	private boolean frozenLib$slipping;

	@Shadow
	public abstract float maxUpStep();

	@Shadow
	public abstract Vec3 getDeltaMovement();

	@Shadow
	protected abstract double getEntityBounciness();

	@Shadow
	public abstract boolean isSuppressingBounce();

	@Shadow
	public abstract boolean canSimulateMovement();

	@Shadow
	public abstract void setDeltaMovement(Vec3 deltaMovement);

	@ModifyVariable(method = "collide", at = @At("HEAD"), argsOnly = true)
	private Vec3 frozenLib$startMove(Vec3 movement) {
		TurnedSlides.begin(Entity.class.cast(this).getBoundingBox(), movement);
		this.frozenLib$met = null;
		this.frozenLib$slipping = false;
		return movement;
	}

	@ModifyReturnValue(method = "collide", at = @At("RETURN"))
	private Vec3 frozenLib$slideAlongTurnedBoxes(Vec3 collided, @Local(argsOnly = true) Vec3 movement) {
		return TurnedSlides.move(Entity.class.cast(this), movement, collided);
	}

	@Unique
	@Override
	public void frozenLib$slidAlong(double[] met, boolean slipping) {
		final double[] kept = TurnedSlides.keep(met, this.frozenLib$kept);
		this.frozenLib$kept = kept;
		this.frozenLib$met = kept;
		this.frozenLib$slipping = slipping;
	}

	@ModifyArg(
		method = "move",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;setOnGroundWithMovement(ZZLnet/minecraft/world/phys/Vec3;)V"
		),
		index = 0
	)
	private boolean frozenLib$slipDownSteepFaces(boolean onGround) {
		if (!this.frozenLib$slipping) return onGround;

		this.verticalCollisionBelow = false;
		return false;
	}

	@ModifyArg(
		method = "restituteMovementAfterCollisions*",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"
		)
	)
	private Vec3 frozenLib$keepSlidingSpeed(Vec3 restituted) {
		final double[] met = this.frozenLib$met;
		if (met == null) return restituted;

		this.frozenLib$met = null;
		final Vec3 current = this.getDeltaMovement();
		final double[] speed = TurnedSlides.speed(current.x, current.y, current.z, met, this.isSuppressingBounce() ? 0D : this.getEntityBounciness());

		return new Vec3(speed[0], this.frozenLib$slipping ? speed[1] : restituted.y, speed[2]);
	}

	@ModifyExpressionValue(
		method = "move",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getBlockSpeedFactor()F"
		)
	)
	private float frozenLib$keepSpeedOfMovesBarelyCut(float factor) {
		final double[] met = this.frozenLib$met;
		if (met == null) return factor;

		this.frozenLib$met = null;
		if (!this.canSimulateMovement()) return factor;

		final Vec3 current = this.getDeltaMovement();
		final double[] speed = TurnedSlides.speed(current.x, current.y, current.z, met, this.isSuppressingBounce() ? 0D : this.getEntityBounciness());
		this.setDeltaMovement(new Vec3(speed[0], this.frozenLib$slipping ? speed[1] : current.y, speed[2]));

		return factor;
	}

	@ModifyExpressionValue(
		method = "collide",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;collectCandidateStepUpHeights(Lnet/minecraft/world/phys/AABB;Ljava/util/List;FF)[F"
		),
		require = 0
	)
	private float[] frozenLib$stepOntoTurnedBoxes(
		float[] heights,
		@Local(argsOnly = true) Vec3 movement,
		@Local(ordinal = 1) AABB grounded,
		@Local(ordinal = 1) List<VoxelShape> colliders,
		@Local float skip
	) {
		return OrientedShape.withStepHeights(heights, grounded, movement.x, movement.z, colliders, this.maxUpStep(), skip);
	}
}
