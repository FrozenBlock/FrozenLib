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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.sound.client.impl.bound.BoundSoundsClient;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.LevelEventHandler;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.item.JukeboxSong;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(LevelEventHandler.class)
public class LevelEventHandlerMixin {

	@WrapOperation(
		method = "playJukeboxSong",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/sounds/SoundManager;play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;"
		)
	)
	private SoundEngine.PlayResult frozenLib$playBoundJukeboxSong(
		SoundManager soundManager,
		SoundInstance instance,
		Operation<SoundEngine.PlayResult> original,
		@Local(argsOnly = true) Holder<JukeboxSong> song,
		@Local(argsOnly = true) BlockPos pos
	) {
		BoundSoundsClient.playJukebox(pos, song);
		return SoundEngine.PlayResult.STARTED;
	}

	@Inject(method = "stopJukeboxSong", at = @At("HEAD"))
	private void frozenLib$stopBoundJukeboxSong(BlockPos pos, CallbackInfo info) {
		BoundSoundsClient.stopJukebox(pos);
	}
}
