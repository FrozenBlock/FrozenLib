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
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibEarlyConstants;
import net.frozenblock.lib.block.impl.shape.BlockShapePacket;
import net.frozenblock.lib.cape.api.CapeUtil;
import net.frozenblock.lib.cape.impl.networking.CapeCustomizePacket;
import net.frozenblock.lib.cape.impl.networking.LoadCapeRepoPacket;
import net.frozenblock.lib.config.frozenlib_config.FrozenLibConfig;
import net.frozenblock.lib.config.v2.impl.network.ConfigEntrySyncPacket;
import net.frozenblock.lib.embedding.impl.networking.CellContentsChunkPacket;
import net.frozenblock.lib.embedding.impl.networking.CellContentsUpdatePacket;
import net.frozenblock.lib.embedding.impl.networking.CellPartBreakingPacket;
import net.frozenblock.lib.embedding.impl.networking.CellPartEventPacket;
import net.frozenblock.lib.embedding.impl.networking.CellPartTargetPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedBlockEntityPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedBlockEventPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedFamiliesPacket;
import net.frozenblock.lib.embedding.impl.networking.LoggedFluidsChunkPacket;
import net.frozenblock.lib.embedding.impl.networking.LoggedFluidsUpdatePacket;
import net.frozenblock.lib.event.api.events.ServerPlayerEvents;
import net.frozenblock.lib.file.transfer.FileTransferEvents;
import net.frozenblock.lib.file.transfer.FileTransferFailPacket;
import net.frozenblock.lib.file.transfer.FileTransferFilter;
import net.frozenblock.lib.file.transfer.FileTransferPacket;
import net.frozenblock.lib.item.impl.cooldown.CooldownChangePacket;
import net.frozenblock.lib.item.impl.cooldown.ForcedCooldownPacket;
import net.frozenblock.lib.item.impl.cooldown.SerializableItemCooldownsSyncPacket;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.sound.impl.networking.BoundSoundPacket;
import net.frozenblock.lib.sound.impl.networking.BoundSoundStopPacket;
import net.frozenblock.lib.sound.impl.networking.LocalPlayerSoundPacket;
import net.frozenblock.lib.sound.impl.networking.SoundBindingPacket;
import net.frozenblock.lib.wind.impl.networking.WindAccessPacket;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class FrozenLibNetworking {

	public static void registerNetworking() {
		ServerPlayerEvents.JOIN.register((server, player) -> {
			ConfigEntrySyncPacket.sendS2C(player);
		});

		ServerPlayerEvents.JOIN.register((server, player) -> {
			CapeUtil.sendCapeReposToPlayer(player);
			// FileTransferPacket.sendToPlayer(new File("server/logs/latest.log"), "server/logs", player);
		});

		NetworkingHelper.registerC2SPayloadType(ConfigEntrySyncPacket.PACKET_TYPE, ConfigEntrySyncPacket.CODEC);
		NetworkingHelper.registerS2CPayloadType(ConfigEntrySyncPacket.PACKET_TYPE, ConfigEntrySyncPacket.CODEC);
		NetworkingHelper.registerGlobalServerReceiver(ConfigEntrySyncPacket.PACKET_TYPE, (packet, server, player) -> {
			if (ConfigEntrySyncPacket.hasPermissionsToSendSync(player, true)) ConfigEntrySyncPacket.receive(packet, player, server);
		});

		NetworkingHelper.registerS2CLargePayloadType(FileTransferPacket.PACKET_TYPE, FileTransferPacket.CODEC, FileTransferPacket.MAX_SIZE_PER_TRANSFER);
		NetworkingHelper.registerC2SLargePayloadType(FileTransferPacket.PACKET_TYPE, FileTransferPacket.CODEC, FileTransferPacket.MAX_SIZE_PER_TRANSFER);
		receiveFileTransferPacket();

		NetworkingHelper.registerS2CPayloadType(FileTransferFailPacket.PACKET_TYPE, FileTransferFailPacket.CODEC);
		NetworkingHelper.registerC2SPayloadType(FileTransferFailPacket.PACKET_TYPE, FileTransferFailPacket.CODEC);
		receiveFileTransferFailPacket();

		NetworkingHelper.registerS2CPayloadType(CooldownChangePacket.PACKET_TYPE, CooldownChangePacket.CODEC);
		NetworkingHelper.registerS2CPayloadType(ForcedCooldownPacket.PACKET_TYPE, ForcedCooldownPacket.CODEC);
		NetworkingHelper.registerS2CPayloadType(SerializableItemCooldownsSyncPacket.PACKET_TYPE, SerializableItemCooldownsSyncPacket.CODEC);

		NetworkingHelper.registerS2CPayloadType(LocalPlayerSoundPacket.PACKET_TYPE, LocalPlayerSoundPacket.CODEC);
		NetworkingHelper.registerS2CPayloadType(SoundBindingPacket.PACKET_TYPE, SoundBindingPacket.STREAM_CODEC);
		NetworkingHelper.registerC2SPayloadType(SoundBindingPacket.PACKET_TYPE, SoundBindingPacket.STREAM_CODEC);
		NetworkingHelper.registerGlobalServerReceiver(SoundBindingPacket.PACKET_TYPE, (packet, server, player) -> {});
		NetworkingHelper.registerS2CPayloadType(BoundSoundPacket.PACKET_TYPE, BoundSoundPacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(BoundSoundStopPacket.PACKET_TYPE, BoundSoundStopPacket.STREAM_CODEC);

		// CAPE
		NetworkingHelper.registerC2SPayloadType(CapeCustomizePacket.PACKET_TYPE, CapeCustomizePacket.CODEC);
		NetworkingHelper.registerGlobalServerReceiver(CapeCustomizePacket.PACKET_TYPE, (packet, server, player) -> CapeCustomizePacket.handle(packet, player));
		NetworkingHelper.registerS2CPayloadType(LoadCapeRepoPacket.PACKET_TYPE, LoadCapeRepoPacket.CODEC);

		// WIND
		NetworkingHelper.registerS2CPayloadType(WindAccessPacket.PACKET_TYPE, WindAccessPacket.CODEC);

		NetworkingHelper.registerS2CPayloadType(EmbedFamiliesPacket.PACKET_TYPE, EmbedFamiliesPacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(BlockShapePacket.PACKET_TYPE, BlockShapePacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(LoggedFluidsChunkPacket.PACKET_TYPE, LoggedFluidsChunkPacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(LoggedFluidsUpdatePacket.PACKET_TYPE, LoggedFluidsUpdatePacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(CellContentsChunkPacket.PACKET_TYPE, CellContentsChunkPacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(CellContentsUpdatePacket.PACKET_TYPE, CellContentsUpdatePacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(CellPartBreakingPacket.PACKET_TYPE, CellPartBreakingPacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(CellPartEventPacket.PACKET_TYPE, CellPartEventPacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(EmbedBlockEntityPacket.PACKET_TYPE, EmbedBlockEntityPacket.STREAM_CODEC);
		NetworkingHelper.registerS2CPayloadType(EmbedBlockEventPacket.PACKET_TYPE, EmbedBlockEventPacket.STREAM_CODEC);
		NetworkingHelper.registerC2SPayloadType(CellPartTargetPacket.PACKET_TYPE, CellPartTargetPacket.STREAM_CODEC);
		NetworkingHelper.registerGlobalServerReceiver(CellPartTargetPacket.PACKET_TYPE, (packet, server, player) -> CellPartTargetPacket.handle(packet, player));
	}

	private static void receiveFileTransferPacket() {
		NetworkingHelper.registerGlobalServerReceiver(FileTransferPacket.PACKET_TYPE, (packet, server, player) -> {
			if (packet.request()) { // Sending
				final String requestPath = packet.transferPath();
				final String fileName = packet.fileName();
				final List<String> fileExtensions = packet.fileExtensions();

				if (!FileTransferFilter.isRequestAcceptable(requestPath, fileExtensions, player)) {
					FileTransferEvents.ILLEGAL_REQUEST_RECEIVE.invoker().onIllegalRequestReceived(requestPath, fileName, fileExtensions, false);
					return;
				}

				FileTransferEvents.REQUEST_RECEIVE.invoker().onRequestReceived(requestPath, fileName, fileExtensions, false);

				final Path defaultPath = server.getServerDirectory().resolve(requestPath);
				final Path localPath = server.getServerDirectory().resolve(requestPath).resolve(FileTransferPacket.LOCAL_SOURCE);
				for (Path requestedPath : new Path[]{defaultPath, localPath}) {
					for (String fileExtension : fileExtensions) {
						final String fixedExtension = fileExtension.startsWith(".") ? fileExtension.substring(1) : fileExtension;
						final String fileNameWithExtension = fileName + "." + fixedExtension;
						final File file = requestedPath.resolve(fileNameWithExtension).toFile();
						if (!file.exists()) continue;

						try {
							NetworkingHelper.sendToPlayer(player, FileTransferPacket.create(requestPath, file));
							FileTransferEvents.FILE_SEND.invoker().onFileSent(requestPath, fileName, file, false);
							return;
						} catch (IOException ignored) {}
					}
				}

				FileTransferEvents.TRANSFER_FAIL.invoker().onTransferFailed(requestPath, fileName, false, false);
				FileTransferFailPacket.sendToPlayer(fileName, requestPath, true, player);
				FrozenLibEarlyConstants.LOGGER.debug("Unable to create and send transfer packet for file {} on server!", fileName);
			} else { // Receiving
				final String destinationPath = packet.transferPath().replace("/" + FileTransferPacket.LOCAL_SOURCE, "");
				final String fileName = packet.fileName();
				final String fileNameWithoutExtension = FilenameUtils.removeExtension(fileName);

				if (!FrozenLibConfig.FILE_TRANSFER_SERVER.get()) {
					NetworkingHelper.sendToPlayer(player, FileTransferFailPacket.create(destinationPath, fileNameWithoutExtension, false));
					FileTransferEvents.REQUEST_FAIL.invoker().onRequestFailed(destinationPath, fileNameWithoutExtension, true, false);
					return;
				}

				if (!FileTransferFilter.isTransferAcceptable(destinationPath, fileName, player)) {
					FileTransferEvents.ILLEGAL_TRANSFER_RECEIVE.invoker().onIllegalTransferReceived(destinationPath, fileNameWithoutExtension, false);
					return;
				}

				final Path filePath = server.getServerDirectory().resolve(destinationPath).resolve(packet.fileName());
				CompletableFuture.runAsync(() -> {
					try {
						FileUtils.copyInputStreamToFile(new ByteArrayInputStream(packet.data()), filePath.toFile());
					} catch (IOException e) {
						throw new RuntimeException(e);
					}
				}).whenComplete((ignored, throwable) -> {
					if (throwable != null) {
						FileTransferEvents.REQUEST_FAIL.invoker().onRequestFailed(destinationPath, fileNameWithoutExtension, false, false);
						FrozenLibEarlyConstants.LOGGER.error("Unable to save transferred file {} on server!", fileName);
					} else {
						FileTransferEvents.FILE_RECEIVE.invoker().onFileReceived(destinationPath, fileNameWithoutExtension, filePath.toFile(), false);
						FrozenLibEarlyConstants.LOGGER.debug("Saved transferred file {} on server!", fileName);
					}
				});
			}
		});
	}

	private static void receiveFileTransferFailPacket() {
		NetworkingHelper.registerGlobalServerReceiver(FileTransferFailPacket.PACKET_TYPE, (packet, server, player) -> {
			if (packet.request()) {
				FileTransferEvents.REQUEST_FAIL.invoker().onRequestFailed(packet.targetPath(), packet.fileName(), false, false);
			} else {
				FileTransferEvents.TRANSFER_FAIL.invoker().onTransferFailed(packet.targetPath(), packet.fileName(), false, false);
			}
		});
	}
}
