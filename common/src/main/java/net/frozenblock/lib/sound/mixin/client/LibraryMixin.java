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

import com.mojang.blaze3d.audio.Library;
import net.frozenblock.lib.sound.client.impl.filter.FilterUploader;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(Library.class)
public class LibraryMixin {

	@Shadow
	private long currentDevice;

	@Inject(method = "init", at = @At("TAIL"))
	private void frozenLib$startAudioFilters(CallbackInfo info) {
		FilterUploader.start(this.currentDevice);
	}

	@Inject(method = "cleanup", at = @At("HEAD"))
	private void frozenLib$stopAudioFilters(CallbackInfo info) {
		FilterUploader.stop();
	}
}
