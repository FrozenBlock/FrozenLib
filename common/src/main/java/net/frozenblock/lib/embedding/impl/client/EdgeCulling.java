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
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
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
public final class EdgeCulling {
	private static final float EDGE = 1.0E-4F;
	private static final Direction[] DIRECTIONS = Direction.values();
	private static final int SIDES = DIRECTIONS.length;
	private static final int LIMIT = 4096;
	private static final Map<VoxelShape, Cover[]> COVERS = new ConcurrentHashMap<>();

	public static boolean tests(BlockState state, ModelFaces faces) {
		final BlockCulling.Info info = BlockCulling.info(state);
		return !(faces.simple() && !info.merges() || info.keepsEdges());
	}

	/**
	 * @return how a block alone in its tile culls its edges, or null when vanilla's culling already decides every quad it draws
	 */
	@Nullable
	public static Member forBlock(BlockAndTintGetter level, BlockPos pos, BlockState state, BlockStateModel model) {
		return decide(level, null, pos, state, ModelFaces.of(state, model));
	}

	/**
	 * Decides the culled edges of a tile's block and embeds. Call before the tile is meshed.
	 */
	@Nullable
	public static Tile forTile(BlockAndTintGetter level, Contents contents, BlockPos pos, BlockState primary, List<Embed> parts) {
		Tile tile = null;
		final Member own = decide(level, contents, pos, primary, ModelFaces.of(primary));
		if (own != null) tile = new Tile().with(primary, own);
		for (Embed part : parts) {
			if (!part.offset().equals(Vec3.ZERO) || (tile != null && tile.has(part.state()))) continue;
			final Member member = decide(level, contents, pos, part.state(), ModelFaces.of(part.state()));
			if (member != null) tile = (tile == null ? new Tile() : tile).with(part.state(), member);
		}
		return tile;
	}

	public static Cover occlusion(BlockState state, Direction side) {
		final VoxelShape face = state.getFaceOcclusionShape(side);
		if (face == Shapes.block()) return Cover.FULL;
		return face.isEmpty() ? Cover.EMPTY : cached(face, side.getAxis());
	}

	@Nullable
	private static Member decide(BlockAndTintGetter level, @Nullable Contents contents, BlockPos pos, BlockState state, ModelFaces faces) {
		final BlockCulling.Info info = BlockCulling.info(state);
		final boolean merging = info.merges();
		if ((faces.simple() || !faces.read()) && !merging || info.keepsEdges()) return null;

		final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int full = 0;
		Cover[] partial = null;
		for (Direction side : DIRECTIONS) {
			final boolean edges = faces.drawsOn(side) && (merging || faces.needsQuadTest(side));
			final boolean backs = faces.hasBacks(side);
			if (!edges && !backs) continue;

			at.setWithOffset(pos, side);
			final BlockState neighbor = level.getBlockState(at);
			final Boolean decided = CellRendering.cullOverride(state, neighbor);
			if (decided == Boolean.TRUE) continue;

			final List<Embed> parts = contents == null ? List.of() : contents.parts(at);
			final BlockState encased = contents == null ? null : contents.encased(at);
			final BlockState drawn = encased != null && EmbedRulesImpl.showsContents(neighbor) ? encased : null;
			final boolean blockMerged = decided != null || merging && BlockCulling.merges(state, neighbor);
			final boolean merged = blockMerged || merging && mergesWithPart(state, parts);
			if (!edges && !merged) continue;

			final Direction back = side.getOpposite();
			final Cover cover;
			if (parts.isEmpty() && drawn == null) {
				cover = blockMerged ? ModelFaces.of(neighbor).mergedCover(neighbor, back) : occlusion(neighbor, back);
			} else {
				final VoxelShape face = CellOcclusion.face(neighbor, drawn, parts, back);
				VoxelShape shape = blockMerged ? or(face, ModelFaces.of(neighbor).edgeShape(back)) : face;
				if (merging) {
					for (Embed part : parts) {
						if (part.offset().equals(Vec3.ZERO) && BlockCulling.merges(state, part.state())) shape = or(shape, ModelFaces.of(part.state()).edgeShape(back));
					}
				}
				cover = shape == face ? cached(shape, side.getAxis()) : Cover.of(shape, side.getAxis());
			}
			if (cover.empty()) continue;

			final boolean front = edges && (cover.full() || faces.needsQuadTest(side)) && (faces.hasLooseEdges(side) || Block.shouldRenderFace(state, neighbor, side));
			final boolean behind = backs && merged;
			if (!front && !behind) continue;
			if (cover.full()) {
				if (front) full |= 1 << side.ordinal();
				if (behind) full |= 1 << SIDES + side.ordinal();
				continue;
			}
			if (partial == null) partial = new Cover[SIDES * 2];
			if (front) partial[side.ordinal()] = cover;
			if (behind) partial[SIDES + side.ordinal()] = cover;
		}
		return full == 0 && partial == null ? null : new Member(full, partial);
	}

	private static boolean mergesWithPart(BlockState state, List<Embed> parts) {
		for (Embed part : parts) {
			if (part.offset().equals(Vec3.ZERO) && BlockCulling.merges(state, part.state())) return true;
		}
		return false;
	}

	private static VoxelShape or(VoxelShape cover, @Nullable VoxelShape faces) {
		if (faces == null || faces.isEmpty()) return cover;
		return cover.isEmpty() ? faces : Shapes.or(cover, faces);
	}

	private static Cover cached(VoxelShape shape, Direction.Axis axis) {
		if (shape.isEmpty()) return Cover.EMPTY;
		if (shape == Shapes.block()) return Cover.FULL;

		Cover[] known = COVERS.get(shape);
		if (known == null) {
			if (COVERS.size() >= LIMIT) COVERS.clear();
			known = COVERS.computeIfAbsent(shape, key -> new Cover[3]);
		}
		final Cover cover = known[axis.ordinal()];
		if (cover != null) return cover;
		final Cover built = Cover.of(shape, axis);
		known[axis.ordinal()] = built;
		return built;
	}

	public interface Contents {
		List<Embed> parts(BlockPos pos);

		@Nullable
		BlockState encased(BlockPos pos);
	}

	/**
	 * What one side of a tile is covered by, as rectangles on the side's plane.
	 */
	public static final class Cover {
		public static final Cover EMPTY = new Cover(new float[0], false);
		public static final Cover FULL = new Cover(new float[0], true);
		private final float[] rects;
		private final boolean full;

		private Cover(float[] rects, boolean full) {
			this.rects = rects;
			this.full = full;
		}

		public static Cover of(VoxelShape shape, Direction.Axis axis) {
			if (shape.isEmpty()) return EMPTY;
			if (shape == Shapes.block() || !Shapes.joinIsNotEmpty(Shapes.block(), shape, BooleanOp.ONLY_FIRST)) return FULL;

			final int a = Coverage.planeA(axis.ordinal());
			final int b = Coverage.planeB(axis.ordinal());
			final List<AABB> boxes = shape.toAabbs();
			final float[] rects = new float[boxes.size() * 4];
			for (int i = 0; i < boxes.size(); i++) {
				final AABB box = boxes.get(i);
				rects[i * 4] = (float) min(box, a);
				rects[i * 4 + 1] = (float) min(box, b);
				rects[i * 4 + 2] = (float) max(box, a);
				rects[i * 4 + 3] = (float) max(box, b);
			}
			return new Cover(rects, false);
		}

		private static double min(AABB box, int axis) {
			return axis == 0 ? box.minX : axis == 1 ? box.minY : box.minZ;
		}

		private static double max(AABB box, int axis) {
			return axis == 0 ? box.maxX : axis == 1 ? box.maxY : box.maxZ;
		}

		public boolean empty() {
			return !this.full && this.rects.length == 0;
		}

		public boolean full() {
			return this.full;
		}

		public boolean covers(float minA, float minB, float maxA, float maxB) {
			return this.full || Coverage.rects(minA, minB, maxA, maxB, this.rects);
		}
	}

	public static final class Member {
		private final int full;
		private final Cover @Nullable [] partial;
		private final int faces;

		private Member(int full, Cover @Nullable [] partial) {
			this.full = full;
			this.partial = partial;
			int faces = 0;
			for (int i = 0; i < SIDES; i++) {
				if (this.covered(i)) faces |= 1 << i;
				if (this.covered(SIDES + i)) faces |= 1 << DIRECTIONS[i].getOpposite().ordinal();
			}
			this.faces = faces;
		}

		private boolean covered(int index) {
			return (this.full & 1 << index) != 0 || this.partial != null && this.partial[index] != null;
		}

		public boolean tests(Direction face) {
			return (this.faces & 1 << face.ordinal()) != 0;
		}

		public boolean culls(BakedQuad quad) {
			final Direction face = quad.direction();
			if (!this.tests(face)) return false;

			final Vector3fc a = quad.position0();
			final Vector3fc b = quad.position1();
			final Vector3fc c = quad.position2();
			final Vector3fc d = quad.position3();
			return this.test(
				face,
				Math.min(Math.min(a.x(), b.x()), Math.min(c.x(), d.x())),
				Math.min(Math.min(a.y(), b.y()), Math.min(c.y(), d.y())),
				Math.min(Math.min(a.z(), b.z()), Math.min(c.z(), d.z())),
				Math.max(Math.max(a.x(), b.x()), Math.max(c.x(), d.x())),
				Math.max(Math.max(a.y(), b.y()), Math.max(c.y(), d.y())),
				Math.max(Math.max(a.z(), b.z()), Math.max(c.z(), d.z()))
			);
		}

		public boolean culls(Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
			return this.tests(face) && this.test(face, minX, minY, minZ, maxX, maxY, maxZ);
		}

		private boolean test(Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
			final int axis = face.getAxis().ordinal();
			final float plane = Coverage.pick(axis, minX, minY, minZ);
			if (Coverage.pick(axis, maxX, maxY, maxZ) - plane > EDGE) return false;

			final float outer = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1F : 0F;
			final int index;
			if (Math.abs(plane - outer) <= EDGE) {
				index = face.ordinal();
			} else if (Math.abs(plane - (1F - outer)) <= EDGE) {
				index = SIDES + face.getOpposite().ordinal();
			} else {
				return false;
			}
			if ((this.full & 1 << index) != 0) return true;
			final Cover cover = this.partial == null ? null : this.partial[index];
			if (cover == null) return false;

			final int a = Coverage.planeA(axis);
			final int b = Coverage.planeB(axis);
			return cover.covers(Coverage.pick(a, minX, minY, minZ), Coverage.pick(b, minX, minY, minZ), Coverage.pick(a, maxX, maxY, maxZ), Coverage.pick(b, maxX, maxY, maxZ));
		}
	}

	public static final class Tile {
		private final List<BlockState> states = new ArrayList<>(2);
		private final List<Member> members = new ArrayList<>(2);

		private Tile with(BlockState state, Member member) {
			this.states.add(state);
			this.members.add(member);
			return this;
		}

		private boolean has(BlockState state) {
			return this.states.contains(state);
		}

		@Nullable
		public Member member(BlockState state) {
			final int index = this.states.indexOf(state);
			return index < 0 ? null : this.members.get(index);
		}
	}
}
