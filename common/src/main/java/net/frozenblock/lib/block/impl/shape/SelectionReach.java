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

package net.frozenblock.lib.block.impl.shape;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.clipgroup.ClipGroupContext;
import net.frozenblock.lib.block.impl.shape.feature.LoadedBlockShapeFeatures;
import net.frozenblock.lib.block.impl.shape.feature.Reach;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class SelectionReach {

	public static boolean mayReach(ClipContext context) {
		return LoadedBlockShapeFeatures.getReach().offsets().length != 0 && ((SelectionClip) context).frozenLib$aimsAtSelections();
	}

	/**
	 * @param hit the hit in the tile itself
	 * @return the nearer of that and any neighboring selection reaching into the tile, credited to its own block
	 */
	public static @Nullable BlockHitResult clip(BlockGetter level, ClipContext context, BlockPos pos, @Nullable BlockHitResult hit) {
		final Reach reach = LoadedBlockShapeFeatures.getReach();
		final int[] offsets = reach.offsets();
		if (offsets.length == 0 || !((SelectionClip) context).frozenLib$aimsAtSelections()) return hit;

		final Vec3 from = context.getFrom();
		final Vec3 to = context.getTo();
		final double dx = to.x - from.x;
		final double dy = to.y - from.y;
		final double dz = to.z - from.z;
		final int tileX = pos.getX();
		final int tileY = pos.getY();
		final int tileZ = pos.getZ();
		double enter = 0D;
		double exit = 1D;

		if (dx != 0D) {
			final double first = (tileX - from.x) / dx;
			final double second = (tileX + 1D - from.x) / dx;
			enter = Math.max(enter, Math.min(first, second));
			exit = Math.min(exit, Math.max(first, second));
		} else if (from.x < tileX || from.x > tileX + 1D) {
			return hit;
		}

		if (dy != 0D) {
			final double first = (tileY - from.y) / dy;
			final double second = (tileY + 1D - from.y) / dy;
			enter = Math.max(enter, Math.min(first, second));
			exit = Math.min(exit, Math.max(first, second));
		} else if (from.y < tileY || from.y > tileY + 1D) {
			return hit;
		}

		if (dz != 0D) {
			final double first = (tileZ - from.z) / dz;
			final double second = (tileZ + 1D - from.z) / dz;
			enter = Math.max(enter, Math.min(first, second));
			exit = Math.min(exit, Math.max(first, second));
		} else if (from.z < tileZ || from.z > tileZ + 1D) {
			return hit;
		}

		if (enter > exit) return hit;

		final double lowX = from.x + dx * (dx >= 0D ? enter : exit) - tileX;
		final double highX = from.x + dx * (dx >= 0D ? exit : enter) - tileX;
		final double lowY = from.y + dy * (dy >= 0D ? enter : exit) - tileY;
		final double highY = from.y + dy * (dy >= 0D ? exit : enter) - tileY;
		final double lowZ = from.z + dz * (dz >= 0D ? enter : exit) - tileZ;
		final double highZ = from.z + dz * (dz >= 0D ? exit : enter) - tileZ;
		final int minY = level.getMinY();
		final int maxY = level.getMaxY();

		final double[] regions = reach.regions();
		final CollisionContext collision = context.collisionContext;
		final double length = dx * dx + dy * dy + dz * dz;
		BlockHitResult closest = hit;
		double distance = hit == null ? Double.MAX_VALUE : hit.getLocation().distanceToSqr(from);
		BlockPos.MutableBlockPos owner = null;
		ChunkAccess chunk = null;
		int chunkX = 0;
		int chunkZ = 0;

		for (int i = 0; i < offsets.length; i++) {
			final int region = i * 6;
			if (!(regions[region] <= highX & regions[region + 3] >= lowX & regions[region + 1] <= highY & regions[region + 4] >= lowY
				& regions[region + 2] <= highZ & regions[region + 5] >= lowZ)) {
				continue;
			}

			final int bit = offsets[i];
			final int ownerY = tileY + 1 - bit / 3 % 3;
			if (ownerY < minY || ownerY > maxY) continue;

			if (owner == null) owner = new BlockPos.MutableBlockPos();
			owner.set(tileX + 1 - bit / 9, ownerY, tileZ + 1 - bit % 3);
			final int ownerChunkX = SectionPos.blockToSectionCoord(owner.getX());
			final int ownerChunkZ = SectionPos.blockToSectionCoord(owner.getZ());
			if (chunk == null || ownerChunkX != chunkX || ownerChunkZ != chunkZ) {
				chunk = EmbeddedBlocksImpl.loadedChunk(level, ownerChunkX, ownerChunkZ);
				if (chunk == null) continue;
				chunkX = ownerChunkX;
				chunkZ = ownerChunkZ;
			}

			final BlockState state = chunk.getBlockState(owner);
			if ((reach.of(state) & 1 << bit) == Reach.DEFAULT_REACH_MASK || ((ClipGroupContext) context).frozenLib$passesThrough(state)) continue;

			final ShapeGetter getter = BlockShapeOverrideHelper.getBaseOrAnimatedSelection(state);
			final AABB bounds = getter == null ? null : getter.reachBounds();
			if (bounds == null) continue;

			final double ownerX = owner.getX() - tileX;
			final double ownerZ = owner.getZ() - tileZ;
			final double fromTileY = ownerY - tileY;
			if (!(bounds.minX + ownerX <= highX & bounds.maxX + ownerX >= lowX & bounds.minY + fromTileY <= highY & bounds.maxY + fromTileY >= lowY
				& bounds.minZ + ownerZ <= highZ & bounds.maxZ + ownerZ >= lowZ)) {
				continue;
			}

			final double meets = meets(
				Math.max(owner.getX() + bounds.minX, tileX), Math.max(ownerY + bounds.minY, tileY), Math.max(owner.getZ() + bounds.minZ, tileZ),
				Math.min(owner.getX() + bounds.maxX, tileX + 1D), Math.min(ownerY + bounds.maxY, tileY + 1D), Math.min(owner.getZ() + bounds.maxZ, tileZ + 1D),
				from, dx, dy, dz, enter, exit
			);
			if (meets < 0D || meets * meets * length >= distance) continue;

			final BlockPos at = owner.immutable();
			final VoxelShape shape = getter.get(state, level, at, collision, getter.needsOwn() ? state.getShape(level, at, collision) : Shapes.empty());
			if (shape.isEmpty()) continue;

			final BlockHitResult partHit = level.clipWithInteractionOverride(from, to, at, shape, state);
			if (partHit == null || beyond(partHit.getLocation(), pos, dx, dy, dz)) continue;

			final double partDistance = partHit.getLocation().distanceToSqr(from);
			if (partDistance >= distance) continue;

			distance = partDistance;
			closest = partHit;
		}

		return closest;
	}

	/**
	 * @param enter the fraction of the ray at which it enters the tile
	 * @param exit the fraction at which it leaves
	 * @return the fraction at which it enters the box between the two, or -1 if it doesn't
	 */
	private static double meets(
		double minX,
		double minY,
		double minZ,
		double maxX,
		double maxY,
		double maxZ,
		Vec3 from,
		double dx,
		double dy,
		double dz,
		double enter,
		double exit
	) {
		if (minX >= maxX || minY >= maxY || minZ >= maxZ) return -1D;

		if (dx != 0D) {
			final double first = (minX - from.x) / dx;
			final double second = (maxX - from.x) / dx;
			enter = Math.max(enter, Math.min(first, second));
			exit = Math.min(exit, Math.max(first, second));
			if (enter > exit) return -1D;
		} else if (from.x < minX || from.x > maxX) {
			return -1D;
		}

		if (dy != 0D) {
			final double first = (minY - from.y) / dy;
			final double second = (maxY - from.y) / dy;
			enter = Math.max(enter, Math.min(first, second));
			exit = Math.min(exit, Math.max(first, second));
			if (enter > exit) return -1D;
		} else if (from.y < minY || from.y > maxY) {
			return -1D;
		}

		if (dz != 0D) {
			final double first = (minZ - from.z) / dz;
			final double second = (maxZ - from.z) / dz;
			enter = Math.max(enter, Math.min(first, second));
			exit = Math.min(exit, Math.max(first, second));
			if (enter > exit) return -1D;
		} else if (from.z < minZ || from.z > maxZ) {
			return -1D;
		}

		return enter;
	}

	private static boolean beyond(Vec3 location, BlockPos tile, double dx, double dy, double dz) {
		if (dx > 0D ? location.x > tile.getX() + 1D : dx < 0D && location.x < tile.getX()) return true;
		if (dy > 0D ? location.y > tile.getY() + 1D : dy < 0D && location.y < tile.getY()) return true;
		return dz > 0D ? location.z > tile.getZ() + 1D : dz < 0D && location.z < tile.getZ();
	}
}
