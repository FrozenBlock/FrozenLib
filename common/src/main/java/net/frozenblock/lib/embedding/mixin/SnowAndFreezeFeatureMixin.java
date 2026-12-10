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

package net.frozenblock.lib.embedding.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.frozenblock.lib.embedding.impl.HeldFluidScope;
import net.frozenblock.lib.embedding.impl.LayerSnowfall;
import net.frozenblock.lib.embedding.impl.LoggedFluidReactions;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SnowAndFreezeFeature.class)
public abstract class SnowAndFreezeFeatureMixin {

	@WrapOperation(
		method = "place",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z"
		)
	)
	private boolean frozenLib$freezeHeldWater(Biome biome, LevelReader level, BlockPos pos, boolean checkNeighbors, Operation<Boolean> original) {
		return HeldFluidScope.test(() -> original.call(biome, level, pos, checkNeighbors));
	}

	@WrapOperation(
		method = "place",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private boolean frozenLib$snowIntoHosts(Biome biome, LevelReader level, BlockPos pos, Operation<Boolean> original) {
		return HeldFluidScope.test(() -> original.call(biome, level, pos));
	}

	@WrapOperation(
		method = "place",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/WorldGenLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z",
			ordinal = 0
		)
	)
	private boolean frozenLib$encaseHeldWater(WorldGenLevel level, BlockPos pos, BlockState ice, int flags, Operation<Boolean> original) {
		if (level.getBlockState(pos).getBlock() instanceof LiquidBlock) return original.call(level, pos, ice, flags);
		return LoggedFluidReactions.freezeInWorldgen(level, pos, ice, flags);
	}

	@WrapOperation(
		method = "place",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/WorldGenLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z",
			ordinal = 1
		)
	)
	private boolean frozenLib$snowIntoTiles(WorldGenLevel level, BlockPos pos, BlockState snow, int flags, Operation<Boolean> original) {
		if (LayerSnowfall.vanillaPlaces(level, pos)) return original.call(level, pos, snow, flags);
		return LayerSnowfall.fallInWorldgen(level, pos, snow);
	}

	@WrapOperation(
		method = "place",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/WorldGenLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z",
			ordinal = 2
		)
	)
	private boolean frozenLib$snowyOnlyUnderSnow(WorldGenLevel level, BlockPos pos, BlockState snowy, int flags, Operation<Boolean> original) {
		final BlockPos above = pos.above();
		if (!level.getBlockState(above).is(BlockTags.SNOW) && !LayerSnowfall.hasEmbeddedSnow(level, above)) return false;
		return original.call(level, pos, snowy, flags);
	}
}
