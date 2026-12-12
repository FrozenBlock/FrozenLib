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

package net.frozenblock.lib;

import lombok.experimental.UtilityClass;
import net.fabricmc.frozenblock.datafixer.impl.client.ClientFreezer;
import net.frozenblock.lib.block.client.impl.shape.BlockOutlineLoader;
import net.frozenblock.lib.cape.client.api.ClientCapeUtil;
import net.frozenblock.lib.config.v2.ConfigSerializer;
import net.frozenblock.lib.debug.client.gui.FrozenLibDebugScreenEntries;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.view.EmbedViews;
import net.frozenblock.lib.embedding.impl.client.BlockCulling;
import net.frozenblock.lib.embedding.impl.client.BlockOverlays;
import net.frozenblock.lib.embedding.impl.client.EncasedDisplays;
import net.frozenblock.lib.embedding.impl.client.PartDisplays;
import net.frozenblock.lib.entity.client.impl.spottingicon.SpottingIconHudElement;
import net.frozenblock.lib.entity.client.impl.suffocation.ClientSuffocationState;
import net.frozenblock.lib.entity.client.impl.suffocation.SuffocationOverlayRenderer;
import net.frozenblock.lib.entity.client.impl.suffocation.SuffocationPostEffectManager;
import net.frozenblock.lib.event.api.events.client.ClientConnectionEvents;
import net.frozenblock.lib.event.api.events.client.ClientLevelEvents;
import net.frozenblock.lib.event.api.events.client.ClientLifecycleEvents;
import net.frozenblock.lib.event.api.events.client.ClientTickEvents;
import net.frozenblock.lib.file.transfer.client.FileTransferEventListenerClient;
import net.frozenblock.lib.particle.client.impl.FrozenLibParticleResources;
import net.frozenblock.lib.platform.api.client.hud.VanillaHudAnchor;
import net.frozenblock.lib.registry.client.FrozenLibBuiltInClientRegistries;
import net.frozenblock.lib.renderer.hud.HudElementRegistry;
import net.frozenblock.lib.renderer.model.FrozenLibModelLayers;
import net.frozenblock.lib.renderer.pipeline.variant.FrozenLibEntityRenderPipelineVariants;
import net.frozenblock.lib.resource.client.api.pack.ModResourcePackApi;
import net.frozenblock.lib.screenshake.api.client.ClientScreenShaker;
import net.frozenblock.lib.sound.client.impl.binding.EmitterMatcher;
import net.frozenblock.lib.sound.client.impl.binding.SoundBindingLoader;
import net.frozenblock.lib.sound.client.impl.bound.BoundSoundsClient;
import net.frozenblock.lib.sound.client.impl.filter.AudioFilterLoader;
import net.frozenblock.lib.wind.WindManager;
import net.frozenblock.lib.wind.client.ClientWindUtil;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.ApiStatus;
import org.quiltmc.qsl.frozenblock.core.registry.impl.sync.client.ClientRegistrySync;

@ApiStatus.Internal
@UtilityClass
@ClientOnly
public final class FrozenLibClient {

	public static void preQuiltInit() {
		FrozenLibBuiltInClientRegistries.init();
		FrozenLibEntityRenderPipelineVariants.init();
	}

	public static void quiltSetup() {
		ClientFreezer.onSetupClient();
		ClientRegistrySync.registerHandlers();
	}

	public static void init() {
		ClientCapeUtil.init();
		FrozenLibParticleResources.init();
		FrozenLibModelLayers.init();
		ModResourcePackApi.init();
		ClientWindUtil.init();
		FrozenLibDebugScreenEntries.init();
		FileTransferEventListenerClient.init();
		BlockOverlays.init();
		BlockCulling.init();
		BlockOutlineLoader.init();
		AudioFilterLoader.init();
		SoundBindingLoader.init();
		BoundSoundsClient.init();
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.execute(() -> EmbedThreadLocal.bind(Thread.currentThread())));
		ClientTickEvents.START_CLIENT_TICK.register(client -> EmbedViews.closeLeaked());
		ClientTickEvents.END_CLIENT_TICK.register(EmitterMatcher::tick);

		HudElementRegistry.attachElementAfter(
			VanillaHudAnchor.MISC_OVERLAYS,
			FrozenLibConstants.id("spotting_icons"),
			new SpottingIconHudElement()
		);

		HudElementRegistry.attachElementAfter(
			VanillaHudAnchor.MISC_OVERLAYS,
			FrozenLibConstants.id("suffocation_overlay"),
			new SuffocationOverlayRenderer()
		);

		ClientLifecycleEvents.CLIENT_STARTED.register(_ -> {
			try {
				ConfigSerializer.saveConfigs(true);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});

		ClientTickEvents.START_LEVEL_TICK.register(
			level -> {
				final Minecraft minecraft = Minecraft.getInstance();
				WindManager.getOrCreate(level).tick(level);
				ClientScreenShaker.tick(minecraft, level);

				if (minecraft.player != null) ClientSuffocationState.clientTick(minecraft.player);
				SuffocationPostEffectManager.tick(minecraft);
			}
		);

		ClientConnectionEvents.DISCONNECT.register((handler, client) -> {
			clearStaticClientData();
		});

		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
			clearStaticClientData();
		});
	}

	private static void clearStaticClientData() {
		PartDisplays.clear();
		EmbedBlockEntities.forgetClient();
		EncasedDisplays.clear();
		ClientScreenShaker.reset();
		ClientSuffocationState.reset();
		SuffocationPostEffectManager.reset();
		EmitterMatcher.reset();
		BoundSoundsClient.clear();
	}
}
