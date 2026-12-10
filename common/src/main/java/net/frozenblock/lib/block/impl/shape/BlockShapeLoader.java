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

package net.frozenblock.lib.block.impl.shape;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.event.api.events.CommonLifecycleEvents;
import net.frozenblock.lib.event.api.events.LifecycleEvents;
import net.frozenblock.lib.event.api.events.ServerPlayerEvents;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.platform.api.resource.FrozenLibResourceLoader;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class BlockShapeLoader {
	public static final FileToIdConverter BLOCK_SHAPE_LISTER = FileToIdConverter.json("frozenlib/block_shape");
	private static volatile List<BlockShapeData.RawFile> server = List.of();
	private static volatile List<BlockShapeData.RawFile> built = List.of();
	@Nullable
	private static volatile List<BlockShapeData.RawFile> synced;
	@Nullable
	private static volatile MinecraftServer running;

	public static void init() {
		FrozenLibResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(FrozenLibConstants.id("block_shape"), new Listener());
		LifecycleEvents.SERVER_STARTED.register(started -> running = started);
		LifecycleEvents.SERVER_STOPPED.register(stopped -> {
			running = null;
			rebuild(synced());
		});
		ServerPlayerEvents.JOIN.register((joined, player) -> send(player));
		CommonLifecycleEvents.TAGS_LOADED.register((access, client) -> {
			if (client && running != null) return;
			if (!client) built = server;
			rebuild(client ? synced() : built);
			if (!client) broadcast();
		});
	}

	public static void receive(List<BlockShapeData.RawFile> files) {
		if (running != null) return;
		synced = List.copyOf(files);
		rebuild(files);
	}

	public static void forgetSynced() {
		if (running != null) return;
		synced = null;
		rebuild(List.of());
	}

	private static List<BlockShapeData.RawFile> synced() {
		final List<BlockShapeData.RawFile> received = synced;
		return received == null ? List.of() : received;
	}

	private static void rebuild(List<BlockShapeData.RawFile> files) {
		final List<String> problems = BlockShapes.rebuildData(files);
		BlockShapes.log("Block shape", BlockShapes.dataFiles(), problems);
	}

	private static void broadcast() {
		final MinecraftServer current = running;
		if (current == null) return;
		for (ServerPlayer player : current.getPlayerList().getPlayers()) send(player);
	}

	private static void send(ServerPlayer player) {
		NetworkingHelper.sendToPlayer(player, new BlockShapePacket(built));
	}

	/**
	 * @return the top pack's file for each id, ordered by pack and then id
	 */
	public static List<BlockShapeData.RawFile> read(ResourceManager manager, FileToIdConverter files) {
		final Map<String, Integer> packOrder = new HashMap<>();
		final List<PackResources> packs = manager.listPacks().toList();
		for (int i = 0; i < packs.size(); i++) packOrder.put(packs.get(i).packId(), i);

		final List<BlockShapeData.RawFile> found = new ArrayList<>();
		for (Map.Entry<Identifier, Resource> file : files.listMatchingResources(manager).entrySet()) {
			final Identifier id = files.fileToId(file.getKey());
			final Resource resource = file.getValue();
			try (Reader reader = resource.openAsReader()) {
				final StringBuilder text = new StringBuilder();
				final char[] buffer = new char[4096];
				for (int read; (read = reader.read(buffer)) >= 0; ) text.append(buffer, 0, read);
				found.add(new BlockShapeData.RawFile(id, resource.sourcePackId(), text.toString()));
			} catch (IOException exception) {
				FrozenLibConstants.LOGGER.error("Could not read {} from {}", id, resource.sourcePackId(), exception);
			}
		}

		found.sort(Comparator.<BlockShapeData.RawFile>comparingInt(file -> packOrder.getOrDefault(file.pack(), -1)).thenComparing(BlockShapeData.RawFile::id));
		return List.copyOf(found);
	}

	private static final class Listener extends SimplePreparableReloadListener<List<BlockShapeData.RawFile>> {
		@Override
		protected List<BlockShapeData.RawFile> prepare(ResourceManager manager, ProfilerFiller profiler) {
			return read(manager, BLOCK_SHAPE_LISTER);
		}

		@Override
		protected void apply(List<BlockShapeData.RawFile> files, ResourceManager manager, ProfilerFiller profiler) {
			server = files;
		}
	}
}
