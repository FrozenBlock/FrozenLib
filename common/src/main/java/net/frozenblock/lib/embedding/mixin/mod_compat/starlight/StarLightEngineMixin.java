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

package net.frozenblock.lib.embedding.mixin.mod_compat.starlight;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellLights;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {
	"ca.spottedleaf.starlight.common.light.StarLightEngine",
	"ca.spottedleaf.moonrise.patches.starlight.light.StarLightEngine"
})
public abstract class StarLightEngineMixin {

	@ModifyExpressionValue(
		method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"
		),
		require = 0
	)
	private BlockState frozenLib$occludeFilledCell(
		BlockState state,
		@Local LevelChunkSection section,
		@Local(argsOnly = true, ordinal = 0) int worldX,
		@Local(argsOnly = true, ordinal = 1) int worldY,
		@Local(argsOnly = true, ordinal = 2) int worldZ
	) {
		return CellLights.lightState(section, worldX & 15, worldY & 15, worldZ & 15, state);
	}

	@ModifyExpressionValue(
		method = "getBlockState(II)Lnet/minecraft/world/level/block/state/BlockState;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/PalettedContainer;get(I)Ljava/lang/Object;"
		),
		require = 0
	)
	private Object frozenLib$occludeFilledCellByIndex(
		Object state,
		@Local LevelChunkSection section,
		@Local(argsOnly = true, ordinal = 1) int localIndex
	) {
		return CellLights.lightState(section, localIndex & 15, localIndex >>> 8 & 15, localIndex >>> 4 & 15, (BlockState) state);
	}
}
