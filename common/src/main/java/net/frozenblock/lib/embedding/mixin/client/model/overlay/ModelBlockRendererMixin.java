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

package net.frozenblock.lib.embedding.mixin.client.model.overlay;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.client.BlockOverlays;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(ModelBlockRenderer.class)
public abstract class ModelBlockRendererMixin {

	@ModifyReturnValue(method = "getTintColor", at = @At("RETURN"))
	private int frozenLib$overlayTint(
		int original,
		@Local(argsOnly = true) BlockAndTintGetter level,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) int tintIndex
	) {
		return BlockOverlays.isTint(tintIndex) ? BlockOverlays.tintColor(level, state, pos, tintIndex) : original;
	}
}
