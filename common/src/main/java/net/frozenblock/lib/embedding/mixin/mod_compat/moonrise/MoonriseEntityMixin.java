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
import java.util.List;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Entity.class, priority = 1100)
public abstract class MoonriseEntityMixin {

	@ModifyExpressionValue(
		method = "collide",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;calculateStepHeights(Lnet/minecraft/world/phys/AABB;Ljava/util/List;Ljava/util/List;FF)[F"
		),
		require = 0
	)
	private float[] frozenLib$stepOntoTurnedBoxes(
		float[] heights,
		@Local(argsOnly = true) Vec3 movement,
		@Local(name = "collidedYBox") AABB grounded,
		@Local(name = "stepVoxels") List<VoxelShape> voxels,
		@Local(name = "stepHeight") double stepHeight,
		@Local(name = "collided") Vec3 collided
	) {
		return OrientedShape.withStepHeights(heights, grounded, movement.x, movement.z, voxels, (float) stepHeight, (float) collided.y);
	}
}
