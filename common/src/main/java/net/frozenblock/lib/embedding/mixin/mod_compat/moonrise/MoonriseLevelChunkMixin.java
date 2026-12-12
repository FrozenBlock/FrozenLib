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

package net.frozenblock.lib.embedding.mixin.mod_compat.moonrise;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LevelChunk.class, priority = 1100)
public abstract class MoonriseLevelChunkMixin {

	@ModifyReturnValue(method = "getFluidState(III)Lnet/minecraft/world/level/material/FluidState;", at = @At("RETURN"), require = 0)
	private FluidState frozenLib$addLoggedFluid(
		FluidState original,
		@Local(argsOnly = true, ordinal = 0) int x,
		@Local(argsOnly = true, ordinal = 1) int y,
		@Local(argsOnly = true, ordinal = 2) int z
	) {
		if (!original.isEmpty()) return original;
		final LevelChunk chunk = LevelChunk.class.cast(this);
		final int index = chunk.getSectionIndex(y);
		if (index < 0 || index >= chunk.getSectionsCount()) return original;

		final LevelChunkSection section = chunk.getSection(index);
		return LoggedFluidStorage.of(section).frozenLib$getLoggedFluid(x & 15, y & 15, z & 15);
	}
}
