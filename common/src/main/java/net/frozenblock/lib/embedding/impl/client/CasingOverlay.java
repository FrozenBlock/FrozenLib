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
import java.util.Arrays;
import java.util.List;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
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
public final class CasingOverlay {
	private static final float EDGE = 1.0E-4F;
	private final int sides;
	@SuppressWarnings("unchecked")
	private final List<float[]>[] rects = new List[Direction.values().length];

	public CasingOverlay(int sides) {
		this.sides = sides;
	}

	public boolean underlays(Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
		if ((this.sides & CellMemberModel.side(face)) == 0 || !CasingClip.onCellFace(face, minX, minY, minZ, maxX, maxY, maxZ)) return false;
		if (minX < -EDGE || minY < -EDGE || minZ < -EDGE || maxX > 1F + EDGE || maxY > 1F + EDGE || maxZ > 1F + EDGE) return false;

		final float plane = plane(face);
		final Direction.Axis axis = face.getAxis();
		final float[] rect = {
			axis == Direction.Axis.X ? plane : minX,
			axis == Direction.Axis.Y ? plane : minY,
			axis == Direction.Axis.Z ? plane : minZ,
			axis == Direction.Axis.X ? plane : maxX,
			axis == Direction.Axis.Y ? plane : maxY,
			axis == Direction.Axis.Z ? plane : maxZ
		};
		List<float[]> rects = this.rects[face.ordinal()];
		if (rects == null) {
			rects = new ArrayList<>();
			this.rects[face.ordinal()] = rects;
		}
		for (float[] other : rects) if (Arrays.equals(other, rect)) return true;

		rects.add(rect);
		return true;
	}

	public static float plane(Direction face) {
		return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1F : 0F;
	}

	public static BakedQuad underlay(BakedQuad quad) {
		final BakedQuad.MaterialInfo info = quad.materialInfo();
		return new BakedQuad(
			snap(quad.position0(), quad.direction()),
			snap(quad.position1(), quad.direction()),
			snap(quad.position2(), quad.direction()),
			snap(quad.position3(), quad.direction()),
			quad.packedUV0(),
			quad.packedUV1(),
			quad.packedUV2(),
			quad.packedUV3(),
			quad.direction(),
			new BakedQuad.MaterialInfo(
				info.sprite(),
				ChunkSectionLayer.TRANSLUCENT,
				info.itemRenderType(),
				info.itemGlintRenderType(),
				info.itemGlintSpecialRenderType(),
				info.tintIndex(),
				info.shadeDirectionOverride(),
				info.lightEmission()
			)
		);
	}

	private static Vector3fc snap(Vector3fc position, Direction face) {
		final int axis = face.getAxis().ordinal();
		final float plane = plane(face);
		if (position.get(axis) == plane) return position;

		return new Vector3f(position).setComponent(axis, plane);
	}

	public @Nullable List<float[]> pieces(Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, @Nullable CasingClip clip) {
		final List<float[]> under = this.rects[face.ordinal()];
		if (under == null || under.isEmpty() || !CasingClip.onCellFace(face, minX, minY, minZ, maxX, maxY, maxZ)) {
			return clip == null ? null : clip.visible(face, minX, minY, minZ, maxX, maxY, maxZ);
		}

		final Direction.Axis axis = face.getAxis();
		final VoxelShape quad = box(axis, minX, minY, minZ, maxX, maxY, maxZ);
		final VoxelShape visible = clip == null ? quad : Shapes.join(quad, clip.cover(face), BooleanOp.ONLY_FIRST);
		final List<float[]> overlaid = new ArrayList<>(under.size());
		VoxelShape holes = Shapes.empty();
		for (float[] rect : under) {
			final VoxelShape box = box(axis, rect[0], rect[1], rect[2], rect[3], rect[4], rect[5]);
			if (!Shapes.joinIsNotEmpty(box, visible, BooleanOp.AND)) continue;

			holes = Shapes.or(holes, box);
			if (!Shapes.joinIsNotEmpty(box, visible, BooleanOp.ONLY_FIRST)) {
				overlaid.add(rect);
			} else {
				for (AABB part : Shapes.join(box, visible, BooleanOp.AND).toAabbs()) overlaid.add(rect(part));
			}
		}
		if (overlaid.isEmpty()) return clip == null ? null : clip.visible(face, minX, minY, minZ, maxX, maxY, maxZ);

		final List<float[]> pieces = new ArrayList<>();
		for (AABB part : Shapes.join(visible, holes, BooleanOp.ONLY_FIRST).toAabbs()) pieces.add(rect(part));
		pieces.addAll(overlaid);
		return pieces;
	}

	private static VoxelShape box(Direction.Axis axis, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
		return Shapes.box(
			axis == Direction.Axis.X ? 0D : clamp(minX),
			axis == Direction.Axis.Y ? 0D : clamp(minY),
			axis == Direction.Axis.Z ? 0D : clamp(minZ),
			axis == Direction.Axis.X ? 1D : clamp(maxX),
			axis == Direction.Axis.Y ? 1D : clamp(maxY),
			axis == Direction.Axis.Z ? 1D : clamp(maxZ)
		);
	}

	private static double clamp(float value) {
		return Math.clamp(value, 0F, 1F);
	}

	private static float[] rect(AABB box) {
		return new float[]{(float) box.minX, (float) box.minY, (float) box.minZ, (float) box.maxX, (float) box.maxY, (float) box.maxZ};
	}
}
