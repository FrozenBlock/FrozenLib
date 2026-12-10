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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class EncasingImpl {

	public static boolean allows(BlockGetter level, BlockPos pos) {
		return !level.getBlockState(pos).is(Blocks.MOVING_PISTON) && EmbeddedBlocksImpl.encasedCell(level, pos) == null;
	}

	public static boolean apply(ServerLevel level, BlockPos pos, BlockState casing) {
		return allows(level, pos) && encase(level, pos, casing, level.getBlockState(pos), EmbeddedBlocksImpl.get(level, pos));
	}

	private static boolean encase(ServerLevel level, BlockPos pos, BlockState casing, BlockState primary, List<Embed> parts) {
		final List<Embed> encasedParts = new ArrayList<>();
		final List<Embed> destroyed = new ArrayList<>();
		for (Embed part : parts) {
			if (EmbedRulesImpl.breaksWhenEncased(part.state()) || part.state().hasBlockEntity()) {
				destroyed.add(part);
			} else {
				encasedParts.add(part);
			}
		}

		final BlockEntity entity = level.getBlockEntity(pos);
		final BlockState stored = CellPartRules.dry(primary);
		Optional<CompoundTag> snapshot = Optional.empty();
		Optional<CompoundTag> display = Optional.empty();
		int flags = Block.UPDATE_ALL;
		if (entity != null) {
			snapshot = Optional.of(entity.saveWithFullMetadata(level.registryAccess()));
			final CompoundTag update = entity.getUpdateTag(level.registryAccess());
			if (!update.isEmpty()) display = Optional.of(update);
			flags |= Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
		}

		if (!parts.isEmpty()) EmbeddedBlocksImpl.set(level, pos, List.of());
		level.setBlock(pos, casing, (flags & ~Block.UPDATE_NEIGHBORS) | Block.UPDATE_KNOWN_SHAPE);
		final BlockState placed = level.getBlockState(pos);
		if (placed == primary) {
			if (!parts.isEmpty()) EmbeddedBlocksImpl.set(level, pos, parts);
			return false;
		}

		for (Embed part : destroyed) EmbeddedBlocksImpl.destroy(level, pos, part);
		final EncasedTile encased = new EncasedTile(stored, encasedParts, snapshot, display);
		if (!placed.is(casing.getBlock())) {
			EmbeddedBlocksImpl.drop(level, pos, encased);
			return false;
		}

		EmbeddedBlocksImpl.storeEncased(level, pos, encased);

		final int neighborFlags = flags & ~(Block.UPDATE_NEIGHBORS | Block.UPDATE_SUPPRESS_DROPS);
		if (!primary.is(placed.getBlock())) primary.affectNeighborsAfterRemoval(level, pos, false);
		level.updateNeighborsAt(pos, primary.getBlock());
		primary.updateIndirectNeighbourShapes(level, pos, neighborFlags);
		placed.updateNeighbourShapes(level, pos, neighborFlags);
		placed.updateIndirectNeighbourShapes(level, pos, neighborFlags);

		return true;
	}
}
