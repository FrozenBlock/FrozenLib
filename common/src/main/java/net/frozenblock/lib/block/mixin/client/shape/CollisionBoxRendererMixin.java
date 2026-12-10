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

package net.frozenblock.lib.block.mixin.client.shape;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.frozenblock.lib.block.client.impl.shape.CollisionDebug;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.CollisionBoxRenderer;
import net.minecraft.util.debug.DebugValueAccess;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(CollisionBoxRenderer.class)
public abstract class CollisionBoxRendererMixin {

	@WrapOperation(
		method = "emitGizmos",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/phys/shapes/VoxelShape;toAabbs()Ljava/util/List;"
		)
	)
	private List<AABB> frozenLib$drawTurnedBoxesAsTheyAre(VoxelShape shape, Operation<List<AABB>> original) {
		if (!(shape instanceof OrientedShape turned)) return original.call(shape);

		CollisionDebug.drawTurned(turned);
		return List.of();
	}

	@Inject(method = "emitGizmos", at = @At("TAIL"))
	private void frozenLib$drawMovesIntoThem(
		double camX, double camY, double camZ, DebugValueAccess debugValues, Frustum frustum, float partialTicks, CallbackInfo info
	) {
		CollisionDebug.drawMoves();
	}
}
