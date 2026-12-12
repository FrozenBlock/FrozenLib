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

package net.frozenblock.lib.embedding.mixin.light;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellLights;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockLightEngine.class)
public abstract class BlockLightEngineMixin {

	@ModifyReturnValue(method = "getEmission", at = @At("RETURN"))
	private int frozenLib$addLoggedEmission(
		int original,
		@Local(argsOnly = true) long blockNode,
		@Local(argsOnly = true) BlockState state
	) {
		if (original >= LightEngine.MAX_LEVEL || state != CellPartRules.occluder() && !EmbedRulesImpl.mayHoldContent(state)) return original;

		final int x = BlockPos.getX(blockNode);
		final int y = BlockPos.getY(blockNode);
		final int z = BlockPos.getZ(blockNode);
		final LightEngineAccessor engine = (LightEngineAccessor) this;
		final LightChunk lightChunk = engine.frozenLib$getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
		if (!(lightChunk instanceof ChunkAccess chunk)) return original;

		final int index = chunk.getSectionIndex(y);
		if (index < 0 || index >= chunk.getSectionsCount()) return original;

		final int emission = CellLights.getEmissionAt(chunk.getSection(index), x & 15, y & 15, z & 15);
		if (emission <= original) return original;
		if (original == 0 && !((LayerLightSectionStorageAccessor) engine.frozenLib$getStorage()).frozenLib$lightOnInSection(SectionPos.blockToSection(blockNode))) {
			return original;
		}

		return emission;
	}
}
