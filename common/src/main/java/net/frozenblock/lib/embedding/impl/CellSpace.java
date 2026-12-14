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

import java.util.function.BiFunction;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.mixin.ClipContextAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class CellSpace {

	public static VoxelShape body(BlockGetter level, BlockPos pos, Embed part) {
		return StepSurfaces.cut(level, pos, part, CellPartRules.footprint(level, pos, part.state()).move(part.offset()));
	}

	public static boolean leavesCell(VoxelShape shape) {
		if (shape.isEmpty()) return false;
		for (Direction direction : Direction.values()) if (reaches(shape, direction)) return true;
		return false;
	}

	public static boolean reaches(VoxelShape shape, Direction direction) {
		if (shape.isEmpty()) return false;

		return switch (direction) {
			case DOWN -> shape.min(Direction.Axis.Y) < 0D;
			case UP -> shape.max(Direction.Axis.Y) > 1D;
			case NORTH -> shape.min(Direction.Axis.Z) < 0D;
			case SOUTH -> shape.max(Direction.Axis.Z) > 1D;
			case WEST -> shape.min(Direction.Axis.X) < 0D;
			case EAST -> shape.max(Direction.Axis.X) > 1D;
		};
	}

	public static VoxelShape beyond(VoxelShape shape, Direction direction) {
		if (!reaches(shape, direction)) return Shapes.empty();
		return Shapes.join(shape.move(-direction.getStepX(), -direction.getStepY(), -direction.getStepZ()), Shapes.block(), BooleanOp.AND);
	}

	public static VoxelShape intrusions(BlockGetter level, BlockPos pos, @Nullable BlockPos except) {
		return intrusions(level, pos, except, (owner, part) -> body(level, owner, part));
	}

	public static VoxelShape intrusions(BlockGetter level, BlockPos pos, @Nullable BlockPos except, BiFunction<BlockPos, Embed, VoxelShape> shapes) {
		if (!mayIntrude(level, pos)) return Shapes.empty();

		VoxelShape intrusions = Shapes.empty();
		final BlockPos.MutableBlockPos owner = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			owner.setWithOffset(pos, direction);
			if (owner.equals(except)) continue;

			for (Embed part : EmbeddedBlocksImpl.get(level, owner)) {
				final VoxelShape inside = beyond(shapes.apply(owner, part), direction.getOpposite());
				if (!inside.isEmpty()) intrusions = Shapes.or(intrusions, inside);
			}
		}

		return intrusions;
	}

	public static VoxelShape occupied(BlockGetter level, BlockPos pos, @Nullable BlockPos except) {
		final BlockState primary = EmbeddedBlocksImpl.rawState(level, pos);
		VoxelShape shape = primary.getShape(level, pos);
		if (EmbedRulesImpl.mayHoldContent(primary)) {
			for (Embed part : EmbeddedBlocksImpl.get(level, pos)) shape = Shapes.or(shape, body(level, pos, part));
			final EncasedTile encased = EmbeddedBlocksImpl.encasedCell(level, pos);

			if (encased != null) {
				shape = Shapes.or(shape, encased.state().getShape(level, pos));
				for (Embed part : encased.parts()) shape = Shapes.or(shape, body(level, pos, part));
			}
		}

		return Shapes.or(shape, intrusions(level, pos, except));
	}

	public static boolean roomFor(BlockGetter level, BlockPos pos, Embed part) {
		final VoxelShape body = body(level, pos, part);
		if (body.isEmpty()) return true;
		if (Shapes.joinIsNotEmpty(body, intrusions(level, pos, null), BooleanOp.AND)) return false;

		for (Direction direction : Direction.values()) {
			final VoxelShape beyond = beyond(body, direction);
			if (!beyond.isEmpty() && Shapes.joinIsNotEmpty(beyond, occupied(level, pos.relative(direction), pos), BooleanOp.AND)) return false;
		}

		return true;
	}

	public static boolean clearToward(BlockGetter level, BlockPos pos, Embed part, Direction direction) {
		final VoxelShape beyond = beyond(body(level, pos, part), direction);
		return beyond.isEmpty() || !Shapes.joinIsNotEmpty(beyond, occupied(level, pos.relative(direction), pos), BooleanOp.AND);
	}

	public static boolean reachingRefuses(BlockGetter level, BlockPos pos, FluidState fluid) {
		if (!mayIntrude(level, pos)) return false;

		final BlockPos.MutableBlockPos owner = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			owner.setWithOffset(pos, direction);
			for (Embed part : EmbeddedBlocksImpl.get(level, owner)) {
				if (beyond(body(level, owner, part), direction.getOpposite()).isEmpty()) continue;
				if (CellPartRules.enter(level, owner.immutable(), part, fluid) == EmbedTypes.PartResponse.BLOCK) return true;
			}
		}

		return false;
	}

	public static boolean intrudes(BlockGetter level, BlockPos pos, VoxelShape shape) {
		return !shape.isEmpty() && Shapes.joinIsNotEmpty(shape, intrusions(level, pos, null), BooleanOp.AND);
	}

	public static boolean blocksPlacement(Level level, BlockPos pos, VoxelShape shape, BlockPlaceContext context) {
		if (shape.isEmpty() || !mayIntrude(level, pos)) return false;

		final BlockPos.MutableBlockPos owner = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			owner.setWithOffset(pos, direction);
			for (Embed part : EmbeddedBlocksImpl.get(level, owner)) {
				final VoxelShape inside = beyond(body(level, owner, part), direction.getOpposite());
				if (inside.isEmpty() || !Shapes.joinIsNotEmpty(inside, shape, BooleanOp.AND)) continue;

				final BlockPos at = owner.immutable();
				if (!CellPartContext.call(level, at, part, () -> part.state().canBeReplaced(context))) return true;
			}
		}

		return false;
	}

	public static @Nullable BlockHitResult clipReaching(BlockGetter level, Vec3 from, Vec3 to, BlockPos pos, BlockHitResult hit, ClipContext context) {
		if (!mayIntrude(level, pos, context)) return hit;
		final ClipContext.Block block = ((ClipContextAccessor) context).frozenLib$getBlock();
		return clip(
			level,
			from,
			to,
			pos,
			hit,
			(owner, part) -> StepSurfaces
				.cut(level, owner, part, memberShape(block, part.state(), level, owner, context)
				.move(part.offset()))
		);
	}

	private static VoxelShape memberShape(ClipContext.Block block, BlockState state, BlockGetter level, BlockPos pos, ClipContext context) {
		final VoxelShape shape = block.get(state, level, pos, context.collisionContext);
		return block == ClipContext.Block.OUTLINE
			? BlockShapeOverrideHelper.getBaseCell(state, level, pos, context.collisionContext, shape)
			: shape;
	}

	public static BlockHitResult clip(
		BlockGetter level,
		Vec3 from,
		Vec3 to,
		BlockPos pos,
		@Nullable BlockHitResult hit,
		BiFunction<BlockPos, Embed, VoxelShape> shapes
	) {
		if (!mayIntrude(level, pos)) return hit;

		BlockHitResult closest = hit;
		double distance = hit == null ? Double.MAX_VALUE : hit.getLocation().distanceToSqr(from);
		final BlockPos.MutableBlockPos owner = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			owner.setWithOffset(pos, direction);
			for (Embed part : EmbeddedBlocksImpl.get(level, owner)) {
				if (part.offset().equals(Vec3.ZERO)) continue;

				final VoxelShape inside = beyond(shapes.apply(owner, part), direction.getOpposite());
				if (inside.isEmpty()) continue;

				final BlockHitResult partHit = inside.clip(from, to, pos);
				if (partHit == null) continue;

				final double partDistance = partHit.getLocation().distanceToSqr(from);
				if (partDistance >= distance) continue;

				distance = partDistance;
				closest = new BlockHitResult(partHit.getLocation(), partHit.getDirection(), owner.immutable(), partHit.isInside());
			}
		}
		return closest;
	}

	public static boolean mayIntrude(BlockGetter level, BlockPos pos, ClipContext context) {
		final ClipSections sections = (ClipSections) context;
		final int sectionX = SectionPos.blockToSectionCoord(pos.getX());
		final int sectionY = SectionPos.blockToSectionCoord(pos.getY());
		final int sectionZ = SectionPos.blockToSectionCoord(pos.getZ());
		final long section = SectionPos.asLong(sectionX, sectionY, sectionZ);
		if (section == sections.frozenLib$quietSection()) return false;

		if (section != sections.frozenLib$busySection()) {
			if (!partsNearSection(level, sectionX, sectionY, sectionZ)) {
				sections.frozenLib$setQuietSection(section);
				return false;
			}

			sections.frozenLib$setBusySection(section);
		}

		return mayIntrude(level, pos);
	}

	private static boolean partsNearSection(BlockGetter level, int sectionX, int sectionY, int sectionZ) {
		return partsIn(level, sectionX, sectionZ, sectionY - 1, sectionY + 1)
			|| partsIn(level, sectionX - 1, sectionZ, sectionY, sectionY)
			|| partsIn(level, sectionX + 1, sectionZ, sectionY, sectionY)
			|| partsIn(level, sectionX, sectionZ - 1, sectionY, sectionY)
			|| partsIn(level, sectionX, sectionZ + 1, sectionY, sectionY);
	}

	private static boolean partsIn(BlockGetter level, int chunkX, int chunkZ, int fromSectionY, int toSectionY) {
		final ChunkAccess chunk = EmbeddedBlocksImpl.loadedChunk(level, chunkX, chunkZ);
		if (chunk == null) return false;

		for (int sectionY = fromSectionY; sectionY <= toSectionY; sectionY++) {
			final int index = chunk.getSectionIndexFromSectionY(sectionY);
			if (index >= 0 && index < chunk.getSectionsCount() && !CellPartStorage.of(chunk.getSection(index)).frozenLib$getParts().isEmpty()) return true;
		}

		return false;
	}

	public static boolean mayIntrude(BlockGetter level, BlockPos pos) {
		if (EmbeddedBlocksImpl.sectionHasParts(level, pos)) return true;

		final int x = pos.getX() & 15;
		final int y = pos.getY() & 15;
		final int z = pos.getZ() & 15;
		return x == 0 && EmbeddedBlocksImpl.sectionHasParts(level, pos.west())
			|| x == 15 && EmbeddedBlocksImpl.sectionHasParts(level, pos.east())
			|| y == 0 && EmbeddedBlocksImpl.sectionHasParts(level, pos.below())
			|| y == 15 && EmbeddedBlocksImpl.sectionHasParts(level, pos.above())
			|| z == 0 && EmbeddedBlocksImpl.sectionHasParts(level, pos.north())
			|| z == 15 && EmbeddedBlocksImpl.sectionHasParts(level, pos.south());
	}
}
