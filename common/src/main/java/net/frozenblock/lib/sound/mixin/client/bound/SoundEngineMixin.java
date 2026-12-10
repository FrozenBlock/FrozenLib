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

package net.frozenblock.lib.sound.mixin.client.bound;

import net.frozenblock.lib.sound.client.impl.bound.BoundSoundsClient;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(SoundEngine.class)
public class SoundEngineMixin {

	@Inject(method = "reload", at = @At("HEAD"))
	private void frozenLib$restartBoundSounds(CallbackInfo info) {
		BoundSoundsClient.beforeEngineReload(SoundEngine.class.cast(this));
	}

	@Inject(method = "stop(Lnet/minecraft/resources/Identifier;Lnet/minecraft/sounds/SoundSource;)V", at = @At("HEAD"))
	private void frozenLib$stopWaitingSongs(@Nullable Identifier sound, @Nullable SoundSource source, CallbackInfo info) {
		BoundSoundsClient.beforeStopSounds(sound, source);
	}
}
