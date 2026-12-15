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

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;
import net.minecraft.world.level.redstone.NeighborUpdater;
import net.minecraft.world.level.redstone.Orientation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CollectingNeighborUpdater.FullNeighborUpdate.class)
public abstract class FullNeighborUpdateMixin {

	@WrapWithCondition(
		method = "runNext",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/redstone/NeighborUpdater;executeUpdate(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/redstone/Orientation;Z)V"
		)
	)
	private boolean frozenLib$updateTheAddressedPart(
		Level level,
		BlockState state,
		BlockPos pos,
		Block changedBlock,
		@Nullable Orientation orientation,
		boolean movedByPiston
	) {
		if (!(level instanceof ServerLevel server) || !EmbedRulesImpl.hasFlag(state, ResolvedEmbedRules.FLAG_PART_CANDIDATE)) return true;

		final Embed part = EmbeddedBlocksImpl.asPart(server, pos, state);
		if (part == null) return true;

		CellPartContext.run(server, pos, part, () -> NeighborUpdater.executeUpdate(level, state, pos, changedBlock, orientation, movedByPiston));
		return false;
	}
}
