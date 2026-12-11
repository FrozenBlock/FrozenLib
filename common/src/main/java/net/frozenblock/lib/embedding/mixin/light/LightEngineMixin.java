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
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightEngine.class)
public abstract class LightEngineMixin {

	@ModifyReturnValue(method = "getState", at = @At("RETURN"))
	private BlockState frozenLib$occludeFilledCell(
		BlockState original,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "chunk") LightChunk lightChunk
	) {
		if (original.isAir() || original.isSolidRender() || !EmbedRulesImpl.mayHoldContent(original) || !(lightChunk instanceof ChunkAccess chunk)) return original;

		final int index = chunk.getSectionIndex(pos.getY());
		if (index < 0 || index >= chunk.getSectionsCount()) return original;
		return CellLights.lightState(chunk.getSection(index), pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, original);
	}
}
