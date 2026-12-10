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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

@ClientOnly
@ApiStatus.Internal
public final class CasingClip {
	private static final float EDGE = 1.0E-4F;
	private static final int MAX_CLIPS = 1024;
	private static final int[][] PLANE_AXES = {{1, 2}, {0, 2}, {0, 1}};
	private static final Map<List<BlockState>, Optional<CasingClip>> CLIPS = new ConcurrentHashMap<>();
	@Nullable private static volatile Object models;
	private final VoxelShape[] covers;

	private CasingClip(VoxelShape[] covers) {
		this.covers = covers;
	}

	public static @Nullable CasingClip of(List<BlockState> over) {
		if (over.isEmpty()) return null;

		final Object current = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		if (current != models) {
			CLIPS.clear();
			models = current;
		}
		if (CLIPS.size() >= MAX_CLIPS) CLIPS.clear();
		return CLIPS.computeIfAbsent(List.copyOf(over), CasingClip::build).orElse(null);
	}

	private static Optional<CasingClip> build(List<BlockState> over) {
		final VoxelShape[] covers = new VoxelShape[Direction.values().length];
		boolean covered = false;
		for (Direction direction : Direction.values()) {
			VoxelShape cover = Shapes.empty();
			for (BlockState state : over) cover = Shapes.or(cover, cover(state, direction));
			covers[direction.ordinal()] = cover;
			covered |= !cover.isEmpty();
		}
		return covered ? Optional.of(new CasingClip(covers)) : Optional.empty();
	}

	/**
	 * @return what the state's model draws flat on that side, or its face occlusion when the model draws nothing there
	 */
	private static VoxelShape cover(BlockState state, Direction side) {
		final VoxelShape drawn = ModelFaces.of(state).edgeShape(side);
		return drawn == null ? state.getFaceOcclusionShape(side) : drawn;
	}

	public VoxelShape cover(Direction face) {
		return this.covers[face.ordinal()];
	}

	public static boolean onCellFace(Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
		final Direction.Axis axis = face.getAxis();
		if (axis.choose(maxX - minX, maxY - minY, maxZ - minZ) > EDGE) return false;

		final float plane = (float) axis.choose(minX, minY, minZ);
		return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? plane >= 1F - EDGE : plane <= EDGE;
	}

	public @Nullable List<float[]> visible(Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
		final VoxelShape cover = this.covers[face.ordinal()];
		if (cover.isEmpty() || !onCellFace(face, minX, minY, minZ, maxX, maxY, maxZ)) return null;

		final Direction.Axis axis = face.getAxis();
		final VoxelShape quad = Shapes.box(
			axis == Direction.Axis.X ? 0D : clamp(minX),
			axis == Direction.Axis.Y ? 0D : clamp(minY),
			axis == Direction.Axis.Z ? 0D : clamp(minZ),
			axis == Direction.Axis.X ? 1D : clamp(maxX),
			axis == Direction.Axis.Y ? 1D : clamp(maxY),
			axis == Direction.Axis.Z ? 1D : clamp(maxZ)
		);
		if (!Shapes.joinIsNotEmpty(quad, cover, BooleanOp.AND)) return null;

		final List<float[]> visible = new ArrayList<>();
		for (AABB box : Shapes.join(quad, cover, BooleanOp.ONLY_FIRST).toAabbs()) {
			visible.add(new float[]{(float) box.minX, (float) box.minY, (float) box.minZ, (float) box.maxX, (float) box.maxY, (float) box.maxZ});
		}
		return visible;
	}

	private static double clamp(float value) {
		return Math.clamp(value, 0F, 1F);
	}

	public static int[] planeAxes(Direction face) {
		return PLANE_AXES[face.getAxis().ordinal()];
	}

	public static List<BakedQuad> split(BakedQuad quad, List<float[]> rects) {
		final int[] axes = planeAxes(quad.direction());
		final int a = axes[0];
		final int b = axes[1];
		float minA = Float.MAX_VALUE;
		float maxA = -Float.MAX_VALUE;
		float minB = Float.MAX_VALUE;
		float maxB = -Float.MAX_VALUE;
		for (int i = 0; i < 4; i++) {
			final Vector3fc position = quad.position(i);
			minA = Math.min(minA, position.get(a));
			maxA = Math.max(maxA, position.get(a));
			minB = Math.min(minB, position.get(b));
			maxB = Math.max(maxB, position.get(b));
		}
		if (maxA - minA < EDGE || maxB - minB < EDGE) return List.of(quad);

		final float[] cornerU = new float[4];
		final float[] cornerV = new float[4];
		final float midA = (minA + maxA) / 2F;
		final float midB = (minB + maxB) / 2F;
		for (int i = 0; i < 4; i++) {
			final Vector3fc position = quad.position(i);
			final int corner = (position.get(a) > midA ? 1 : 0) | (position.get(b) > midB ? 2 : 0);
			cornerU[corner] = UVPair.unpackU(quad.packedUV(i));
			cornerV[corner] = UVPair.unpackV(quad.packedUV(i));
		}

		final List<BakedQuad> pieces = new ArrayList<>(rects.size());
		for (float[] rect : rects) {
			final Vector3fc[] positions = new Vector3fc[4];
			final long[] uvs = new long[4];
			for (int i = 0; i < 4; i++) {
				final Vector3fc position = quad.position(i);
				final float pieceA = position.get(a) > midA ? rect[3 + a] : rect[a];
				final float pieceB = position.get(b) > midB ? rect[3 + b] : rect[b];
				final Vector3f moved = new Vector3f(position);
				moved.setComponent(a, pieceA);
				moved.setComponent(b, pieceB);
				positions[i] = moved;
				final float s = (pieceA - minA) / (maxA - minA);
				final float t = (pieceB - minB) / (maxB - minB);
				uvs[i] = UVPair.pack(bilinear(cornerU, s, t), bilinear(cornerV, s, t));
			}
			pieces.add(new BakedQuad(positions[0], positions[1], positions[2], positions[3], uvs[0], uvs[1], uvs[2], uvs[3], quad.direction(), quad.materialInfo()));
		}

		return pieces;
	}

	/**
	 * Clamps the quad into the footprint {minX, minZ, maxX, maxZ} or {minX, minZ, maxX, maxZ, drop}, then lowers it by the drop.
	 *
	 * @return the clamped quad, or null when nothing is left
	 */
	public static @Nullable BakedQuad clamp(BakedQuad quad, float[] footprint) {
		final BakedQuad clamped = clampInto(quad, footprint);
		if (clamped == null || footprint.length < 5 || footprint[4] < EDGE) return clamped;

		final Vector3fc[] positions = new Vector3fc[4];
		for (int i = 0; i < 4; i++) positions[i] = new Vector3f(clamped.position(i)).sub(0F, footprint[4], 0F);
		return new BakedQuad(
			positions[0], positions[1], positions[2], positions[3],
			clamped.packedUV(0), clamped.packedUV(1), clamped.packedUV(2), clamped.packedUV(3),
			clamped.direction(), clamped.materialInfo()
		);
	}

	private static @Nullable BakedQuad clampInto(BakedQuad quad, float[] footprint) {
		float minX = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float minY = Float.MAX_VALUE;
		float maxY = -Float.MAX_VALUE;
		float minZ = Float.MAX_VALUE;
		float maxZ = -Float.MAX_VALUE;
		for (int i = 0; i < 4; i++) {
			final Vector3fc position = quad.position(i);
			minX = Math.min(minX, position.x());
			maxX = Math.max(maxX, position.x());
			minY = Math.min(minY, position.y());
			maxY = Math.max(maxY, position.y());
			minZ = Math.min(minZ, position.z());
			maxZ = Math.max(maxZ, position.z());
		}
		final Direction.Axis axis = quad.direction().getAxis();
		final float cropMinX = axis == Direction.Axis.X ? minX : Math.max(minX, footprint[0]);
		final float cropMaxX = axis == Direction.Axis.X ? maxX : Math.min(maxX, footprint[2]);
		final float cropMinZ = axis == Direction.Axis.Z ? minZ : Math.max(minZ, footprint[1]);
		final float cropMaxZ = axis == Direction.Axis.Z ? maxZ : Math.min(maxZ, footprint[3]);
		if (cropMaxX - cropMinX < -EDGE || cropMaxZ - cropMinZ < -EDGE) return null;
		if (axis != Direction.Axis.X && cropMaxX - cropMinX < EDGE) return null;
		if (axis != Direction.Axis.Z && cropMaxZ - cropMinZ < EDGE) return null;

		final BakedQuad cropped = split(quad, List.of(new float[]{cropMinX, minY, cropMinZ, cropMaxX, maxY, cropMaxZ})).getFirst();
		if (axis == Direction.Axis.Y) return cropped;

		final int normal = axis.ordinal();
		final float plane = axis == Direction.Axis.X ? minX : minZ;
		final float clampedPlane = Math.clamp(plane, footprint[normal == 0 ? 0 : 1], footprint[normal == 0 ? 2 : 3]);
		if (Math.abs(clampedPlane - plane) < EDGE) return cropped;

		final Vector3fc[] positions = new Vector3fc[4];
		for (int i = 0; i < 4; i++) {
			final Vector3f moved = new Vector3f(cropped.position(i));
			moved.setComponent(normal, clampedPlane);
			positions[i] = moved;
		}

		return new BakedQuad(
			positions[0], positions[1], positions[2], positions[3],
			cropped.packedUV(0), cropped.packedUV(1), cropped.packedUV(2), cropped.packedUV(3),
			cropped.direction(), cropped.materialInfo()
		);
	}

	public static float bilinear(float[] corners, float s, float t) {
		final float low = corners[0] + (corners[1] - corners[0]) * s;
		final float high = corners[2] + (corners[3] - corners[2]) * s;
		return low + (high - low) * t;
	}
}
