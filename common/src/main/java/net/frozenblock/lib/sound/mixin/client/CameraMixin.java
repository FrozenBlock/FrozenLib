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

package net.frozenblock.lib.sound.mixin.client;

import net.frozenblock.lib.sound.client.impl.filter.AudioFilterEngine;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(Camera.class)
public class CameraMixin {

	@Shadow
	@Nullable
	private Level level;
	@Shadow
	private Vec3 position;
	@Shadow
	@Final
	private BlockPos.MutableBlockPos blockPosition;
	@Shadow
	private boolean initialized;

	@Inject(method = "tick", at = @At("TAIL"))
	private void frozenLib$tickAudioFilters(CallbackInfo info) {
		if (this.frozenLib$isMainCamera()) AudioFilterEngine.tickListener(this.level, this.blockPosition, this.position, this.initialized);
	}

	@Inject(method = "reset", at = @At("TAIL"))
	private void frozenLib$resetAudioFilters(CallbackInfo info) {
		if (this.frozenLib$isMainCamera()) AudioFilterEngine.resetListener();
	}

	@Unique
	private boolean frozenLib$isMainCamera() {
		final GameRenderer renderer = Minecraft.getInstance().gameRenderer;
		return renderer != null && renderer.mainCamera() == (Object) this;
	}
}
