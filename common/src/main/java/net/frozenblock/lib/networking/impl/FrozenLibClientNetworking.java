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

package net.frozenblock.lib.networking.impl;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.frozenblock.lib.FrozenLibEarlyConstants;
import net.frozenblock.lib.block.impl.shape.BlockShapeLoader;
import net.frozenblock.lib.block.impl.shape.BlockShapePacket;
import net.frozenblock.lib.cape.api.CapeUtil;
import net.frozenblock.lib.cape.impl.networking.LoadCapeRepoPacket;
import net.frozenblock.lib.config.frozenlib_config.FrozenLibConfig;
import net.frozenblock.lib.config.v2.entry.ConfigEntry;
import net.frozenblock.lib.config.v2.impl.network.ConfigEntrySyncPacket;
import net.frozenblock.lib.config.v2.impl.network.ConfigEntrySyncUtil;
import net.frozenblock.lib.config.v2.registry.ConfigV2Registry;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.client.CellPartsClient;
import net.frozenblock.lib.embedding.impl.client.LoggedFluidsClient;
import net.frozenblock.lib.embedding.impl.family.EmbedFamilyLoader;
import net.frozenblock.lib.embedding.impl.networking.CellContentsChunkPacket;
import net.frozenblock.lib.embedding.impl.networking.CellContentsUpdatePacket;
import net.frozenblock.lib.embedding.impl.networking.CellPartBreakingPacket;
import net.frozenblock.lib.embedding.impl.networking.CellPartEventPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedBlockEntityPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedBlockEventPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedFamiliesPacket;
import net.frozenblock.lib.embedding.impl.networking.LoggedFluidsChunkPacket;
import net.frozenblock.lib.embedding.impl.networking.LoggedFluidsUpdatePacket;
import net.frozenblock.lib.event.api.events.client.ClientConnectionEvents;
import net.frozenblock.lib.file.transfer.FileTransferEvents;
import net.frozenblock.lib.file.transfer.FileTransferFailPacket;
import net.frozenblock.lib.file.transfer.FileTransferFilter;
import net.frozenblock.lib.file.transfer.FileTransferPacket;
import net.frozenblock.lib.item.impl.cooldown.CooldownChangePacket;
import net.frozenblock.lib.item.impl.cooldown.ForcedCooldownPacket;
import net.frozenblock.lib.item.impl.cooldown.SerializableItemCooldowns;
import net.frozenblock.lib.item.impl.cooldown.SerializableItemCooldownsSyncPacket;
import net.frozenblock.lib.networking.api.ClientNetworkingHelper;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.sound.client.impl.bound.BoundSoundsClient;
import net.frozenblock.lib.sound.impl.networking.BoundSoundPacket;
import net.frozenblock.lib.sound.impl.networking.BoundSoundStopPacket;
import net.frozenblock.lib.sound.impl.networking.LocalPlayerSoundPacket;
import net.frozenblock.lib.sound.impl.networking.SoundBindingPacket;
import net.frozenblock.lib.wind.client.ClientWindUtil;
import net.frozenblock.lib.wind.impl.networking.WindAccessPacket;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemCooldowns;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public final class FrozenLibClientNetworking {

	public static void registerClientReceivers() {
		ClientNetworkingHelper.registerGlobalClientReceiver(ConfigEntrySyncPacket.PACKET_TYPE, (packet, minecraft, player) ->
			ConfigEntrySyncPacket.receive(packet, null, null)
		);
		ClientConnectionEvents.DISCONNECT.register((handler, client) -> {
			for (ConfigEntry<?> config : ConfigV2Registry.allConfigEntries()) ConfigEntrySyncUtil.clearSyncData(config);
		});

		receiveLocalPlayerSoundPacket();
		ClientNetworkingHelper.registerGlobalClientReceiver(SoundBindingPacket.PACKET_TYPE, (packet, minecraft, player) -> {});
		ClientNetworkingHelper.registerGlobalClientReceiver(BoundSoundPacket.PACKET_TYPE, (packet, minecraft, player) ->
			BoundSoundsClient.receive(packet, minecraft)
		);
		ClientNetworkingHelper.registerGlobalClientReceiver(BoundSoundStopPacket.PACKET_TYPE, (packet, minecraft, player) ->
			BoundSoundsClient.receiveStop(packet, minecraft)
		);
		receiveCapeRepoPacket();
		receiveCooldownChangePacket();
		receiveForcedCooldownPacket();
		receiveSerializableItemCooldownsSyncPacket();
		receiveFileTransferPacket();
		receiveFileTransferFailPacket();
		receiveWindDebugPacket();
		receiveEmbeddingPackets();
	}

	private static void receiveEmbeddingPackets() {
		ClientConnectionEvents.DISCONNECT.register((handler, client) -> {
			EmbedFamilyLoader.forgetSynced();
			BlockShapeLoader.forgetSynced();
		});
		ClientNetworkingHelper.registerGlobalClientReceiver(BlockShapePacket.PACKET_TYPE, (packet, minecraft, player) -> {
			BlockShapeLoader.receive(packet.files());
			if (minecraft.level != null) minecraft.levelExtractor.allChanged();
		});
		ClientNetworkingHelper.registerGlobalClientReceiver(EmbedFamiliesPacket.PACKET_TYPE, (packet, minecraft, player) -> {
			if (minecraft.getConnection() == null) return;
			EmbedRulesImpl.receive(packet.sources(), minecraft.getConnection().registryAccess());
			if (minecraft.level != null) minecraft.levelExtractor.allChanged();
		});
		ClientNetworkingHelper.registerGlobalClientReceiver(LoggedFluidsChunkPacket.PACKET_TYPE, (packet, minecraft, player) ->
			LoggedFluidsClient.applyChunk(minecraft, packet)
		);
		ClientNetworkingHelper.registerGlobalClientReceiver(LoggedFluidsUpdatePacket.PACKET_TYPE, (packet, minecraft, player) ->
			LoggedFluidsClient.applyUpdate(minecraft, packet)
		);
		ClientNetworkingHelper.registerGlobalClientReceiver(CellContentsChunkPacket.PACKET_TYPE, (packet, minecraft, player) ->
			CellPartsClient.applyChunk(minecraft, packet)
		);
		ClientNetworkingHelper.registerGlobalClientReceiver(CellContentsUpdatePacket.PACKET_TYPE, (packet, minecraft, player) ->
			CellPartsClient.applyUpdate(minecraft, packet)
		);
		ClientNetworkingHelper.registerGlobalClientReceiver(CellPartBreakingPacket.PACKET_TYPE, (packet, minecraft, player) ->
			CellPartsClient.setBreaking(packet.breaker(), packet.pos(), packet.part().orElse(null))
		);
		ClientNetworkingHelper.registerGlobalClientReceiver(CellPartEventPacket.PACKET_TYPE, (packet, minecraft, player) ->
			CellPartsClient.partEvent(minecraft, packet)
		);
		ClientNetworkingHelper.registerGlobalClientReceiver(EmbedBlockEntityPacket.PACKET_TYPE, (packet, minecraft, player) ->
			CellPartsClient.applyBlockEntities(minecraft, packet)
		);
		ClientNetworkingHelper.registerGlobalClientReceiver(EmbedBlockEventPacket.PACKET_TYPE, (packet, minecraft, player) ->
			CellPartsClient.blockEvent(minecraft, packet)
		);
	}

	private static void receiveWindDebugPacket() {
		ClientNetworkingHelper.registerGlobalClientReceiver(WindAccessPacket.PACKET_TYPE, (packet, minecraft, player) ->
			ClientWindUtil.Debug.addAccessedPosition(packet.accessPos())
		);
	}

	private static void receiveLocalPlayerSoundPacket() {
		ClientNetworkingHelper.registerGlobalClientReceiver(LocalPlayerSoundPacket.PACKET_TYPE, (packet, minecraft, player) -> {
			minecraft.getSoundManager().play(
				new EntityBoundSoundInstance(
					packet.sound().value(),
					SoundSource.PLAYERS,
					packet.volume(),
					packet.pitch(),
					player,
					minecraft.level.getRandom().nextLong()
				)
			);
		});
	}

	private static void receiveCapeRepoPacket() {
		ClientNetworkingHelper.registerGlobalClientReceiver(LoadCapeRepoPacket.PACKET_TYPE, (packet, minecraft, player) -> {
			CapeUtil.registerCapesFromURL(packet.capeRepo());
		});
	}

	private static void receiveFileTransferPacket() {
		ClientNetworkingHelper.registerGlobalClientReceiver(FileTransferPacket.PACKET_TYPE, (packet, minecraft, player) -> {
			if (packet.request()) { // Sending
				final String requestPath = packet.transferPath();
				final String fileName = packet.fileName();
				final List<String> fileExtensions = packet.fileExtensions();

				if (!FileTransferFilter.isRequestAcceptable(requestPath, fileExtensions, null)) {
					FileTransferEvents.ILLEGAL_REQUEST_RECEIVE.invoker().onIllegalRequestReceived(requestPath, fileName, fileExtensions, true);
					return;
				}

				if (!FrozenLibConfig.FILE_TRANSFER_CLIENT.get()) {
					ClientNetworkingHelper.sendToServer(FileTransferFailPacket.create(requestPath, fileName, true));
					return;
				}

				FileTransferEvents.REQUEST_RECEIVE.invoker().onRequestReceived(requestPath, fileName, fileExtensions, true);

				final Path requestedPath = minecraft.gameDirectory.toPath().resolve(requestPath);
				for (String fileExtension : fileExtensions) {
					final String fixedExtension = fileExtension.startsWith(".") ? fileExtension.substring(1) : fileExtension;
					final String fileNameWithExtension = fileName + "." + fixedExtension;
					final File file = requestedPath.resolve(fileNameWithExtension).toFile();
					final File localFile = requestedPath.resolve(FileTransferPacket.LOCAL_SOURCE).resolve(fileNameWithExtension).toFile();

					final File sendingFile = file.exists() ? file : localFile.exists() ? localFile : null;
					if (sendingFile == null) continue;

					if (NetworkingHelper.connectedToIntegratedServer()) {
						FileTransferEvents.FILE_RECEIVE.invoker().onFileReceived(requestPath, fileName, sendingFile, true);
						return;
					} else {
						try {
							ClientNetworkingHelper.sendToServer(FileTransferPacket.create(requestPath, sendingFile));
							FileTransferEvents.FILE_SEND.invoker().onFileSent(requestPath, fileName, sendingFile, true);
							return;
						} catch (IOException ignored) {}
					}
				}

				FileTransferEvents.TRANSFER_FAIL.invoker().onTransferFailed(requestPath, fileName, false, true);
				ClientNetworkingHelper.sendToServer(FileTransferFailPacket.create(requestPath, fileName, true));
				FrozenLibEarlyConstants.LOGGER.debug("Unable to create and send transfer packet for file {} on client!", fileName);
			} else { // Receiving
				final String destinationPath = packet.transferPath();
				final String fileName = packet.fileName();
				final String fileNameWithoutExtension = FilenameUtils.removeExtension(fileName);

				if (!FrozenLibConfig.FILE_TRANSFER_CLIENT.get()) {
					ClientNetworkingHelper.sendToServer(FileTransferFailPacket.create(destinationPath, fileNameWithoutExtension, false));
					FileTransferEvents.REQUEST_FAIL.invoker().onRequestFailed(destinationPath, fileNameWithoutExtension, true, true);
					return;
				}

				if (!FileTransferFilter.isTransferAcceptable(destinationPath, fileName, null)) {
					FileTransferEvents.ILLEGAL_TRANSFER_RECEIVE.invoker().onIllegalTransferReceived(destinationPath, FilenameUtils.removeExtension(fileName), true);
					return;
				}

				final Path filePath = minecraft.gameDirectory.toPath().resolve(destinationPath).resolve(fileName);
				CompletableFuture.runAsync(() -> {
					try {
						FileUtils.copyInputStreamToFile(new ByteArrayInputStream(packet.data()), filePath.toFile());
					} catch (IOException e) {
						throw new RuntimeException(e);
					}
				}).whenComplete((ignored, throwable) -> {
					if (throwable != null) {
						FileTransferEvents.REQUEST_FAIL.invoker().onRequestFailed(destinationPath, fileNameWithoutExtension, false, true);
						FrozenLibEarlyConstants.LOGGER.error("Unable to save transferred file {} on client!", fileName);
					} else {
						FileTransferEvents.FILE_RECEIVE.invoker().onFileReceived(destinationPath, fileNameWithoutExtension, filePath.toFile(), true);
						FrozenLibEarlyConstants.LOGGER.debug("Saved transferred file {} on client!", fileName);
					}
				});
			}
		});
	}

	private static void receiveFileTransferFailPacket() {
		ClientNetworkingHelper.registerGlobalClientReceiver(FileTransferFailPacket.PACKET_TYPE, (packet, server, player) -> {
			if (packet.request()) {
				FileTransferEvents.REQUEST_FAIL.invoker().onRequestFailed(packet.targetPath(), packet.fileName(), false, true);
			} else {
				FileTransferEvents.TRANSFER_FAIL.invoker().onTransferFailed(packet.targetPath(), packet.fileName(), false, true);
			}
		});
	}

	private static void receiveCooldownChangePacket() {
		ClientNetworkingHelper.registerGlobalClientReceiver(CooldownChangePacket.PACKET_TYPE, (packet, minecraft, player) -> {
			final Identifier cooldownGroup = packet.cooldownGroup();
			final int additional = packet.additional();
			player.getCooldowns().frozenLib$changeCooldown(cooldownGroup, additional);
		});
	}

	private static void receiveForcedCooldownPacket() {
		ClientNetworkingHelper.registerGlobalClientReceiver(ForcedCooldownPacket.PACKET_TYPE, (packet, minecraft, player) -> {
			final Identifier cooldownGroup = packet.cooldownGroup();
			final int startTime = packet.startTime();
			final int endTime = packet.endTime();
			player.getCooldowns().cooldowns.put(cooldownGroup, new ItemCooldowns.CooldownInstance(startTime, endTime));
		});
	}

	private static void receiveSerializableItemCooldownsSyncPacket() {
		ClientNetworkingHelper.registerGlobalClientReceiver(SerializableItemCooldownsSyncPacket.PACKET_TYPE, (packet, minecraft, player) -> {
			if (player == null) return;

			final int tickCount = packet.tickCount();
			final ItemCooldowns itemCooldowns = player.getCooldowns();
			itemCooldowns.tickCount = tickCount;

			for (SerializableItemCooldowns.ItemCooldown cooldown : packet.serializableItemCooldowns().cooldowns()) {
				final int cooldownLeft = cooldown.remainingTime();
				final int startTime = tickCount - (cooldown.totalTime() - cooldownLeft);
				final int endTime = tickCount + cooldownLeft;
				itemCooldowns.cooldowns.put(cooldown.group(), new ItemCooldowns.CooldownInstance(startTime, endTime));
			}
		});
	}
}
