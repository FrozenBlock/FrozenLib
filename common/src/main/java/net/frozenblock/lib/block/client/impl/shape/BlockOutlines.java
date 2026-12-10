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

package net.frozenblock.lib.block.client.impl.shape;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class BlockOutlines {
	public static final int MOST_JOINED = 64;
	@Nullable
	private static Joined last;

	public static VoxelShape aimed(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape outline) {
		final VoxelShape own = BlockShapes.ownOutline(state, level, pos, context, outline);
		final BlockShapes.Outline rule = BlockShapes.outline(state);
		if (rule == null || rule.connect().length == 0) return own;

		final Joined last = BlockOutlines.last;
		if (last != null && last.holds(state, level, pos, context, own)) return last.shape;
		final Joined joined = join(state, rule, level, pos.immutable(), context, own);
		BlockOutlines.last = joined;
		return joined.shape;
	}

	private static Joined join(BlockState state, BlockShapes.Outline rule, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape own) {
		final int generation = BlockShapes.generation();
		final List<BlockPos> read = new ArrayList<>();
		final List<BlockState> readStates = new ArrayList<>();
		final List<BlockPos> members = new ArrayList<>();
		final List<BlockState> memberStates = new ArrayList<>();
		final List<BlockShapes.Outline> rules = new ArrayList<>();
		final List<VoxelShape> shapes = new ArrayList<>();
		final LongOpenHashSet joined = new LongOpenHashSet();
		read.add(pos);
		readStates.add(state);
		members.add(pos);
		memberStates.add(state);
		rules.add(rule);
		shapes.add(own);
		joined.add(pos.asLong());

		VoxelShape shape = own;
		search:
		for (int member = 0; member < members.size(); member++) {
			final BlockPos at = members.get(member);
			for (Direction direction : rules.get(member).connect()) {
				final BlockPos next = at.relative(direction);
				if (joined.contains(next.asLong())) continue;
				final BlockState nextState = level.getBlockState(next);
				read.add(next);
				readStates.add(nextState);
				final BlockShapes.Outline nextRule = BlockShapes.outline(nextState);
				if (nextRule == null || !connects(nextRule, direction.getOpposite())) continue;
				if (members.size() >= MOST_JOINED) break search;

				joined.add(next.asLong());
				final VoxelShape nextShape = BlockShapes.ownOutline(nextState, level, next, context, nextState.getShape(level, next, context));
				members.add(next);
				memberStates.add(nextState);
				rules.add(nextRule);
				shapes.add(nextShape);
				shape = OrientedShape.or(shape, nextShape.move(next.getX() - pos.getX(), next.getY() - pos.getY(), next.getZ() - pos.getZ()));
			}
		}
		return new Joined(
			pos.asLong(),
			generation,
			read.toArray(BlockPos[]::new),
			readStates.toArray(BlockState[]::new),
			members.toArray(BlockPos[]::new),
			memberStates.toArray(BlockState[]::new),
			shapes.toArray(VoxelShape[]::new),
			shape
		);
	}

	private static boolean connects(BlockShapes.Outline rule, Direction direction) {
		for (Direction connected : rule.connect()) {
			if (connected == direction) return true;
		}
		return false;
	}

	private static final class Joined {
		private final long pos;
		private final int generation;
		private final BlockPos[] read;
		private final BlockState[] readStates;
		private final BlockPos[] members;
		private final BlockState[] memberStates;
		private final VoxelShape[] shapes;
		private final VoxelShape shape;

		private Joined(long pos, int generation, BlockPos[] read, BlockState[] readStates, BlockPos[] members, BlockState[] memberStates, VoxelShape[] shapes, VoxelShape shape) {
			this.pos = pos;
			this.generation = generation;
			this.read = read;
			this.readStates = readStates;
			this.members = members;
			this.memberStates = memberStates;
			this.shapes = shapes;
			this.shape = shape;
		}

		private boolean holds(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape own) {
			if (this.pos != pos.asLong() || this.generation != BlockShapes.generation() || this.readStates[0] != state || this.shapes[0] != own) return false;
			for (int i = 1; i < this.read.length; i++) {
				if (level.getBlockState(this.read[i]) != this.readStates[i]) return false;
			}
			for (int i = 1; i < this.members.length; i++) {
				final BlockPos member = this.members[i];
				final BlockState memberState = this.memberStates[i];
				if (BlockShapes.ownOutline(memberState, level, member, context, memberState.getShape(level, member, context)) != this.shapes[i]) return false;
			}
			return true;
		}
	}
}
