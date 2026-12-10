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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.audio.Channel;
import java.util.function.Consumer;
import net.frozenblock.lib.sound.client.impl.filter.AudioFilterEngine;
import net.frozenblock.lib.sound.client.impl.filter.FilteredChannel;
import net.frozenblock.lib.sound.client.impl.filter.SourceFilter;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(SoundEngine.class)
public class SoundEngineMixin {

	@WrapOperation(
		// FIXME: no method named this..?
		method = {"play", "playWithoutEvent"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/sounds/ChannelAccess$ChannelHandle;execute(Ljava/util/function/Consumer;)V"
		)
	)
	private void frozenLib$bindAudioFilter(
		ChannelAccess.ChannelHandle handle,
		Consumer<Channel> action,
		Operation<Void> original,
		@Local(argsOnly = true) SoundInstance instance
	) {
		final SourceFilter filter = AudioFilterEngine.play(instance, handle);
		original.call(handle, filter == null ? action : action.andThen(channel -> ((FilteredChannel) channel).frozenLib$bind(filter)));
	}

	@Inject(method = "tickInGameSound", at = @At("TAIL"))
	private void frozenLib$tickAudioFilters(CallbackInfo info) {
		AudioFilterEngine.tickSounds();
	}

	@Inject(method = "stopAll", at = @At("HEAD"))
	private void frozenLib$forgetAudioFilters(CallbackInfo info) {
		AudioFilterEngine.stopAll();
	}
}
