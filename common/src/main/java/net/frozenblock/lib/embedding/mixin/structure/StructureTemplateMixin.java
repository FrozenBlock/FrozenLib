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

package net.frozenblock.lib.embedding.mixin.structure;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.frozenblock.lib.embedding.impl.CellReplaceContext;
import net.frozenblock.lib.embedding.impl.StructureCells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StructureTemplate.class)
public abstract class StructureTemplateMixin {
	@Unique
	@Nullable private List<StructureCells.Cell> frozenLib$cells;

	@Inject(method = "fillFromWorld", at = @At("RETURN"))
	private void frozenLib$captureCells(
		Level level,
		BlockPos position,
		Vec3i size,
		boolean includeEntities,
		List<Block> ignoreBlocks,
		CallbackInfo info
	) {
		this.frozenLib$cells = StructureCells.capture(level, position, size, ignoreBlocks);
	}

	@Inject(method = "save", at = @At("RETURN"))
	private void frozenLib$saveCells(CompoundTag tag, CallbackInfoReturnable<CompoundTag> info) {
		final List<StructureCells.Cell> cells = this.frozenLib$cells;
		if (cells != null && !cells.isEmpty()) info.getReturnValue().store(StructureCells.KEY, StructureCells.CODEC, cells);
	}

	@Inject(method = "loadFrom", at = @At("RETURN"))
	private void frozenLib$loadCells(HolderGetter<Block> blockLookup, CompoundTag tag, CallbackInfo info) {
		this.frozenLib$cells = tag.read(StructureCells.KEY, StructureCells.CODEC)
			.map(cells -> StructureCells.within(cells, StructureTemplate.class.cast(this).getSize()))
			.orElse(null);
	}

	@WrapMethod(method = "placeInWorld")
	private boolean frozenLib$replaceWholeCells(
		ServerLevelAccessor level,
		BlockPos position,
		BlockPos referencePos,
		StructurePlaceSettings settings,
		RandomSource random,
		int updateMode,
		Operation<Boolean> original
	) {
		return CellReplaceContext.replacing(() -> {
			final boolean placed = original.call(level, position, referencePos, settings, random, updateMode);
			final List<StructureCells.Cell> cells = this.frozenLib$cells;
			if (placed && cells != null) StructureCells.place(level, position, settings, cells);
			return placed;
		});
	}
}
