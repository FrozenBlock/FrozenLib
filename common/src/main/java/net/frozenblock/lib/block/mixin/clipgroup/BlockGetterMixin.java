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

package net.frozenblock.lib.block.mixin.clipgroup;

import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.block.impl.clipgroup.ClipGroup;
import net.frozenblock.lib.block.impl.clipgroup.ClipGroupContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BlockGetter.class)
public interface BlockGetterMixin {

	@ModifyVariable(method = "clip", at = @At("HEAD"), argsOnly = true)
	default ClipContext frozenLib$setupClipGroups(ClipContext context) {
		ClipGroup.start((BlockGetter) this, context);
		return context;
	}

	@ModifyArg(
		method = "lambda$clip$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/BlockGetter;clipWithInteractionOverride(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/phys/BlockHitResult;"
		),
		index = 3
	)
	default VoxelShape frozenLib$passThroughClipGroups(
		Vec3 from,
		Vec3 to,
		BlockPos pos,
		VoxelShape shape,
		BlockState state,
		@Local(argsOnly = true) ClipContext context
	) {
		return ((ClipGroupContext) context).frozenLib$passesThrough(state) ? Shapes.empty() : shape;
	}
}
