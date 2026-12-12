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

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.frozenblock.lib.embedding.impl.client.PartDisplays;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(BlockEntityRenderState.class)
public abstract class BlockEntityRenderStateMixin {

	@Inject(method = "extractBase", at = @At("HEAD"))
	private static void frozenLib$showEmbedded(
		CallbackInfo info,
		@Local(argsOnly = true) LocalRef<ModelFeatureRenderer.CrumblingOverlay> breakProgress,
		@Local(argsOnly = true) BlockEntity blockEntity,
		@Local(argsOnly = true) BlockEntityRenderState state
	) {
		PartDisplays.setOffsetFrom(blockEntity, state);
		if (breakProgress != null && breakProgress.get() != null) breakProgress.set(PartDisplays.tryCreateOffsetCrumblingOverlay(blockEntity, breakProgress.get()));
	}
}
