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

package net.frozenblock.lib.sound.mixin.binding;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.sound.impl.binding.SoundBinding;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

	@WrapOperation(
		method = "playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"
		)
	)
	private void frozenLib$bindToEmitter(
		PlayerList players,
		@Nullable Player except,
		double x,
		double y,
		double z,
		double range,
		ResourceKey<Level> dimension,
		Packet<?> packet,
		Operation<Void> original
	) {
		final boolean bound = SoundBinding.bindPositional(ServerLevel.class.cast(this), x, y, z, packet);
		try {
			original.call(players, except, x, y, z, range, dimension, packet);
		} finally {
			if (bound) SoundBinding.endBroadcast();
		}
	}

	@WrapOperation(
		method = "playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"
		)
	)
	private void frozenLib$fallBackToPosition(
		PlayerList players,
		@Nullable Player except,
		double x,
		double y,
		double z,
		double range,
		ResourceKey<Level> dimension,
		Packet<?> packet,
		Operation<Void> original,
		@Local(argsOnly = true, ordinal = 1) Entity sourceEntity
	) {
		final boolean bound = SoundBinding.fallBackToPosition(ServerLevel.class.cast(this), sourceEntity, packet);
		try {
			original.call(players, except, x, y, z, range, dimension, packet);
		} finally {
			if (bound) SoundBinding.endBroadcast();
		}
	}

	@WrapOperation(
		method = "tickNonPassenger",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;tick()V"
		)
	)
	private void frozenLib$tickAsEmitter(Entity entity, Operation<Void> original) {
		final boolean entered = SoundBinding.enter(ServerLevel.class.cast(this), entity, null);
		try {
			original.call(entity);
		} finally {
			if (entered) SoundBinding.exit();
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
		final boolean entered = SoundBinding.enter(ServerLevel.class.cast(this), entity, null);
		try {
			original.call(entity);
		} finally {
			if (entered) SoundBinding.exit();
		}
	}
}
