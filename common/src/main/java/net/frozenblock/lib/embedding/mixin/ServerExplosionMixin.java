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
import java.util.function.BiConsumer;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {

	@WrapOperation(
		method = "interactWithBlocks",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;onExplosionHit(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Explosion;Ljava/util/function/BiConsumer;)V"
		)
	)
	private void frozenLib$explodeCellContents(
		BlockState state,
		ServerLevel level,
		BlockPos pos,
		Explosion explosion,
		BiConsumer<ItemStack, BlockPos> onHit,
		Operation<Void> original
	) {
		if (!state.isAir()) {
			if (explosion.getBlockInteraction() == Explosion.BlockInteraction.TRIGGER_BLOCK) {
				EmbeddedBlocksImpl.triggerContents(level, pos, explosion, onHit);
			} else {
				EmbeddedBlocksImpl.explodeContents(level, pos, explosion, onHit);
			}
		}

		original.call(state, level, pos, explosion, onHit);
	}
}
