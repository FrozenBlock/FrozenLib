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

package net.frozenblock.lib.embedding.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.frozenblock.lib.embedding.impl.client.CellPartsClient;
import net.frozenblock.lib.embedding.impl.client.PartDisplays;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

	@WrapOperation(
		method = "submitBlockDestroyAnimation",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(Lnet/minecraft/world/phys/Vec3;)V"
		)
	)
	private void frozenLib$getPartCrumblingOverlayOffset(
		PoseStack poseStack, Vec3 offset, Operation<Void> original,
		@Local(name = "state") BlockBreakingRenderState state
	) {
		// TODO: why can't this be added to the renderstate itself?
		original.call(poseStack, offset.add(CellPartsClient.getCrumblingOverlayOffsetAt(state.blockPos())));
	}

	@ModifyReceiver(
		method = "submitBlockEntities",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"
		)
	)
	private PoseStack frozenLib$offsetPartDisplay(
		PoseStack poseStack, double xo, double yo, double zo,
		@Local(name = "renderState") BlockEntityRenderState renderState
	) {
		PartDisplays.offsetPoseStack(poseStack, renderState);
		return poseStack;
	}
}
