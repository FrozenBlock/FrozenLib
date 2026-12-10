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

package net.frozenblock.lib.networking.api.platform;

import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.networking.impl.ConfigPacketSender;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

public final class NetworkingHelperImpl {

	public static <P extends CustomPacketPayload> void registerS2CPayloadType(
		CustomPacketPayload.Type<P> type,
		StreamCodec<RegistryFriendlyByteBuf, P> codec
	) {
		PayloadTypeRegistry.clientboundPlay().register(type, codec);
	}

	public static <P extends CustomPacketPayload> void registerC2SPayloadType(
		CustomPacketPayload.Type<P> type,
		StreamCodec<RegistryFriendlyByteBuf, P> codec
	) {
		PayloadTypeRegistry.serverboundPlay().register(type, codec);
	}

	public static <P extends CustomPacketPayload> void registerS2CLargePayloadType(
		CustomPacketPayload.Type<P> type,
		StreamCodec<RegistryFriendlyByteBuf, P> codec,
		int maxSize
	) {
		PayloadTypeRegistry.clientboundPlay().registerLarge(type, codec, maxSize);
	}

	public static <P extends CustomPacketPayload> void registerC2SLargePayloadType(
		CustomPacketPayload.Type<P> type,
		StreamCodec<RegistryFriendlyByteBuf, P> codec,
		int maxSize
	) {
		PayloadTypeRegistry.serverboundPlay().registerLarge(type, codec, maxSize);
	}

	public static <P extends CustomPacketPayload> void registerGlobalServerReceiver(
		CustomPacketPayload.Type<P> type,
		NetworkingHelper.ServerPayloadHandler<P> handler
	) {
		ServerPlayNetworking.registerGlobalReceiver(type, (packet, ctx) ->
			handler.receive(packet, ctx.server(), ctx.player())
		);
	}

	public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
		ServerPlayNetworking.send(player, payload);
	}

	public static <P extends CustomPacketPayload> void registerClientboundConfigPayloadType(
		CustomPacketPayload.Type<P> type,
		StreamCodec<FriendlyByteBuf, P> codec
	) {
		PayloadTypeRegistry.clientboundConfiguration().register(type, codec);
	}

	public static <P extends CustomPacketPayload> void registerServerboundConfigPayloadType(
		CustomPacketPayload.Type<P> type,
		StreamCodec<FriendlyByteBuf, P> codec
	) {
		PayloadTypeRegistry.serverboundConfiguration().register(type, codec);
	}

	public static <P extends CustomPacketPayload> void registerGlobalServerConfigReceiver(
		CustomPacketPayload.Type<P> type,
		NetworkingHelper.ServerConfigPayloadHandler<P> handler
	) {
		ServerConfigurationNetworking.registerGlobalReceiver(type, (payload, ctx) ->
			handler.receive(payload, ctx.packetListener(), wrapFabricSender(ctx.responseSender()))
		);
	}

	public static boolean canSendConfigPacket(ServerConfigurationPacketListenerImpl handler, CustomPacketPayload.Type<?> type) {
		return ServerConfigurationNetworking.canSend(handler, type);
	}

	public static boolean canSendPlay(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return ServerPlayNetworking.canSend(player, type);
	}

	public static ConfigPacketSender getServerConfigSender(ServerConfigurationPacketListenerImpl handler) {
		return wrapFabricSender(ServerConfigurationNetworking.getSender(handler));
	}

	public static void completeConfigTask(ServerConfigurationPacketListenerImpl handler, ConfigurationTask.Type type) {
		handler.completeTask(type);
	}

	static ConfigPacketSender wrapFabricSender(PacketSender fabricSender) {
		return new ConfigPacketSender() {
			@Override
			public void sendPacket(CustomPacketPayload payload) {
				fabricSender.sendPacket(payload);
			}

			@Override
			public void disconnect(Component reason) {
				fabricSender.disconnect(reason);
			}
		};
	}
}
