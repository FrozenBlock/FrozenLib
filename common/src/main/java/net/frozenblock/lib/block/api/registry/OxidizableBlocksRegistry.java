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

package net.frozenblock.lib.block.api.registry;

/*
 * Copyright (c) 2016, 2017, 2018, 2019 FabricMC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.item.api.component.BlockTransformerEvents;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.WeatheringCopperCollection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.CopyPropertiesProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.RuleBasedStateProvider;
import org.jetbrains.annotations.ApiStatus;

@UtilityClass
public final class OxidizableBlocksRegistry {
	@ApiStatus.Internal
	private static final List<OxidationEntry> OXIDATIONS = new ArrayList<>();
	@ApiStatus.Internal
	private static final List<WaxableEntry> WAXABLES = new ArrayList<>();

	public static void registerNextStage(Block from, Block to) {
		Objects.requireNonNull(from, "Oxidizable block cannot be null!");
		Objects.requireNonNull(to, "Oxidizable block cannot be null!");
		WeatheringCopper.NEXT_BY_BLOCK.get().put(from, to);
		refreshRandomTickCache(from);
		refreshRandomTickCache(to);
		OXIDATIONS.add(new OxidationEntry(from, to));
	}

	public static void registerWaxable(Block unwaxed, Block waxed) {
		Objects.requireNonNull(unwaxed, "Unwaxed block cannot be null!");
		Objects.requireNonNull(waxed, "Waxed block cannot be null!");
		HoneycombItem.WAXABLES.get().put(unwaxed, waxed);
		WAXABLES.add(new WaxableEntry(unwaxed, waxed));
	}

	public static void registerWeatheringCopperBlocks(WeatheringCopperCollection<Block> copperBlocks) {
		Objects.requireNonNull(copperBlocks, "copperBlocks cannot be null!");
		copperBlocks.weathering().progressMapping(OxidizableBlocksRegistry::registerNextStage);
		copperBlocks.zipUnwaxedWaxed(OxidizableBlocksRegistry::registerWaxable);
	}

	@ApiStatus.Internal
	public static void init() {
		BlockTransformerEvents.MODIFY_AXE.register(((context, registries) -> {
			if (OXIDATIONS.isEmpty()) return;

			final RuleBasedStateProvider.Builder builder = RuleBasedStateProvider.builder();
			for (OxidationEntry oxidation : OXIDATIONS) {
				builder.ifTrueThenProvide(
					BlockPredicate.matchesBlocks(oxidation.to),
					new CopyPropertiesProvider(BlockStateProvider.holderOf(oxidation.from))
				);
			}

			context.addLast(
				BlockTransformer.BlockTransformData.builder(builder.build())
					.sound(SoundEvents.AXE_SCRAPE)
					.particle(BlockTransformer.TransformParticle.SCRAPE)
					.build()
			);
		}));

		BlockTransformerEvents.MODIFY_AXE.register(((context, registries) -> {
			if (WAXABLES.isEmpty()) return;

			final RuleBasedStateProvider.Builder builder = RuleBasedStateProvider.builder();
			for (WaxableEntry waxable : WAXABLES) {
				builder.ifTrueThenProvide(
					BlockPredicate.matchesBlocks(waxable.waxed),
					new CopyPropertiesProvider(BlockStateProvider.holderOf(waxable.unwaxed))
				);
			}

			context.addLast(
				BlockTransformer.BlockTransformData.builder(builder.build())
					.sound(SoundEvents.AXE_WAX_OFF)
					.particle(BlockTransformer.TransformParticle.WAX_OFF)
					.build()
			);
		}));

		BlockTransformerEvents.MODIFY.register(((key, context, registries) -> {
			if (WAXABLES.isEmpty() || !key.equals(BlockTransformers.HONEYCOMB)) return;

			final RuleBasedStateProvider.Builder builder = RuleBasedStateProvider.builder();
			for (WaxableEntry waxable : WAXABLES) {
				builder.ifTrueThenProvide(
					BlockPredicate.matchesBlocks(waxable.unwaxed),
					new CopyPropertiesProvider(BlockStateProvider.holderOf(waxable.waxed))
				);
			}

			context.addLast(
				BlockTransformer.BlockTransformData.builder(builder.build())
					.sound(SoundEvents.HONEYCOMB_WAX_ON)
					.particle(BlockTransformer.TransformParticle.WAX_ON)
					.consumeOnUse(true)
					.build()
			);
		}));
	}

	@ApiStatus.Internal
	private static void refreshRandomTickCache(Block block) {
		for (BlockState state : block.getStateDefinition().getPossibleStates()) state.frozenLib$refreshIsRandomlyTicking();
	}

	@ApiStatus.Internal
	private record OxidationEntry(Block from, Block to) {}

	@ApiStatus.Internal
	private record WaxableEntry(Block unwaxed, Block waxed) {}
}
