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

package net.frozenblock.lib.embedding.impl;

import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.platform.api.registry.DeferredBlock;
import net.frozenblock.lib.platform.api.registry.DeferredRegister;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fills a tile whose block is gone while free-standing embeds such as heads remain. Turns back into air when the last embed goes.
 */
@ApiStatus.Internal
public final class EmptyTile extends Block {
	private static final DeferredRegister.Blocks REGISTER = DeferredRegister.createBlocks(FrozenLibConstants.MOD_ID);
	public static final DeferredBlock<EmptyTile> BLOCK = REGISTER.register(
		"empty_tile",
		id -> new EmptyTile(
			BlockBehaviour.Properties.of()
				.setId(ResourceKey.create(Registries.BLOCK, id))
				.mapColor(MapColor.NONE)
				.replaceable()
				.noCollision()
				.noOcclusion()
				.noLootTable()
				.noTerrainParticles()
				.pushReaction(PushReaction.POPPED)
				.noSound()
		)
	);

	static {
		REGISTER.register();
	}

	public EmptyTile(BlockBehaviour.Properties properties) {
		super(properties);
		for (BlockState state : this.getStateDefinition().getPossibleStates()) ((CellBehaviourState) state).frozenLib$markMayHoldContent();
	}

	public static void init() {}

	public static BlockState state() {
		return BLOCK.get().defaultBlockState();
	}

	public static boolean is(BlockState state) {
		return state.getBlock() instanceof EmptyTile;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}
}
