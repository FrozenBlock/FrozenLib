/*
 * Copyright (C) 2024-2026 FrozenBlock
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
import net.fabricmc.frozenblock.datafixer.impl.ServerFreezer;
import net.frozenblock.lib.advancement.impl.predicates.entity.FrozenLibEntitySubPredicateTypes;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentEvents;
import net.frozenblock.lib.block.api.registry.OxidizableBlocksRegistry;
import net.frozenblock.lib.block.api.sound.BlockSoundSetOverrides;
import net.frozenblock.lib.block.impl.fire.FireData;
import net.frozenblock.lib.block.impl.piston.PistonPushUtil;
import net.frozenblock.lib.block.impl.shape.definition.ShapeDefinitionTypes;
import net.frozenblock.lib.block.impl.shape.load.BlockShapeLoader;
import net.frozenblock.lib.cape.api.CapeUtil;
import net.frozenblock.lib.commands.FrozenLibSerializableArgumentTypes;
import net.frozenblock.lib.commands.suggestions.FrozenLibSerializableSuggestionTypes;
import net.frozenblock.lib.config.frozenlib_config.FrozenLibConfig;
import net.frozenblock.lib.config.v1.instance.BasicConfig;
import net.frozenblock.lib.config.v1.registry.BasicConfigRegistry;
import net.frozenblock.lib.config.v2.entry.predicates.ConfigPredicateTypes;
import net.frozenblock.lib.config.v2.impl.ConfigPackSettings;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.EmptyTile;
import net.frozenblock.lib.embedding.impl.family.EmbedFamilyTypes;
import net.frozenblock.lib.embedding.impl.load.EmbedFamilyLoader;
import net.frozenblock.lib.embedding.impl.view.EmbedViews;
import net.frozenblock.lib.entity.api.cubemob.sulfurcube.SulfurCubeEvents;
import net.frozenblock.lib.entity.api.spottingicon.SpottingIcons;
import net.frozenblock.lib.entity.impl.suffocation.SuffocationData;
import net.frozenblock.lib.entity.impl.variant.FrozenLibSpawnConditions;
import net.frozenblock.lib.event.api.events.RegistryFreezeEvents;
import net.frozenblock.lib.integration.api.ModIntegrations;
import net.frozenblock.lib.item.api.component.FrozenLibDataComponents;
import net.frozenblock.lib.item.impl.component.consume_effects.FrozenLibConsumeEffects;
import net.frozenblock.lib.item.impl.cooldown.SerializableItemCooldowns;
import net.frozenblock.lib.item.impl.loot.predicates.FrozenLibLootConditionTypes;
import net.frozenblock.lib.item.impl.loot.providers.number.floats.FrozenLibContextFloatProviderTypes;
import net.frozenblock.lib.item.impl.loot.providers.number.ints.FrozenLibContextIntProviderTypes;
import net.frozenblock.lib.levelgen.attribute.api.FrozenLibEnvironmentAttributes;
import net.frozenblock.lib.levelgen.biome.api.modifications.data.BiomeModificationTypes;
import net.frozenblock.lib.levelgen.biome.api.modifications.data.selector.BiomeSelectorTypes;
import net.frozenblock.lib.levelgen.biome.impl.modifications.BiomeModificationImpl;
import net.frozenblock.lib.levelgen.blockpredicates.impl.FrozenLibBlockPredicateTypes;
import net.frozenblock.lib.levelgen.feature.impl.FrozenLibFeatureTypes;
import net.frozenblock.lib.levelgen.feature.impl.foliageplacers.FrozenLibFoliagePlacerTypes;
import net.frozenblock.lib.levelgen.feature.impl.stateproviders.FrozenLibBlockStateProviderTypes;
import net.frozenblock.lib.levelgen.feature.impl.treedecorators.FrozenLibTreeDecoratorTypes;
import net.frozenblock.lib.levelgen.feature.impl.trunkplacers.FrozenLibTrunkPlacerTypes;
import net.frozenblock.lib.levelgen.material.impl.FrozenLibMaterialConditionTypes;
import net.frozenblock.lib.levelgen.music.pitch.provider.PitchProviderTypes;
import net.frozenblock.lib.levelgen.placement.impl.FrozenLibPlacementModifierTypes;
import net.frozenblock.lib.levelgen.structure.api.StructureSetEvents;
import net.frozenblock.lib.levelgen.structure.api.placement.StructureGenerationConditionApi;
import net.frozenblock.lib.levelgen.structure.api.placement.StructurePlacementExclusionApi;
import net.frozenblock.lib.levelgen.structure.api.pools.TemplatePoolEvents;
import net.frozenblock.lib.levelgen.structure.api.processor.FrozenLibRuleBlockEntityModifiers;
import net.frozenblock.lib.levelgen.structure.impl.processor.FrozenLibStructureProcessorTypes;
import net.frozenblock.lib.levelgen.structure.impl.status.StructureStatus;
import net.frozenblock.lib.levelgen.structure.impl.status.StructureStatusUpdater;
import net.frozenblock.lib.network.impl.FrozenLibNetworking;
import net.frozenblock.lib.particle.FrozenLibParticleTypes;
import net.frozenblock.lib.registry.FrozenLibBuiltInRegistries;
import net.frozenblock.lib.screenshake.api.ScreenShakes;
import net.frozenblock.lib.sound.impl.bound.BoundSoundServer;
import net.frozenblock.lib.wind.WindManager;
import net.frozenblock.lib.wind.disturbance.WindDisturbanceTypes;
import net.frozenblock.lib.wind.disturbance.holder.WindDisturbanceHolder;
import org.jetbrains.annotations.ApiStatus;
import org.quiltmc.qsl.frozenblock.core.registry.api.sync.ModProtocol;
import org.quiltmc.qsl.frozenblock.core.registry.impl.sync.server.ServerRegistrySync;

@ApiStatus.Internal
@UtilityClass
public final class FrozenLibMain {

	public static void preQuiltInit() {
		FrozenLibBuiltInRegistries.init();
		BlockAttachmentEvents.init();
		EmbedFamilyLoader.init();
		BlockShapeLoader.init();
		EmbedThreadLocal.init();
		EmbedViews.init();
		EmbedBlockEntities.init();
		FireData.init();
		SerializableItemCooldowns.init();
		BlockSoundSetOverrides.init();
		SuffocationData.init();
	}

	public static void quiltInit() {
		ServerFreezer.onInitialize();
		ModProtocol.loadVersions();
		ServerRegistrySync.registerHandlers();
	}

	public static void init() {
		FrozenLibSerializableArgumentTypes.init();
		FrozenLibSerializableSuggestionTypes.init();
		CapeUtil.init();
		SpottingIcons.init();
		SulfurCubeEvents.init();
		StructureStatus.init();
		BoundSoundServer.init();
		OxidizableBlocksRegistry.init();
		FrozenLibParticleTypes.init();
		EmptyTile.init();
		FrozenLibEnvironmentAttributes.init();
		FrozenLibRuleBlockEntityModifiers.init();
		FrozenLibStructureProcessorTypes.init();
		FrozenLibMaterialConditionTypes.init();
		FrozenLibDataComponents.init();
		FrozenLibConsumeEffects.init();
		FrozenLibFeatureTypes.init();
		FrozenLibTrunkPlacerTypes.init();
		FrozenLibFoliagePlacerTypes.init();
		FrozenLibTreeDecoratorTypes.init();
		FrozenLibBlockStateProviderTypes.init();
		EmbedFamilyTypes.init();
		ShapeDefinitionTypes.init();
		ConfigPredicateTypes.init();
		PitchProviderTypes.init();
		FrozenLibContextFloatProviderTypes.init();
		FrozenLibContextIntProviderTypes.init();
		ConfigPackSettings.init();
		FrozenLibSpawnConditions.init();
		FrozenLibEntitySubPredicateTypes.init();
		WindManager.init();
		WindDisturbanceTypes.init();
		WindDisturbanceHolder.init();
		FrozenLibBlockPredicateTypes.init();
		FrozenLibPlacementModifierTypes.init();
		FrozenLibLootConditionTypes.init();
		BiomeSelectorTypes.init();
		BiomeModificationTypes.init();
		BiomeModificationImpl.init();
		StructureGenerationConditionApi.init();
		StructurePlacementExclusionApi.init();
		StructureSetEvents.init();
		TemplatePoolEvents.init();
		PistonPushUtil.init();
		ScreenShakes.init();
		StructureStatusUpdater.init();

		FrozenLibNetworking.registerNetworking();

		RegistryFreezeEvents.START_REGISTRY_FREEZE.register((registry, allRegistries) -> {
			if (allRegistries) ModIntegrations.initialize();
		});

		RegistryFreezeEvents.END_REGISTRY_FREEZE.register((registry, allRegistries) -> {
			if (!allRegistries) return;
			for (BasicConfig<?> basicConfig : BasicConfigRegistry.getAllConfigs()) basicConfig.save();
		});

		FrozenLibConfig.CONFIG.load(true);
	}
}
