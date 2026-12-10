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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.HeldFluidScope;
import net.frozenblock.lib.embedding.impl.LayerSnowfall;
import net.frozenblock.lib.embedding.impl.LoggedFluidReactions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Biome.class)
public abstract class BiomeMixin {

	@ModifyExpressionValue(
		method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
		at = @At(
			value = "CONSTANT",
			args = "classValue=net/minecraft/world/level/block/LiquidBlock"
		)
	)
	private boolean frozenLib$freezeHeldWater(
		boolean original,
		@Local(argsOnly = true) LevelReader level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "blockState") BlockState blockState
	) {
		return original || HeldFluidScope.isOpen() && level.getFluidState(pos).is(Fluids.WATER) && LoggedFluidReactions.freezesHeldWater(level, pos, blockState);
	}

	@ModifyExpressionValue(
		method = "shouldSnow",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z"
		)
	)
	private boolean frozenLib$snowIntoHosts(
		boolean original,
		@Local(argsOnly = true) LevelReader level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "state") BlockState state
	) {
		return original || HeldFluidScope.isOpen() && LayerSnowfall.takesSnow(level, pos, state);
	}

	@ModifyExpressionValue(
		method = "shouldSnow",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;canSurvive(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private boolean frozenLib$snowOnHostTops(
		boolean original,
		@Local(argsOnly = true) LevelReader level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return original || HeldFluidScope.isOpen() && LayerSnowfall.restsBelow(level, pos);
	}
}
