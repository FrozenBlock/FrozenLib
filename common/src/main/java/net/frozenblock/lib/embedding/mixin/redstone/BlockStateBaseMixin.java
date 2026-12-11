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

package net.frozenblock.lib.embedding.mixin.redstone;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.CellBehaviourState;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Redstone;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin implements CellBehaviourState {
	@Unique
	private static final EmbedThreadLocal<int[]> FROZENLIB$DIRECT = EmbedThreadLocal.withInitial(() -> new int[1]);

	@ModifyReturnValue(method = "isRedstoneConductor", at = @At("RETURN"))
	private boolean frozenLib$isCellRedstoneConductor(
		boolean original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return original || this.frozenLib$mayHoldContent() && EmbeddedBlocksImpl.fillsCell(level, pos, BlockState.class.cast(this));
	}

	@ModifyReturnValue(method = "getSignal", at = @At("RETURN"))
	private int frozenLib$getPartSignal(
		int original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) Direction direction
	) {
		if (original >= Redstone.SIGNAL_MAX || !this.frozenLib$mayHoldContent() || FROZENLIB$DIRECT.get()[0] > 0) return original;
		if (EmbeddedBlocksImpl.rawState(level, pos) != (Object) this) return original;
		return EmbeddedBlocksImpl.getSignal(level, pos, direction, original, false);
	}

	@WrapMethod(method = "getDirectSignal")
	private int frozenLib$getPartDirectSignal(BlockGetter level, BlockPos pos, Direction direction, Operation<Integer> original) {
		if (!this.frozenLib$mayHoldContent()) return original.call(level, pos, direction);

		final int[] depth = FROZENLIB$DIRECT.get();
		depth[0]++;
		final int own;
		try {
			own = original.call(level, pos, direction);
		} finally {
			depth[0]--;
		}

		if (own >= Redstone.SIGNAL_MAX || EmbeddedBlocksImpl.rawState(level, pos) != (Object) this) return own;

		return EmbeddedBlocksImpl.getSignal(level, pos, direction, own, true);
	}
}
