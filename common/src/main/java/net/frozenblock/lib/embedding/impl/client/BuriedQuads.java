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

package net.frozenblock.lib.embedding.impl.client;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.BlockShapeCompilerHelper;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class BuriedQuads {
	private static final float DEPTH = 1.0E-3F;
	private static final float FLAT = 1.0E-4F;
	private static final Map<BlockState, Boolean> OUTLINED = new ConcurrentHashMap<>();
	private static volatile int generation = Integer.MIN_VALUE;

	/**
	 * @return the opaque shapes around a tile that holds embeds, or null when there are none
	 */
	public static @Nullable Tile forTile(BlockAndTintGetter level, CellPartRenderView view, BlockPos pos, BlockState primary, List<Embed> parts) {
		final Boxes boxes = new Boxes();
		final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int ownFrom = 0;
		int ownTo = 0;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					final boolean own = dx == 0 && dy == 0 && dz == 0;
					at.setWithOffset(pos, dx, dy, dz);
					final BlockState state = own ? primary : level.getBlockState(at);
					if (own) ownFrom = boxes.count;
					if (occludes(state)) boxes.add(ShapeBoxes.of(state.getOcclusionShape()), dx, dy, dz);
					if (own) ownTo = boxes.count;
					for (Embed part : own ? parts : view.frozenLib$getParts(at)) {
						if (!occludes(part.state())) continue;

						final VoxelShape shape = part.state().getOcclusionShape();
						final VoxelShape placed = part.offset().equals(Vec3.ZERO) ? shape : StepSurfaces.cut(state, part, shape.move(part.offset()));
						if (placed == shape) {
							boxes.add(ShapeBoxes.of(shape), dx, dy, dz);
						} else {
							boxes.add(placed, dx, dy, dz);
						}
					}
				}
			}
		}

		if (boxes.count == 0) return null;

		final float[] values = Arrays.copyOf(boxes.values, boxes.count * 6);
		if (ownTo == ownFrom || occlusionIsOutline(primary)) return new Tile(values, boxes.count, values, boxes.count);

		final float[] others = new float[(boxes.count - (ownTo - ownFrom)) * 6];
		System.arraycopy(values, 0, others, 0, ownFrom * 6);
		System.arraycopy(values, ownTo * 6, others, ownFrom * 6, (boxes.count - ownTo) * 6);
		return new Tile(values, boxes.count, others, others.length / 6);
	}

	private static boolean occludes(BlockState state) {
		return state.getRenderShape() == RenderShape.MODEL && state.canOcclude() && !state.hasOffsetFunction();
	}

	/**
	 * A block buries its own faces only where its occlusion is its outline, as occlusion can fill gaps its model leaves open.
	 */
	private static boolean occlusionIsOutline(BlockState state) {
		final int current = BlockShapeCompilerHelper.generation();
		if (generation != current) {
			OUTLINED.clear();
			generation = current;
		}

		return OUTLINED.computeIfAbsent(
			state,
			key -> !Shapes.joinIsNotEmpty(
				key.getOcclusionShape(),
				key.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
				BooleanOp.NOT_SAME
			)
		);
	}

	private static final class Boxes {
		private float[] values = new float[96];
		private int count;

		private void add(float[] boxes, int dx, int dy, int dz) {
			for (int i = 0; i < boxes.length; i += 6) {
				this.add(boxes[i] + dx, boxes[i + 1] + dy, boxes[i + 2] + dz, boxes[i + 3] + dx, boxes[i + 4] + dy, boxes[i + 5] + dz);
			}
		}

		private void add(VoxelShape shape, int dx, int dy, int dz) {
			for (AABB box : shape.toAabbs()) {
				this.add(
					(float) box.minX + dx,
					(float) box.minY + dy,
					(float) box.minZ + dz,
					(float) box.maxX + dx,
					(float) box.maxY + dy,
					(float) box.maxZ + dz
				);
			}
		}

		private void add(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
			final int at = this.count * 6;
			if (at + 6 > this.values.length) this.values = Arrays.copyOf(this.values, this.values.length * 2);
			this.values[at] = minX;
			this.values[at + 1] = minY;
			this.values[at + 2] = minZ;
			this.values[at + 3] = maxX;
			this.values[at + 4] = maxY;
			this.values[at + 5] = maxZ;
			this.count++;
		}
	}

	/**
	 * The opaque shapes in and around one tile, packed as {minX, minY, minZ, maxX, maxY, maxZ} relative to the tile.
	 */
	public static final class Tile {
		private final float[] boxes;
		private final int count;
		private final float[] aroundPrimary;
		private final int aroundPrimaryCount;

		private Tile(float[] boxes, int count, float[] aroundPrimary, int aroundPrimaryCount) {
			this.boxes = boxes;
			this.count = count;
			this.aroundPrimary = aroundPrimary;
			this.aroundPrimaryCount = aroundPrimaryCount;
		}

		public Member member(Vec3 offset) {
			return new Member(this.boxes, this.count, (float) offset.x, (float) offset.y, (float) offset.z);
		}

		public Member primary() {
			return new Member(this.aroundPrimary, this.aroundPrimaryCount, 0F, 0F, 0F);
		}
	}

	public static final class Member {
		private final float[] boxes;
		private final int count;
		private final float x;
		private final float y;
		private final float z;

		private Member(float[] boxes, int count, float x, float y, float z) {
			this.boxes = boxes;
			this.count = count;
			this.x = x;
			this.y = y;
			this.z = z;
		}

		public boolean hides(BakedQuad quad) {
			final Vector3fc a = quad.position0();
			final Vector3fc b = quad.position1();
			final Vector3fc c = quad.position2();
			final Vector3fc d = quad.position3();
			return this.hides(
				quad.direction(),
				Math.min(Math.min(a.x(), b.x()), Math.min(c.x(), d.x())),
				Math.min(Math.min(a.y(), b.y()), Math.min(c.y(), d.y())),
				Math.min(Math.min(a.z(), b.z()), Math.min(c.z(), d.z())),
				Math.max(Math.max(a.x(), b.x()), Math.max(c.x(), d.x())),
				Math.max(Math.max(a.y(), b.y()), Math.max(c.y(), d.y())),
				Math.max(Math.max(a.z(), b.z()), Math.max(c.z(), d.z()))
			);
		}

		public boolean hides(Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
			final float fromX = minX + this.x;
			final float fromY = minY + this.y;
			final float fromZ = minZ + this.z;
			final float toX = maxX + this.x;
			final float toY = maxY + this.y;
			final float toZ = maxZ + this.z;
			final int axis = face.getAxis().ordinal();
			final float low = Coverage.pick(axis, fromX, fromY, fromZ);
			final float high = Coverage.pick(axis, toX, toY, toZ);
			if (high - low > FLAT) return false;

			final int a = Coverage.planeA(axis);
			final int b = Coverage.planeB(axis);
			final float minA = Coverage.pick(a, fromX, fromY, fromZ);
			final float minB = Coverage.pick(b, fromX, fromY, fromZ);
			final float maxA = Coverage.pick(a, toX, toY, toZ);
			final float maxB = Coverage.pick(b, toX, toY, toZ);
			if (maxA - minA < FLAT || maxB - minB < FLAT) return false;

			final float probe = (low + high) / 2F + face.getAxisDirection().getStep() * DEPTH;
			return Coverage.boxes(minA, minB, maxA, maxB, this.boxes, this.count, a, b, axis, probe);
		}
	}
}
