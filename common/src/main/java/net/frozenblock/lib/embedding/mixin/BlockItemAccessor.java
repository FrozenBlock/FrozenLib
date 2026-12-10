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

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BlockItem.class)
public interface BlockItemAccessor {

	@Invoker("getPlacementState")
	@Nullable
	BlockState frozenLib$getPlacementState(BlockPlaceContext context);

	@Invoker("placeBlock")
	boolean frozenLib$placeBlock(BlockPlaceContext context, BlockState state);

	@Invoker("updateBlockStateFromTag")
	static BlockState frozenLib$updateBlockStateFromTag(BlockPos pos, Level level, ItemStack stack, BlockState state) {
		throw new AssertionError();
	}

	@Invoker("updateBlockEntityComponents")
	static void frozenLib$updateBlockEntityComponents(Level level, BlockPos pos, ItemStack stack) {
		throw new AssertionError();
	}

	@Invoker("getPlaceSound")
	@Nullable
	Holder<SoundEvent> frozenLib$getPlaceSound(BlockSoundSet blockSoundSet);
}
