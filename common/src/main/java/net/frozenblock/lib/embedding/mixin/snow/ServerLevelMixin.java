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

package net.frozenblock.lib.embedding.mixin.snow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.frozenblock.lib.embedding.impl.HeldFluidScope;
import net.frozenblock.lib.embedding.impl.snow.LayerSnowfall;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

	@WrapOperation(
		method = "tickPrecipitation",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private boolean frozenLib$snowIntoHosts(Biome biome, LevelReader level, BlockPos pos, Operation<Boolean> original) {
		return HeldFluidScope.test(() -> original.call(biome, level, pos));
	}

	@WrapOperation(
		method = "tickPrecipitation",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
			ordinal = 2
		)
	)
	private boolean frozenLib$snowIntoTiles(ServerLevel level, BlockPos pos, BlockState snow, Operation<Boolean> original) {
		if (LayerSnowfall.vanillaPlaces(level, pos)) return original.call(level, pos, snow);
		return LayerSnowfall.fall(level, pos, snow, level.getGameRules().get(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT));
	}
}
