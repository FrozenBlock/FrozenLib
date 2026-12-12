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

package net.frozenblock.lib.embedding.api;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.HeldFluidScope;
import net.frozenblock.lib.embedding.impl.snow.LayerSnowfall;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidReactions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Freezing and snowing for features that do it themselves, such as {@code SnowAndFreezeFeature}, extended to embedded water and snow.
 */
@UtilityClass
public final class EmbeddedWeather {

	public static boolean shouldFreeze(Biome biome, LevelReader level, BlockPos pos, boolean mustBeAtEdge) {
		return HeldFluidScope.test(() -> biome.shouldFreeze(level, pos, mustBeAtEdge));
	}

	public static boolean shouldSnow(Biome biome, LevelReader level, BlockPos pos) {
		return HeldFluidScope.test(() -> biome.shouldSnow(level, pos));
	}

	/**
	 * Places ice where {@link #shouldFreeze} passed, encasing the block if it holds the water.
	 */
	public static boolean freeze(LevelAccessor level, BlockPos pos, BlockState ice, @Block.UpdateFlags int flags) {
		if (level.getBlockState(pos).getBlock() instanceof LiquidBlock) return level.setBlock(pos, ice, flags);
		if (level instanceof ServerLevel server) return LoggedFluidReactions.freeze(server, pos, ice);
		return level instanceof WorldGenLevel worldgen && LoggedFluidReactions.freezeInWorldgen(worldgen, pos, ice, flags);
	}

	/**
	 * Places snow where {@link #shouldSnow} passed, as a block or embedded in the host.
	 */
	public static boolean snow(LevelAccessor level, BlockPos pos, BlockState snow, @Block.UpdateFlags int flags) {
		if (LayerSnowfall.vanillaPlaces(level, pos)) return level.setBlock(pos, snow, flags);
		if (level instanceof Level world) return LayerSnowfall.fall(world, pos, snow, Integer.MAX_VALUE);
		return level instanceof WorldGenLevel worldgen && LayerSnowfall.fallInWorldgen(worldgen, pos, snow);
	}
}
