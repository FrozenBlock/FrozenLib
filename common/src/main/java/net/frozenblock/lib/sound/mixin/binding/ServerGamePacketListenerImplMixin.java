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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.frozenblock.lib.sound.impl.binding.SoundBinding;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {

	@Shadow
	public ServerPlayer player;

	@WrapOperation(
		method = "tickPlayer",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;doTick()V"
		)
	)
	private void frozenLib$tickAsEmitter(ServerPlayer player, Operation<Void> original) {
		final boolean entered = SoundBinding.enter(player.level(), player, null);
		try {
			original.call(player);
		} finally {
			if (entered) SoundBinding.exit();
		}
	}

	@WrapOperation(
		method = "handleAttack",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;attack(Lnet/minecraft/world/entity/Entity;)V"
		)
	)
	private void frozenLib$attackAsEmitter(ServerPlayer player, Entity target, Operation<Void> original) {
		final boolean entered = SoundBinding.enter(player.level(), player, target);
		try {
			original.call(player, target);
		} finally {
			if (entered) SoundBinding.exit();
		}
	}

	@WrapOperation(
		method = "handleInteract",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;interactOn(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/InteractionResult;"
		)
	)
	private InteractionResult frozenLib$interactAsEmitter(
		ServerPlayer player,
		Entity target,
		InteractionHand hand,
		Vec3 location,
		Operation<InteractionResult> original
	) {
		final boolean entered = SoundBinding.enter(player.level(), player, target);
		try {
			return original.call(player, target, hand, location);
		} finally {
			if (entered) SoundBinding.exit();
		}
	}

	@WrapMethod(method = "handleUseItem")
	private void frozenLib$useItemAsEmitter(ServerboundUseItemPacket packet, Operation<Void> original) {
		this.frozenLib$handleAsEmitter(packet, original);
	}

	@WrapMethod(method = "handleUseItemOn")
	private void frozenLib$useItemOnAsEmitter(ServerboundUseItemOnPacket packet, Operation<Void> original) {
		this.frozenLib$handleAsEmitter(packet, original);
	}

	@WrapMethod(method = "handlePlayerAction")
	private void frozenLib$actAsEmitter(ServerboundPlayerActionPacket packet, Operation<Void> original) {
		this.frozenLib$handleAsEmitter(packet, original);
	}

	@WrapMethod(method = "handlePunch")
	private void frozenLib$swingAsEmitter(ServerboundPunchPacket packet, Operation<Void> original) {
		this.frozenLib$handleAsEmitter(packet, original);
	}

	@WrapMethod(method = "handlePlayerCommand")
	private void frozenLib$commandAsEmitter(ServerboundPlayerCommandPacket packet, Operation<Void> original) {
		this.frozenLib$handleAsEmitter(packet, original);
	}

	@WrapMethod(method = "handleMovePlayer")
	private void frozenLib$moveAsEmitter(ServerboundMovePlayerPacket packet, Operation<Void> original) {
		this.frozenLib$handleAsEmitter(packet, original);
	}

	@Unique
	private void frozenLib$handleAsEmitter(Packet<?> packet, Operation<Void> original) {
		final boolean entered = SoundBinding.enter(this.player.level(), this.player, null);
		try {
			original.call(packet);
		} finally {
			if (entered) SoundBinding.exit();
		}
	}
}
