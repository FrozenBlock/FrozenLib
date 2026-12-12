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

import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class CellLines {
	public static final double EPSILON = 1.0E-4;
	public static final double WIRE = 1D / 16D;

	public static boolean isLine(BlockState state) {
		return state.is(Blocks.REDSTONE_WIRE) || state.is(BlockTags.RAILS);
	}

	public static Reader reader(Level level) {
		return new Reader() {
			@Override
			public BlockState primary(BlockPos pos) {
				return level.isOutsideBuildHeight(pos) ? Blocks.AIR.defaultBlockState() : level.getChunkAt(pos).getBlockState(pos);
			}

			@Override
			public List<Embed> parts(BlockPos pos, BlockState primary) {
				return EmbedRulesImpl.mayHoldContent(primary) ? EmbeddedBlocksImpl.get(level, pos) : List.of();
			}
		};
	}

	// FIXME: what does kinPart mean? what are we doing with it?
	public static @Nullable Embed kinPart(Reader reader, BlockPos cell, BlockState primary, BlockState kin) {
		for (Embed part : reader.parts(cell, primary)) {
			if (part.isCentered() && CellPartRules.kin(part.state(), kin)) return part;
		}
		return null;
	}

	// FIXME: what is a "seen"? what are we doing with it?
	public static @Nullable Seen seen(Level level, BlockPos origin, double originLevel, BlockPos cell, BlockState primary, BlockState kin) {
		final Reader reader = reader(level);
		final Embed part = kinPart(reader, cell, primary, kin);
		final double other;
		if (part != null) {
			other = cell.getY() + part.offset().y;
		} else if (CellPartRules.kin(primary, kin)) {
			other = cell.getY();
		} else {
			return null;
		}

		final BlockState state = part == null ? primary : part.state();
		return new Seen(part, state, !connects(reader, level, origin, originLevel, cell, other, state));
	}

	public static @Nullable BlockPos acrossStep(Level level, BlockPos from, BlockState fromState, BlockPos target) {
		final Reader reader = reader(level);
		final double fromLevel = CellPartContext.levelOf(level, from, fromState);
		if (seen(level, from, fromLevel, target, reader.primary(target), fromState) != null) return null;

		for (BlockPos candidate : new BlockPos[]{target.below(), target.above()}) {
			final Seen seen = seen(level, from, fromLevel, candidate, reader.primary(candidate), fromState);
			if (seen != null && !seen.hidden()) return candidate;
		}

		return null;
	}

	public static BlockState seenFrom(Level level, BlockPos from, BlockState fromState, BlockPos cell) {
		final BlockState primary = reader(level).primary(cell);
		final Seen seen = seen(level, from, CellPartContext.levelOf(level, from, fromState), cell, primary, fromState);
		if (seen == null) return primary;
		if (!seen.hidden()) return seen.state();
		return seen.part() == null ? Blocks.AIR.defaultBlockState() : primary;
	}

	public static boolean connects(
		Reader reader, BlockGetter level, BlockPos origin, double originLevel, BlockPos cell, double otherLevel, BlockState kin
	) {
		final double delta = otherLevel - originLevel;
		if (Math.abs(delta) > 1D + EPSILON) return false;
		if (Math.abs(delta) <= EPSILON) return true;

		final Direction toward = horizontal(cell.getX() - origin.getX(), cell.getZ() - origin.getZ());
		if (toward == null) return true;

		final boolean rising = delta > 0D;
		final BlockPos lower = rising ? origin : cell;
		final BlockPos upper = rising ? cell : origin;
		final Direction up = rising ? toward : toward.getOpposite();
		final double from = Math.min(originLevel, otherLevel);
		final double to = Math.max(originLevel, otherLevel);
		if (vanilla(reader, lower, upper, kin, from, to)) return true;

		final boolean rails = kin.is(BlockTags.RAILS);
		return !blocked(reader, level, lower, up, from, to + WIRE, rails) && (rails || walled(reader, level, upper, up.getOpposite(), from, to));
	}

	// FIXME: what about vanilla....??
	private static boolean vanilla(Reader reader, BlockPos lower, BlockPos upper, BlockState kin, double from, double to) {
		if (from != Math.floor(from) || to != Math.floor(to)) return false;
		return holdsOnly(reader, lower, kin) && bare(reader, lower.above()) && holdsOnly(reader, upper, kin) && bare(reader, upper.below());
	}

	private static boolean holdsOnly(Reader reader, BlockPos pos, BlockState kin) {
		final BlockState primary = reader.primary(pos);
		if (!CellPartRules.kin(primary, kin) && !(primary.canBeReplaced() && !CellPartRules.isStackable(primary))) return false;

		return reader.parts(pos, primary).isEmpty();
	}

	private static boolean bare(Reader reader, BlockPos pos) {
		return reader.parts(pos, reader.primary(pos)).isEmpty();
	}

	private static boolean blocked(Reader reader, BlockGetter level, BlockPos lower, Direction up, double from, double to, boolean ramp) {
		final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
		for (int y = Mth.floor(from); y < to; y++) {
			cell.set(lower.getX(), y, lower.getZ());
			final double bottom = Math.max(from - y, 0D);
			final double top = Math.min(to - y, 1D);
			if (top <= bottom) continue;

			if (occupies(reader, level, cell, ramp ? Shapes.box(0D, bottom, 0D, 1D, top, 1D) : riser(up, bottom, top))) return true;
		}

		return false;
	}

	private static boolean occupies(Reader reader, BlockGetter level, BlockPos pos, VoxelShape path) {
		final BlockState primary = reader.primary(pos);
		if (!isLine(primary) && Shapes.joinIsNotEmpty(solid(level, pos, primary), path, BooleanOp.AND)) return true;

		for (Embed part : reader.parts(pos, primary)) {
			if (!isLine(part.state()) && Shapes.joinIsNotEmpty(CellSpace.body(level, pos, part), path, BooleanOp.AND)) return true;
		}

		return Shapes.joinIsNotEmpty(CellSpace.intrusions(level, pos, null), path, BooleanOp.AND);
	}

	private static VoxelShape solid(BlockGetter level, BlockPos pos, BlockState state) {
		final VoxelShape collision = state.getCollisionShape(level, pos);
		return collision.isEmpty() && !state.canBeReplaced() ? state.getShape(level, pos) : collision;
	}

	private static boolean walled(Reader reader, BlockGetter level, BlockPos upper, Direction face, double from, double to) {
		final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
		for (int y = Mth.floor(from); y < to; y++) {
			cell.set(upper.getX(), y, upper.getZ());
			final double bottom = Math.max(from - y, 0D);
			final double top = Math.min(to - y, 1D);
			if (top <= bottom) continue;
			if (Shapes.joinIsNotEmpty(riser(face, bottom, top), support(reader, level, cell), BooleanOp.ONLY_FIRST)) return false;
		}

		return true;
	}

	private static VoxelShape support(Reader reader, BlockGetter level, BlockPos pos) {
		final BlockState primary = reader.primary(pos);
		VoxelShape shape = primary.getCollisionShape(level, pos);
		for (Embed part : reader.parts(pos, primary)) shape = Shapes.or(shape, part.collisionShape(level, pos, CollisionContext.empty()));
		return shape;
	}

	public static VoxelShape riser(Direction toward, double bottom, double top) {
		return switch (toward) {
			case NORTH -> Shapes.box(0.1875D, bottom, 0D, 0.8125D, top, 0.0625D);
			case SOUTH -> Shapes.box(0.1875D, bottom, 0.9375D, 0.8125D, top, 1D);
			case WEST -> Shapes.box(0D, bottom, 0.1875D, 0.0625D, top, 0.8125D);
			default -> Shapes.box(0.9375D, bottom, 0.1875D, 1D, top, 0.8125D);
		};
	}

	public static double levelIn(Reader reader, BlockPos cell, BlockState kin) {
		final BlockState primary = reader.primary(cell);
		if (CellPartRules.kin(primary, kin)) return cell.getY();
		final Embed part = kinPart(reader, cell, primary, kin);
		return part == null ? Double.NaN : cell.getY() + part.offset().y;
	}

	public static double rise(Reader reader, BlockGetter level, BlockPos pos, double height, BlockState kin, Direction direction) {
		double rise = Double.NaN;
		final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
		for (int dy = -1; dy <= 1; dy++) {
			cell.set(pos.getX() + direction.getStepX(), pos.getY() + dy, pos.getZ() + direction.getStepZ());
			final double other = levelIn(reader, cell, kin);
			final double delta = other - height;
			if (!(delta > EPSILON && delta <= 1D + EPSILON) || !Double.isNaN(rise) && delta >= rise) continue;

			if (connects(reader, level, pos, height, cell, other, kin)) rise = Math.min(delta, 1D);
		}

		return rise;
	}

	public static double climb(Reader reader, BlockGetter level, BlockPos pos, double height, BlockState kin, Direction direction) {
		final double rise = rise(reader, level, pos, height, kin, direction);
		return Double.isNaN(rise) ? 1D : rise;
	}

	public static boolean isPartial(double rise) {
		return rise > EPSILON && rise < 1D - EPSILON;
	}

	public static @Nullable Direction horizontal(int dx, int dz) {
		if (dz == 0 && Math.abs(dx) == 1) return dx > 0 ? Direction.EAST : Direction.WEST;
		if (dx == 0 && Math.abs(dz) == 1) return dz > 0 ? Direction.SOUTH : Direction.NORTH;
		return null;
	}

	public static @Nullable Direction ascending(RailShape shape) {
		return switch (shape) {
			case ASCENDING_EAST -> Direction.EAST;
			case ASCENDING_WEST -> Direction.WEST;
			case ASCENDING_NORTH -> Direction.NORTH;
			case ASCENDING_SOUTH -> Direction.SOUTH;
			default -> null;
		};
	}

	public record Seen(@Nullable Embed part, BlockState state, boolean hidden) {}

	public interface Reader {
		BlockState primary(BlockPos pos);

		List<Embed> parts(BlockPos pos, BlockState primary);
	}
}
