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

package net.frozenblock.lib.embedding.mixin.client.block_entity;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.MovingCellContents;
import net.frozenblock.lib.embedding.impl.client.MovingCellRenderState;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.PistonHeadRenderer;
import net.minecraft.client.renderer.blockentity.state.PistonHeadRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(PistonHeadRenderer.class)
public abstract class PistonHeadRendererMixin {

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void frozenLib$extractMovingParts(
		PistonMovingBlockEntity blockEntity,
		PistonHeadRenderState state,
		float partialTicks,
		Vec3 cameraPosition,
		@Nullable ModelFeatureRenderer.CrumblingOverlay breakProgress,
		CallbackInfo info
	) {
		final MovingBlockRenderState primary = state.block;
		final EmbeddedBlocksImpl.Contents contents = blockEntity instanceof MovingCellContents moving ? moving.frozenLib$getContents() : null;
		if (primary == null || contents == null || contents.parts().isEmpty()) {
			((MovingCellRenderState) state).frozenLib$setMovingParts(List.of());
			return;
		}

		final List<MovingCellRenderState.MovingPart> parts = new ArrayList<>(contents.parts().size());
		for (Embed part : contents.parts()) {
			if (part.state().getRenderShape() != RenderShape.MODEL) continue;

			final MovingBlockRenderState block = new MovingBlockRenderState();
			block.randomSeedPos = primary.randomSeedPos;
			block.blockPos = primary.blockPos;
			block.blockState = part.state();
			block.biome = primary.biome;
			block.cardinalLighting = primary.cardinalLighting;
			block.lightEngine = primary.lightEngine;
			parts.add(new MovingCellRenderState.MovingPart(block, part.offset()));
		}
		((MovingCellRenderState) state).frozenLib$setMovingParts(List.copyOf(parts));
	}

	@Inject(method = "submit", at = @At("TAIL"))
	private void frozenLib$submitMovingParts(
		PistonHeadRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		CameraRenderState camera,
		CallbackInfo info
	) {
		if (state.block == null) return;

		for (MovingCellRenderState.MovingPart part : ((MovingCellRenderState) state).frozenLib$getMovingParts()) {
			poseStack.pushPose();
			poseStack.translate(state.xOffset + part.offset().x, state.yOffset + part.offset().y, state.zOffset + part.offset().z);
			submitNodeCollector.submitMovingBlock(poseStack, part.block(), 0);
			poseStack.popPose();
		}
	}
}
