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
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.lib.embedding.impl.CellLights;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "ca.spottedleaf.moonrise.patches.starlight.light.BlockStarLightEngine")
public abstract class MoonriseBlockStarLightEngineMixin {

	@ModifyExpressionValue(
		method = {
			"checkBlock(Lnet/minecraft/world/level/chunk/LightChunkGetter;III)V",
			"calculateLightValue(Lnet/minecraft/world/level/chunk/LightChunkGetter;IIII)I"
		},
		at = @At(
			value = "INVOKE",
			target = "Lca/spottedleaf/moonrise/common/PlatformHooks;getLightEmission(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)I"
		),
		require = 0
	)
	private int frozenLib$addEmbeddedEmission(
		int original,
		@Local(argsOnly = true) LightChunkGetter chunks,
		@Local(argsOnly = true, ordinal = 0) int x,
		@Local(argsOnly = true, ordinal = 1) int y,
		@Local(argsOnly = true, ordinal = 2) int z,
		@Local(ordinal = 0) BlockState state
	) {
		if (original >= LightEngine.MAX_LEVEL || state != CellPartRules.occluder() && !EmbedRulesImpl.mayHoldContent(state)) return original;
		return Math.max(original, CellLights.getEmissionAt(chunks, x, y, z));
	}

	@ModifyExpressionValue(
		method = "lightChunk(Lnet/minecraft/world/level/chunk/LightChunkGetter;Lnet/minecraft/world/level/chunk/ChunkAccess;Z)V",
		at = @At(
			value = "INVOKE",
			target = "Lca/spottedleaf/moonrise/common/PlatformHooks;getLightEmission(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)I"
		),
		require = 0
	)
	private int frozenLib$addEmbeddedSourceEmission(
		int original,
		@Local(argsOnly = true) ChunkAccess chunk,
		@Local BlockPos pos,
		@Local(ordinal = 0) BlockState state
	) {
		if (original >= LightEngine.MAX_LEVEL || state != CellPartRules.occluder() && !EmbedRulesImpl.mayHoldContent(state)) return original;
		return Math.max(original, CellLights.getEmissionAt(chunk, pos.getX(), pos.getY(), pos.getZ()));
	}

	@ModifyReturnValue(
		method = "getSources(Lnet/minecraft/world/level/chunk/LightChunkGetter;Lnet/minecraft/world/level/chunk/ChunkAccess;)Ljava/util/List;",
		at = @At("RETURN"),
		require = 0
	)
	private List<BlockPos> frozenLib$addEmbeddedSources(
		List<BlockPos> original,
		@Local(argsOnly = true) ChunkAccess chunk
	) {
		final List<BlockPos> embedded = new ArrayList<>();
		CellLights.forEachSource(chunk, (pos, state) -> embedded.add(pos.immutable()));
		if (embedded.isEmpty()) return original;

		final List<BlockPos> sources = new ArrayList<>(original.size() + embedded.size());
		sources.addAll(original);
		sources.addAll(embedded);
		return sources;
	}
}
