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

package net.frozenblock.lib.sound.mixin.client.binding;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.sound.client.impl.binding.ClientSoundBinding;
import net.frozenblock.lib.sound.client.impl.binding.EmitterSoundInstance;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@ClientOnly
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

	@WrapOperation(
		method = {
			"playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
			"playLocalSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V",
			"playPlayerSound(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"
		},
		at = @At(
			value = "NEW",
			target = "(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFLnet/minecraft/world/entity/Entity;J)Lnet/minecraft/client/resources/sounds/EntityBoundSoundInstance;"
		)
	)
	private EntityBoundSoundInstance frozenLib$playOutWhenRemoved(
		SoundEvent event,
		SoundSource source,
		float volume,
		float pitch,
		Entity entity,
		long seed,
		Operation<EntityBoundSoundInstance> original
	) {
		return new EmitterSoundInstance(event, source, volume, pitch, entity, seed);
	}

	@ModifyArg(
		method = {
			"playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
			"playLocalSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V",
			"playPlayerSound(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/sounds/SoundManager;play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;"
		)
	)
	private SoundInstance frozenLib$capEntitySound(SoundInstance instance) {
		return ClientSoundBinding.capped(instance);
	}

	@ModifyArg(
		method = "playSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/sounds/SoundManager;play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;"
		)
	)
	private SoundInstance frozenLib$bindSound(
		SoundInstance instance,
		@Local(argsOnly = true) SoundEvent sound,
		@Local(argsOnly = true, ordinal = 0) float volume,
		@Local(argsOnly = true, ordinal = 1) float pitch,
		@Local(argsOnly = true) long seed
	) {
		return ClientSoundBinding.bind(instance, sound, volume, pitch, seed);
	}

	@ModifyArg(
		method = "playSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/sounds/SoundManager;playDelayed(Lnet/minecraft/client/resources/sounds/SoundInstance;I)V"
		),
		index = 0
	)
	private SoundInstance frozenLib$bindDelayedSound(
		SoundInstance instance,
		@Local(argsOnly = true) SoundEvent sound,
		@Local(argsOnly = true, ordinal = 0) float volume,
		@Local(argsOnly = true, ordinal = 1) float pitch,
		@Local(argsOnly = true) long seed
	) {
		return ClientSoundBinding.bind(instance, sound, volume, pitch, seed);
	}

	@WrapOperation(
		method = "tickNonPassenger",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;tick()V"
		)
	)
	private void frozenLib$tickAsEmitter(Entity entity, Operation<Void> original) {
		final boolean entered = ClientSoundBinding.enter(entity);
		try {
			original.call(entity);
		} finally {
			if (entered) ClientSoundBinding.exit();
		}
	}

	@WrapOperation(
		method = "tickPassenger",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;rideTick()V"
		)
	)
	private void frozenLib$rideTickAsEmitter(Entity entity, Operation<Void> original) {
		final boolean entered = ClientSoundBinding.enter(entity);
		try {
			original.call(entity);
		} finally {
			if (entered) ClientSoundBinding.exit();
		}
	}
}
