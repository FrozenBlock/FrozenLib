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

package net.frozenblock.lib.block.mixin.shape;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.SelectionClip;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClipContext.class)
public class ClipContextMixin implements SelectionClip {
	@Shadow
	@Final
	private ClipContext.Block block;
	@Shadow
	@Final
	private CollisionContext collisionContext;

	@ModifyExpressionValue(
		method = "getBlockShape",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/ClipContext$Block;get(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		)
	)
	private VoxelShape frozenLib$selectionShape(
		VoxelShape shape,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return this.block == ClipContext.Block.OUTLINE ? BlockShapeOverrideHelper.getBaseCell(state, level, pos, this.collisionContext, shape) : shape;
	}

	@Unique
	@Override
	public boolean frozenLib$aimsAtSelections() {
		return this.block == ClipContext.Block.OUTLINE;
	}
}
