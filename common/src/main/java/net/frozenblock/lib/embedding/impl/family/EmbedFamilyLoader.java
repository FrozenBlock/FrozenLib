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

package net.frozenblock.lib.embedding.impl.family;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.impl.networking.EmbedFamiliesPacket;
import net.frozenblock.lib.event.api.events.LifecycleEvents;
import net.frozenblock.lib.event.api.events.ServerPlayerEvents;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.platform.api.resource.FrozenLibResourceLoader;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class EmbedFamilyLoader {
	private static final FileToIdConverter EMBED_FAMILY_LISTER = FileToIdConverter.json(FrozenLibConstants.MOD_ID + "/embed_family");
	private static volatile List<EmbedFamilyData.Source> server = List.of();
	@Nullable private static volatile List<EmbedFamilyData.Source> synced;
	@Nullable private static volatile MinecraftServer running;

	public static void init() {
		FrozenLibResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(FrozenLibConstants.id("embed_families"), new Listener());
		LifecycleEvents.SERVER_STARTED.register(started -> running = started);
		LifecycleEvents.SERVER_STOPPED.register(stopped -> running = null);
		ServerPlayerEvents.JOIN.register((joined, player) -> send(player));
	}

	public static List<EmbedFamilyData.Source> sources(boolean client) {
		if (!client || running != null) return server;

		final List<EmbedFamilyData.Source> received = synced;
		return received != null ? received : List.of();
	}

	public static boolean receive(List<EmbedFamilyData.Source> sources) {
		if (running != null) return false;

		synced = List.copyOf(sources);
		return true;
	}

	public static void forgetSynced() {
		synced = null;
	}

	public static void broadcast(int problems) {
		final MinecraftServer current = running;
		if (current == null) return;

		for (ServerPlayer player : current.getPlayerList().getPlayers()) {
			send(player);
			if (problems > 0 && Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
				player.sendSystemMessage(Component.literal("Embed families: " + problems + " problem(s) after the reload; see /frozenlib embed problems"));
			}
		}
	}

	private static void send(ServerPlayer player) {
		NetworkingHelper.sendToPlayer(player, new EmbedFamiliesPacket(server));
	}

	private static final class Listener extends SimplePreparableReloadListener<List<EmbedFamilyData.Source>> {
		@Override
		protected List<EmbedFamilyData.Source> prepare(ResourceManager manager, ProfilerFiller profiler) {
			final List<EmbedFamilyData.Source> sources = new ArrayList<>();
			for (Map.Entry<Identifier, List<Resource>> stack : EMBED_FAMILY_LISTER.listMatchingResourceStacks(manager).entrySet()) {
				final Identifier id = EMBED_FAMILY_LISTER.fileToId(stack.getKey());
				for (Resource resource : stack.getValue()) {
					try (Reader reader = resource.openAsReader()) {
						final StringBuilder text = new StringBuilder();
						final char[] buffer = new char[4096];
						for (int read; (read = reader.read(buffer)) >= 0; ) text.append(buffer, 0, read);
						sources.add(new EmbedFamilyData.Source(id, resource.sourcePackId(), text.toString()));
					} catch (IOException exception) {
						FrozenLibConstants.LOGGER.error("Could not read embed family {} from {}", id, resource.sourcePackId(), exception);
					}
				}
			}

			return List.copyOf(sources);
		}

		@Override
		protected void apply(List<EmbedFamilyData.Source> sources, ResourceManager manager, ProfilerFiller profiler) {
			server = sources;
		}
	}
}
