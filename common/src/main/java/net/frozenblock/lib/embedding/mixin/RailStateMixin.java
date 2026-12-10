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
import net.frozenblock.lib.embedding.impl.CellLines;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.RailState;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RailState.class)
public abstract class RailStateMixin {

	@Shadow
	@Final
	private BlockPos pos;
	@Shadow
	private BlockState state;

	@WrapOperation(
		method = "getRail",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$railSeenFromHere(Level level, BlockPos pos, Operation<BlockState> original) {
		if (!CellPartContext.isOpen()) return original.call(level, pos);
		return CellLines.seenFrom(level, this.pos, this.state, pos);
	}

	@WrapOperation(
		method = "hasRail",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/BaseRailBlock;isRail(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private boolean frozenLib$railNearHere(Level level, BlockPos pos, Operation<Boolean> original) {
		if (!CellPartContext.isOpen()) return original.call(level, pos);
		return BaseRailBlock.isRail(CellLines.seenFrom(level, this.pos, this.state, pos));
	}

	@WrapOperation(
		method = {"place", "connectTo"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/BaseRailBlock;isRail(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private boolean frozenLib$ascendPartialSteps(Level level, BlockPos above, Operation<Boolean> original) {
		if (!CellPartContext.isOpen()) return original.call(level, above);

		final Direction direction = CellLines.horizontal(above.getX() - this.pos.getX(), above.getZ() - this.pos.getZ());
		if (direction == null) return original.call(level, above);
		return !Double.isNaN(CellLines.rise(CellLines.reader(level), level, this.pos, CellPartContext.levelOf(level, this.pos, this.state), this.state, direction));
	}
}
