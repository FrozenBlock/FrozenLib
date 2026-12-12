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

package net.frozenblock.lib.embedding.mixin.chunk;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellPartSection;
import net.frozenblock.lib.embedding.impl.ChunkSectionContents;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProtoChunk.class)
public abstract class ProtoChunkMixin {

	@ModifyReturnValue(method = "setBlockState", at = @At("RETURN"))
	private @Nullable BlockState frozenLib$dropReplacedContents(
		@Nullable BlockState previous,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) BlockState state
	) {
		final ProtoChunk chunk = ProtoChunk.class.cast(this);
		if (previous == null || chunk.isOutsideBuildHeight(pos)) return previous;

		final ChunkSectionContents contents = ((CellPartSection) chunk.getSection(chunk.getSectionIndex(pos.getY()))).frozenLib$heldContents();
		if (contents == null) return previous;

		if (!previous.is(state.getBlock())) EmbeddedBlocksImpl.clearReplaced(chunk, pos);
		if (!EmbedRulesImpl.mayHoldContent(state) && contents.holds(LoggedFluidStorage.pack(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15))) {
			EmbedRulesImpl.markMayHoldContent(state);
		}

		return previous;
	}
}
