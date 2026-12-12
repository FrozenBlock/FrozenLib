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

package net.frozenblock.lib.embedding.mixin.enchantment;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import java.util.function.Function;
import net.frozenblock.lib.embedding.impl.EncasingImpl;
import net.frozenblock.lib.embedding.impl.view.HeldWaterView;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidReactions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.enchantment.effects.ReplaceDisk;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ReplaceDisk.class)
public abstract class ReplaceDiskMixin {

	@WrapOperation(
		method = "apply",
		at = @At(
			value = "INVOKE",
			target = "Ljava/util/Optional;map(Ljava/util/function/Function;)Ljava/util/Optional;"
		)
	)
	private Optional<?> frozenLib$matchHeldWater(
		Optional<?> predicate,
		Function<?, ?> mapper,
		Operation<Optional<?>> original,
		@Local(argsOnly = true) ServerLevel level,
		@Local(name = "pos") BlockPos pos
	) {
		HeldWaterView.encaseNext(null);
		final Optional<?> vanilla = original.call(predicate, mapper);
		if (predicate.isEmpty() || Boolean.TRUE.equals(vanilla.orElse(null)) || !LoggedFluidReactions.freezesBy(level, pos)) return vanilla;

		final Optional<?> held = HeldWaterView.view(level, pos, () -> original.call(predicate, mapper));
		if (Boolean.TRUE.equals(held.orElse(null))) HeldWaterView.encaseNext(pos);
		return held;
	}

	@WrapOperation(
		method = "apply",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"
		)
	)
	private boolean frozenLib$encaseHeldWater(ServerLevel level, BlockPos pos, BlockState state, Operation<Boolean> original) {
		final BlockPos encasing = HeldWaterView.encasing();
		HeldWaterView.encaseNext(null);
		if (encasing == null || !encasing.equals(pos)) return original.call(level, pos, state);

		return EncasingImpl.apply(level, pos, state);
	}
}
