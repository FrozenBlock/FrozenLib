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

package net.frozenblock.lib.levelgen.blockpredicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.frozenblock.lib.levelgen.blockpredicates.impl.FrozenLibBlockPredicateTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicateType;

public class FullBlockPredicate implements BlockPredicate {
	public static final MapCodec<FullBlockPredicate> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		Vec3i.offsetCodec(16).optionalFieldOf("offset", Vec3i.ZERO).forGetter(predicate -> predicate.offset)
	).apply(instance, FullBlockPredicate::new));
	private final Vec3i offset;

	public FullBlockPredicate(Vec3i offset) {
		this.offset = offset;
	}

	@Override
	public BlockPredicateType<?> type() {
		return FrozenLibBlockPredicateTypes.FULL_BLOCK.get();
	}

	@Override
	public boolean test(LevelAccessor level, BlockPos origin) {
		final BlockPos offsetPos = origin.offset(this.offset);
		final BlockState offsetState = level.getBlockState(offsetPos);
		return offsetState.isCollisionShapeFullBlock(level, offsetPos);
	}
}
