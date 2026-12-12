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

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

@ClientOnly
@ApiStatus.Internal
public final class Retextures {
	private static final float EDGE = 1.0E-4F;
	private static final float DEPTH = 0.01F;
	private static final float[] FULL = {0F, 1F, 0F, 1F};
	private static final float[] NONE = new float[0];
	private static final int EVERY_FACE = 0b111111;
	private static final Direction[] DIRECTIONS = Direction.values();
	private static final Direction.Axis[] AXES = Direction.Axis.values();
	private static final EmbedThreadLocal<Retextures> SCRATCH = EmbedThreadLocal.withInitial(Retextures::new);
	private final BlockState[] states = new BlockState[27];
	private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
	private final float[][] contacts = new float[81][];
	private final boolean[] contacted = new boolean[81];
	@Nullable private BlockState ownState;
	private float[] ownBoxes = NONE;
	@Nullable private BlockAndTintGetter level;
	@Nullable private CellPartRenderView view;
	@Nullable private BlockPos pos;
	@Nullable private List<BlockState> evaluated;
	@Nullable private List<Member> members;
	@Nullable private List<Boolean> culled;

	private Retextures() {}

	private Retextures reset(BlockAndTintGetter level, @Nullable CellPartRenderView view, BlockPos pos) {
		this.level = level;
		this.view = view;
		this.pos = pos;
		Arrays.fill(this.states, null);
		return this;
	}

	public static boolean retextures(BlockState state) {
		if (!BlockOverlays.retexturing()) return false;
		final BlockOverlays.Overlay overlay = BlockOverlays.overlay(state);
		return overlay != null && overlay.retextures();
	}

	public static @Nullable Member forBlock(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		if (!BlockOverlays.retexturing()) return null;
		final BlockOverlays.Overlay overlay = BlockOverlays.overlay(state);

		if (overlay == null || !overlay.retextures()) return null;

		return SCRATCH.get().reset(level, null, pos).evaluateOnce(state, overlay, ModelFaces.of(state).inner());
	}

	/**
	 * @param inner the faces of the block's model that no neighbor culls, as bits by direction
	 * @return the faces a block alone in its tile retextures, or null when it keeps every texture
	 */
	public static @Nullable Member forBlock(BlockAndTintGetter level, BlockPos pos, BlockState state, int inner) {
		if (!BlockOverlays.retexturing()) return null;

		final BlockOverlays.Overlay overlay = BlockOverlays.overlay(state);
		if (overlay == null || !overlay.retextures()) return null;

		return SCRATCH.get().reset(level, null, pos).evaluateOnce(state, overlay, inner);
	}

	/**
	 * Decides the faces of every block in a tile with contents. Call before the tile is meshed.
	 *
	 * @return the tile's retextured blocks, or null when none changes a texture
	 */
	public static @Nullable Retextures forTile(
		BlockAndTintGetter level,
		CellPartRenderView view,
		BlockPos pos,
		BlockState primary,
		List<Embed> parts,
		@Nullable EncasedTile encased
	) {
		if (!BlockOverlays.retexturing() || !anyRetextures(primary, parts, encased)) return null;

		final Retextures tile = new Retextures().reset(level, view, pos.immutable());
		boolean any = tile.add(primary, true);
		for (Embed part : parts) any |= tile.add(part.state(), part.offset().equals(Vec3.ZERO));
		if (encased != null) {
			any |= tile.add(encased.state(), false);
			for (Embed part : encased.parts()) any |= tile.add(part.state(), false);
		}

		return any ? tile : null;
	}

	private static boolean anyRetextures(BlockState primary, List<Embed> parts, @Nullable EncasedTile encased) {
		if (retextures(primary)) return true;
		for (Embed part : parts) if (retextures(part.state())) return true;
		if (encased == null) return false;
		if (retextures(encased.state())) return true;
		for (Embed part : encased.parts()) if (retextures(part.state())) return true;
		return false;
	}

	public @Nullable Member member(BlockState state) {
		if (this.evaluated == null) return null;
		final int index = this.evaluated.indexOf(state);
		return index < 0 ? null : this.members.get(index);
	}

	/**
	 * @return null when the quad keeps its texture, one cut without a rect when one entry takes all of it, or the pieces
	 */
	public @Nullable static List<Cut> plan(Choice[] choices, TextureAtlasSprite sprite, Direction face, Corners corners) {
		boolean geometry = false;
		for (Choice choice : choices) geometry |= choice.area() != null || choice.texture().shaped();
		if (!geometry) {
			for (Choice choice : choices) {
				if (choice.texture().replaces(sprite)) return List.of(new Cut(null, choice));
			}
			return null;
		}

		final float[] x = new float[4];
		final float[] y = new float[4];
		final float[] z = new float[4];
		final float[] bounds = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (int i = 0; i < 4; i++) {
			x[i] = corners.x(i);
			y[i] = corners.y(i);
			z[i] = corners.z(i);
			bounds[0] = Math.min(bounds[0], x[i]);
			bounds[1] = Math.min(bounds[1], y[i]);
			bounds[2] = Math.min(bounds[2], z[i]);
			bounds[3] = Math.max(bounds[3], x[i]);
			bounds[4] = Math.max(bounds[4], y[i]);
			bounds[5] = Math.max(bounds[5], z[i]);
		}

		Choice[] candidates = null;
		int count = 0;
		for (Choice choice : choices) {
			if (!choice.texture().replaces(sprite) || !choice.texture().fits(face, bounds[4])) continue;

			if (count == 0 && choice.area() == null) return List.of(new Cut(null, choice));
			if (candidates == null) candidates = new Choice[choices.length];
			candidates[count++] = choice;
			if (choice.area() == null) break;
		}

		if (count == 0) return null;

		final float[][][] reach = new float[count][][];
		for (int c = 0; c < count; c++) {
			final Area area = candidates[c].area();
			if (area == null) continue;

			reach[c] = new float[area.edges.length][];
			for (int e = 0; e < area.edges.length; e++) reach[c][e] = area.edges[e].reach(face, bounds);
		}

		if (!tileable(face, bounds) || !Drapes.rectangular(face, x, y, z, bounds)) {
			final float[] center = {(bounds[0] + bounds[3]) * 0.5F, (bounds[1] + bounds[4]) * 0.5F, (bounds[2] + bounds[5]) * 0.5F};
			final Choice whole = first(candidates, count, reach, center);
			return whole == null ? null : List.of(new Cut(null, whole));
		}

		final int[] axes = CasingClip.planeAxes(face);
		final FloatArrayList stopsA = new FloatArrayList(8);
		final FloatArrayList stopsB = new FloatArrayList(8);
		stopsA.add(bounds[axes[0]]);
		stopsA.add(bounds[3 + axes[0]]);
		stopsB.add(bounds[axes[1]]);
		stopsB.add(bounds[3 + axes[1]]);
		boolean tiled = false;
		for (int c = 0; c < count; c++) {
			tiled |= candidates[c].tiled();
			if (reach[c] == null) continue;

			final Edge[] edges = candidates[c].area().edges;
			for (int e = 0; e < edges.length; e++) {
				final FloatArrayList stops = edges[e].axis() == axes[0] ? stopsA : stopsB;
				for (float stop : reach[c][e]) stops.add(stop);
			}
		}

		if (tiled) {
			stopsA.add(0.5F);
			stopsB.add(0.5F);
		}
		final float[] gridA = stops(stopsA, bounds[axes[0]], bounds[3 + axes[0]]);
		final float[] gridB = stops(stopsB, bounds[axes[1]], bounds[3 + axes[1]]);

		final List<Cut> cuts = new ArrayList<>((gridA.length - 1) * (gridB.length - 1));
		final float[] center = new float[3];
		boolean uniform = true;
		for (int i = 0; i + 1 < gridA.length; i++) {
			for (int j = 0; j + 1 < gridB.length; j++) {
				final float[] rect = bounds.clone();
				rect[axes[0]] = gridA[i];
				rect[3 + axes[0]] = gridA[i + 1];
				rect[axes[1]] = gridB[j];
				rect[3 + axes[1]] = gridB[j + 1];
				for (int axis = 0; axis < 3; axis++) center[axis] = (rect[axis] + rect[3 + axis]) * 0.5F;
				final Choice choice = first(candidates, count, reach, center);
				if (!cuts.isEmpty() && cuts.getFirst().choice() != choice) uniform = false;
				cuts.add(new Cut(rect, choice));
			}
		}
		if (uniform) {
			final Choice choice = cuts.getFirst().choice();
			return choice == null ? null : List.of(new Cut(null, choice));
		}

		return cuts;
	}

	private static @Nullable Choice first(Choice[] candidates, int count, float[][][] reach, float[] point) {
		for (int c = 0; c < count; c++) {
			final Area area = candidates[c].area();
			if (area == null || area.holds(reach[c], point)) return candidates[c];
		}
		return null;
	}

	private static float[] stops(FloatArrayList values, float min, float max) {
		final float[] sorted = values.elements();
		final int size = values.size();
		Arrays.sort(sorted, 0, size);
		int kept = 0;
		for (int i = 0; i < size; i++) {
			final float value = sorted[i];
			if (value < min - EDGE || value > max + EDGE) continue;
			final float clamped = Math.clamp(value, min, max);
			if (kept == 0 || clamped - sorted[kept - 1] > EDGE) sorted[kept++] = clamped;
		}
		if (sorted[kept - 1] < max) sorted[kept - 1] = max;
		return Arrays.copyOf(sorted, kept);
	}

	public static ChunkSectionLayer layer(ChunkSectionLayer under, ChunkSectionLayer needed) {
		return order(needed) > order(under) ? needed : under;
	}

	/**
	 * @return how onReachesTooFar along the face's texture a point is, from its left edge
	 */
	public static float s(Direction face, float x, float y, float z) {
		return switch (face) {
			case NORTH -> 1F - x;
			case WEST -> z;
			case EAST -> 1F - z;
			default -> x;
		};
	}

	/**
	 * @return how onReachesTooFar up the face's texture a point is, from its bottom edge
	 */
	public static float t(Direction face, float x, float y, float z) {
		return switch (face) {
			case UP -> 1F - z;
			case DOWN -> z;
			default -> y;
		};
	}

	/**
	 * @return the quarter of the face a point is in: bit 1 for the right half, bit 2 for the top half
	 */
	public static int quarter(Direction face, float x, float y, float z) {
		return (s(face, x, y, z) >= 0.5F ? 1 : 0) | (t(face, x, y, z) >= 0.5F ? 2 : 0);
	}

	public static boolean tileable(Direction face, float[] bounds) {
		final int normal = face.getAxis().ordinal();
		if (bounds[3 + normal] - bounds[normal] > EDGE) return false;
		for (int i = 0; i < 6; i++) {
			if (bounds[i] < -EDGE || bounds[i] > 1F + EDGE) return false;
		}
		return true;
	}

	public static List<float[]> quarters(Direction face, float[] bounds) {
		final int[] axes = CasingClip.planeAxes(face);
		final float[][] first = halves(bounds[axes[0]], bounds[3 + axes[0]]);
		final float[][] second = halves(bounds[axes[1]], bounds[3 + axes[1]]);
		final List<float[]> rects = new ArrayList<>(first.length * second.length);
		for (float[] a : first) {
			for (float[] b : second) {
				final float[] rect = bounds.clone();
				rect[axes[0]] = a[0];
				rect[3 + axes[0]] = a[1];
				rect[axes[1]] = b[0];
				rect[3 + axes[1]] = b[1];
				rects.add(rect);
			}
		}
		return rects;
	}

	private static float[][] halves(float min, float max) {
		if (min < 0.5F - EDGE && max > 0.5F + EDGE) return new float[][]{{min, 0.5F}, {0.5F, max}};
		return new float[][]{{min, max}};
	}

	private static int order(ChunkSectionLayer layer) {
		return layer == ChunkSectionLayer.TRANSLUCENT ? 2 : layer == ChunkSectionLayer.CUTOUT ? 1 : 0;
	}

	private static int tile(boolean horizontal, boolean vertical, boolean corner) {
		if (horizontal && vertical) return corner ? BlockOverlays.Retexture.JOINED : BlockOverlays.Retexture.CORNERS;
		if (horizontal) return BlockOverlays.Retexture.HORIZONTAL;
		return vertical ? BlockOverlays.Retexture.VERTICAL : BlockOverlays.Retexture.ALONE;
	}

	private boolean add(BlockState state, boolean culled) {
		if (this.evaluated == null) {
			this.evaluated = new ArrayList<>(2);
			this.members = new ArrayList<>(2);
			this.culled = new ArrayList<>(2);
		}
		final int index = this.evaluated.indexOf(state);
		if (index >= 0 && (culled || !this.culled.get(index))) return this.members.get(index) != null;

		final BlockOverlays.Overlay overlay = BlockOverlays.overlay(state);
		final Member member = overlay == null || !overlay.retextures() ? null : this.evaluate(state, overlay, culled ? -1 : EVERY_FACE);
		if (index >= 0) {
			this.members.set(index, member);
			this.culled.set(index, false);
		} else {
			this.evaluated.add(state);
			this.members.add(member);
			this.culled.add(culled);
		}
		return member != null;
	}

	private @Nullable Member evaluateOnce(BlockState state, BlockOverlays.Overlay overlay, int known) {
		try {
			return this.evaluate(state, overlay, known);
		} finally {
			this.level = null;
			this.view = null;
			this.pos = null;
		}
	}

	private @Nullable Member evaluate(BlockState state, BlockOverlays.Overlay overlay, int known) {
		Arrays.fill(this.contacted, false);
		this.ownState = null;
		final int handled = overlay.textureFaces();
		int inner = known;
		Choice[][] faces = null;
		for (Direction face : DIRECTIONS) {
			final int bit = 1 << face.ordinal();
			if ((handled & bit) == 0) continue;

			final Choice[] choices = this.choices(state, overlay, face);
			if (choices == null) continue;

			if (inner == -1) inner = ModelFaces.of(state).inner();
			if ((inner & bit) == 0 && !Block.shouldRenderFace(state, this.state(face.getStepX(), face.getStepY(), face.getStepZ()), face)) continue;

			if (faces == null) faces = new Choice[DIRECTIONS.length][];
			faces[face.ordinal()] = this.tiled(choices, overlay, face);
		}

		return faces == null ? null : new Member(faces);
	}

	private Choice[] tiled(Choice[] choices, BlockOverlays.Overlay overlay, Direction face) {
		Choice[] tiled = choices;
		for (int i = 0; i < choices.length; i++) {
			final Choice choice = choices[i];
			if (!choice.texture().tiled()) continue;

			if (tiled == choices) tiled = choices.clone();
			tiled[i] = new Choice(choice.texture(), this.quarters(overlay, face), choice.area());
		}
		return tiled;
	}

	private Choice @Nullable [] choices(BlockState state, BlockOverlays.Overlay overlay, Direction face) {
		Choice[] found = null;
		for (BlockOverlays.Retexture texture : overlay.candidates(state)[face.ordinal()]) {
			final Area area = this.area(texture, overlay, state, face);
			if (area == Area.NOWHERE) continue;

			final boolean everywhere = area == Area.EVERYWHERE;
			final Choice choice = everywhere ? texture.plain()[0] : new Choice(texture, null, area);
			if (found == null) {
				found = everywhere ? texture.plain() : new Choice[]{choice};
			} else {
				found = Arrays.copyOf(found, found.length + 1);
				found[found.length - 1] = choice;
			}
			if (everywhere && !texture.filters() && !texture.shaped()) break;
		}

		return found;
	}

	private Area area(BlockOverlays.Retexture texture, BlockOverlays.Overlay overlay, BlockState state, Direction face) {
		final BlockOverlays.Retexture.Test[] tests = texture.tests();
		final int[] offsets = texture.offsets(face);
		final int depth = face.getAxis().ordinal();
		final boolean full = state.isCollisionShapeFullBlock(this.level, this.pos);
		float[] own = null;
		List<Edge> edges = null;
		for (int i = 0; i < tests.length; i++) {
			final int dx = offsets[i * 3];
			final int dy = offsets[i * 3 + 1];
			final int dz = offsets[i * 3 + 2];
			final BlockOverlays.Retexture.Test test = tests[i];
			final int expect = test.expect();
			if (expect != BlockOverlays.Retexture.CONNECTED && expect != BlockOverlays.Retexture.OPEN) {
				if (!this.holds(test.blocks(), dx, dy, dz)) return Area.NOWHERE;
				continue;
			}

			final boolean want = expect == BlockOverlays.Retexture.CONNECTED;
			final Direction across = Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1 ? Direction.getNearest(dx, dy, dz, null) : null;
			if (across == null || across.getAxis() == face.getAxis()) {
				if (this.covers(overlay, state, across, dx, dy, dz) != want) return Area.NOWHERE;
				continue;
			}

			final float[] contact = this.contact(overlay, across, depth, dx, dy, dz);
			if (full) {
				if (contact == null) {
					if (want) return Area.NOWHERE;
					continue;
				} else if (contact == FULL) {
					if (!want) return Area.NOWHERE;
					continue;
				}
			} else if (own == null) {
				own = this.own(overlay, state);
			}
			if (edges == null) edges = new ArrayList<>(2);
			edges.add(new Edge(3 - depth - across.getAxis().ordinal(), across, want, contact == null ? NONE : contact, full ? NONE : own));
		}

		return edges == null ? Area.EVERYWHERE : new Area(edges.toArray(Edge[]::new));
	}

	private float[] own(BlockOverlays.Overlay overlay, BlockState state) {
		if (this.ownState == state) return this.ownBoxes;
		float[] own = ShapeBoxes.of(state.getShape(this.level, this.pos));
		final BlockState primary = this.state(0, 0, 0);
		if (primary != state && overlay.joins(primary)) own = joined(own, ShapeBoxes.of(primary.getShape(this.level, this.pos)), Vec3.ZERO);
		if (this.view != null) {
			for (Embed part : this.view.frozenLib$getParts(this.pos)) {
				if (part.state() == state || !overlay.joins(part.state())) continue;

				own = joined(own, ShapeBoxes.of(part.state().getShape(this.level, this.pos)), part.offset());
			}
		}
		this.ownState = state;
		this.ownBoxes = own;
		return own;
	}

	private static float[] joined(float[] boxes, float[] more, Vec3 offset) {
		final float[] joined = Arrays.copyOf(boxes, boxes.length + more.length);
		for (int i = 0; i < more.length; i++) joined[boxes.length + i] = more[i] + (float) (i % 3 == 0 ? offset.x : i % 3 == 1 ? offset.y : offset.z);
		return joined;
	}

	/**
	 * @return where the connected block at the offset touches this tile, as {along the edge from, to, across the face from, to}
	 * for each of its boxes, {@link #FULL} for the whole side, or null when nothing connected touches it
	 */
	private float @Nullable [] contact(BlockOverlays.Overlay overlay, Direction across, int depth, int dx, int dy, int dz) {
		final int key = ((dx + 1) * 9 + (dy + 1) * 3 + dz + 1) * 3 + depth;
		if (this.contacted[key]) return this.contacts[key];

		final float[] contact = this.touching(overlay, across, depth, dx, dy, dz);
		this.contacted[key] = true;
		this.contacts[key] = contact;
		return contact;
	}

	private float @Nullable [] touching(BlockOverlays.Overlay overlay, Direction across, int depth, int dx, int dy, int dz) {
		final BlockState neighbor = this.state(dx, dy, dz);
		if (!overlay.joins(neighbor)) return this.joinsPart(overlay, dx, dy, dz) ? FULL : null;
		final VoxelShape shape = neighbor.getShape(this.level, this.cursor.setWithOffset(this.pos, dx, dy, dz));
		if (shape == Shapes.block()) return FULL;

		final Direction.Axis axis = across.getAxis();
		final Direction.Axis along = AXES[3 - depth - axis.ordinal()];
		final Direction.Axis inward = AXES[depth];
		final boolean positive = across.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		final float[] flat = ShapeBoxes.of(shape);
		final int a = axis.ordinal();
		final int l = along.ordinal();
		final int w = inward.ordinal();
		float[] boxes = null;
		for (int i = 0; i + 5 < flat.length; i += 6) {
			if (positive ? flat[i + a] > EDGE : flat[i + 3 + a] < 1F - EDGE) continue;

			final float[] touching = {flat[i + l], flat[i + 3 + l], flat[i + w], flat[i + 3 + w]};
			if (boxes == null) {
				boxes = touching;
			} else {
				boxes = Arrays.copyOf(boxes, boxes.length + 4);
				System.arraycopy(touching, 0, boxes, boxes.length - 4, 4);
			}
		}
		return boxes;
	}

	private int[] quarters(BlockOverlays.Overlay overlay, Direction face) {
		final boolean left = this.showing(overlay, face, -1, 0);
		final boolean right = this.showing(overlay, face, 1, 0);
		final boolean below = this.showing(overlay, face, 0, -1);
		final boolean above = this.showing(overlay, face, 0, 1);
		return new int[]{
			tile(left, below, left && below && this.showing(overlay, face, -1, -1)),
			tile(right, below, right && below && this.showing(overlay, face, 1, -1)),
			tile(left, above, left && above && this.showing(overlay, face, -1, 1)),
			tile(right, above, right && above && this.showing(overlay, face, 1, 1))
		};
	}

	private boolean showing(BlockOverlays.Overlay overlay, Direction face, int right, int up) {
		final int[] alongRight = BlockOverlays.right(face);
		final int[] alongUp = BlockOverlays.up(face);
		final int dx = alongRight[0] * right + alongUp[0] * up;
		final int dy = alongRight[1] * right + alongUp[1] * up;
		final int dz = alongRight[2] * right + alongUp[2] * up;
		if (!this.joins(overlay, dx, dy, dz)) return false;
		return Block.shouldRenderFace(this.state(dx, dy, dz), this.state(dx + face.getStepX(), dy + face.getStepY(), dz + face.getStepZ()), face);
	}

	private BlockState state(int dx, int dy, int dz) {
		final int index = (dx + 1) * 9 + (dy + 1) * 3 + dz + 1;
		BlockState state = this.states[index];
		if (state == null) {
			state = this.level.getBlockState(this.cursor.setWithOffset(this.pos, dx, dy, dz));
			this.states[index] = state;
		}
		return state;
	}

	private boolean covers(BlockOverlays.Overlay overlay, BlockState state, @Nullable Direction across, int dx, int dy, int dz) {
		if (across == null) return this.joins(overlay, dx, dy, dz);

		final BlockState neighbor = this.state(dx, dy, dz);
		if (overlay.joins(neighbor)) return !Block.shouldRenderFace(state, neighbor, across);

		return this.joinsPart(overlay, dx, dy, dz);
	}

	private boolean joins(BlockOverlays.Overlay overlay, int dx, int dy, int dz) {
		return overlay.joins(this.state(dx, dy, dz)) || this.joinsPart(overlay, dx, dy, dz);
	}

	private boolean joinsPart(BlockOverlays.Overlay overlay, int dx, int dy, int dz) {
		if (this.view == null) return false;

		for (Embed part : this.view.frozenLib$getParts(this.cursor.setWithOffset(this.pos, dx, dy, dz))) {
			if (overlay.joins(part.state())) return true;
		}

		return false;
	}

	private boolean holds(BlockOverlays.BlockSet blocks, int dx, int dy, int dz) {
		if (blocks.contains(this.state(dx, dy, dz).getBlock())) return true;
		if (this.view == null) return false;

		for (Embed part : this.view.frozenLib$getParts(this.cursor.setWithOffset(this.pos, dx, dy, dz))) {
			if (blocks.contains(part.state().getBlock())) return true;
		}

		return false;
	}

	public interface Corners {
		float x(int corner);

		float y(int corner);

		float z(int corner);
	}

	/**
	 * A piece of a quad and the entry that retextures it.
	 *
	 * @param rect the piece, as {minX, minY, minZ, maxX, maxY, maxZ}, or null for the whole quad
	 * @param choice the entry, or null when the piece keeps its texture
	 */
	public record Cut(float @Nullable [] rect, @Nullable Choice choice) {}

	/**
	 * @param quarters the tile each quarter of the face takes, by {@link #quarter}, or null for a plain texture
	 * @param area where on the face the entry holds, or null for everywhere
	 */
	public record Choice(BlockOverlays.Retexture texture, int @Nullable [] quarters, @Nullable Area area) {
		public Choice(BlockOverlays.Retexture texture, int @Nullable [] quarters) {
			this(texture, quarters, null);
		}

		public boolean tiled() {
			return this.quarters != null;
		}

		public int tile(int quarter) {
			return this.quarters == null ? 0 : this.quarters[quarter];
		}
	}

	public static final class Member {
		private final Choice[][] faces;

		private Member(Choice[][] faces) {
			this.faces = faces;
		}

		public Choice @Nullable [] choices(Direction face) {
			return this.faces[face.ordinal()];
		}

		/**
		 * @return the quad with its new texture, cut into quarters for tiles and where entries hold on part of it, or null when it keeps its texture
		 */
		public @Nullable List<BakedQuad> apply(BakedQuad quad) {
			final Choice[] choices = this.faces[quad.direction().ordinal()];
			if (choices == null) return null;

			final TextureAtlasSprite sprite = quad.materialInfo().sprite();
			final TextureAtlasSprite base = CellRendering.overlays() ? CellRendering.baseOf(sprite) : null;
			final List<Cut> cuts = plan(choices, base == null ? sprite : base, quad.direction(), new BakedCorners(quad));
			if (cuts == null) return null;

			if (cuts.getFirst().rect() == null) {
				final Choice choice = cuts.getFirst().choice();
				final List<BakedQuad> drawn = new ArrayList<>(2);
				if (!choice.tiled()) {
					add(drawn, quad, sprite, base, choice, choice.texture().sprite(0), 0);
					return drawn;
				}

				final List<BakedQuad> quarters = split(quad);
				if (quarters == null) return null;

				for (BakedQuad quarter : quarters) {
					final int tile = choice.tile(quarter(quad.direction(), quarter));
					add(drawn, quarter, sprite, base, choice, choice.texture().sprite(tile), tile);
				}
				return drawn;
			}

			final List<float[]> rects = new ArrayList<>(cuts.size());
			for (Cut cut : cuts) rects.add(cut.rect());
			final List<BakedQuad> pieces = CasingClip.split(quad, rects);
			if (pieces.size() != cuts.size()) return null;

			final List<BakedQuad> drawn = new ArrayList<>(pieces.size() + 1);
			for (int i = 0; i < pieces.size(); i++) {
				final Choice choice = cuts.get(i).choice();
				final BakedQuad piece = pieces.get(i);
				if (choice == null) {
					drawn.add(piece);
					continue;
				}
				final int tile = choice.tiled() ? choice.tile(quarter(quad.direction(), piece)) : 0;
				add(drawn, piece, sprite, base, choice, choice.texture().sprite(tile), tile);
			}

			return drawn;
		}

		private static void add(
			List<BakedQuad> drawn,
			BakedQuad piece,
			TextureAtlasSprite sprite,
			@Nullable TextureAtlasSprite base,
			Choice choice,
			TextureAtlasSprite to,
			int tile
		) {
			final ChunkSectionLayer layer = choice.texture().layer(tile);
			if (base != null) {
				final TextureAtlasSprite overlay = CellRendering.overlayOf(to);
				if (overlay != null) drawn.add(overlay(textured(piece, sprite, overlay, choice, layer), overlay));
				return;
			}

			final BakedQuad textured = textured(piece, sprite, to, choice, layer);
			drawn.add(textured);
			if (to == sprite || !CellRendering.overlays() || CellRendering.overlayOf(sprite) != null) return;

			final TextureAtlasSprite overlay = CellRendering.overlayOf(to);
			if (overlay != null) drawn.add(overlay(textured(textured, to, overlay, choice, layer), overlay));
		}

		private static BakedQuad textured(BakedQuad quad, TextureAtlasSprite from, TextureAtlasSprite to, Choice choice, ChunkSectionLayer layer) {
			if (to == from && !choice.tiled()) return quad;

			final BakedQuad.MaterialInfo info = quad.materialInfo();
			final long[] uvs = new long[4];
			if (choice.tiled()) {
				final Direction face = quad.direction();
				for (int i = 0; i < 4; i++) {
					final Vector3fc position = quad.position(i);
					uvs[i] = UVPair.pack(to.getU(s(face, position.x(), position.y(), position.z())), to.getV(1F - t(face, position.x(), position.y(), position.z())));
				}
			} else {
				uvs[0] = remap(from, to, quad.packedUV0());
				uvs[1] = remap(from, to, quad.packedUV1());
				uvs[2] = remap(from, to, quad.packedUV2());
				uvs[3] = remap(from, to, quad.packedUV3());
			}

			return new BakedQuad(
				quad.position0(),
				quad.position1(),
				quad.position2(),
				quad.position3(),
				uvs[0],
				uvs[1],
				uvs[2],
				uvs[3],
				quad.direction(),
				new BakedQuad.MaterialInfo(
					to,
					layer(info.layer(), layer),
					info.itemRenderType(),
					info.itemGlintRenderType(),
					info.itemGlintSpecialRenderType(),
					info.tintIndex(),
					info.shadeDirectionOverride(),
					info.lightEmission()
				)
			);
		}

		private static BakedQuad overlay(BakedQuad quad, TextureAtlasSprite overlay) {
			final BakedQuad.MaterialInfo info = quad.materialInfo();
			final BakedQuad.MaterialInfo baked = CellRendering.material(
				new BakedQuad.MaterialInfo(
					overlay,
					info.layer(),
					info.itemRenderType(),
					info.itemGlintRenderType(),
					info.itemGlintSpecialRenderType(),
					info.tintIndex(),
					info.shadeDirectionOverride(),
					info.lightEmission()
				)
			);

			return new BakedQuad(
				quad.position0(),
				quad.position1(),
				quad.position2(),
				quad.position3(),
				quad.packedUV0(),
				quad.packedUV1(),
				quad.packedUV2(),
				quad.packedUV3(),
				quad.direction(),
				baked
			);
		}

		private static long remap(TextureAtlasSprite from, TextureAtlasSprite to, long packed) {
			return UVPair.pack(StillSprites.u(from, to, UVPair.unpackU(packed)), StillSprites.v(from, to, UVPair.unpackV(packed)));
		}

		private static int quarter(Direction face, BakedQuad piece) {
			float centerX = 0F;
			float centerY = 0F;
			float centerZ = 0F;
			for (int i = 0; i < 4; i++) {
				final Vector3fc position = piece.position(i);
				centerX += position.x() / 4F;
				centerY += position.y() / 4F;
				centerZ += position.z() / 4F;
			}
			return Retextures.quarter(face, centerX, centerY, centerZ);
		}

		private static @Nullable List<BakedQuad> split(BakedQuad quad) {
			final Direction face = quad.direction();
			final float[] x = new float[4];
			final float[] y = new float[4];
			final float[] z = new float[4];
			final float[] bounds = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
			for (int i = 0; i < 4; i++) {
				final Vector3fc position = quad.position(i);
				x[i] = position.x();
				y[i] = position.y();
				z[i] = position.z();
				bounds[0] = Math.min(bounds[0], x[i]);
				bounds[1] = Math.min(bounds[1], y[i]);
				bounds[2] = Math.min(bounds[2], z[i]);
				bounds[3] = Math.max(bounds[3], x[i]);
				bounds[4] = Math.max(bounds[4], y[i]);
				bounds[5] = Math.max(bounds[5], z[i]);
			}

			if (!tileable(face, bounds) || !Drapes.rectangular(face, x, y, z, bounds)) return null;

			final List<float[]> rects = Retextures.quarters(face, bounds);
			return rects.size() == 1 ? List.of(quad) : CasingClip.split(quad, rects);
		}

		private record BakedCorners(BakedQuad quad) implements Corners {
			@Override
			public float x(int corner) {
				return this.quad.position(corner).x();
			}

			@Override
			public float y(int corner) {
				return this.quad.position(corner).y();
			}

			@Override
			public float z(int corner) {
				return this.quad.position(corner).z();
			}
		}
	}

	public static final class Area {
		private static final Area EVERYWHERE = new Area(new Edge[0]);
		private static final Area NOWHERE = new Area(new Edge[0]);
		private final Edge[] edges;

		private Area(Edge[] edges) {
			this.edges = edges;
		}

		private boolean holds(float[][] reach, float[] point) {
			for (int e = 0; e < this.edges.length; e++) {
				final float at = point[this.edges[e].axis()];
				boolean inside = false;
				for (int i = 0; i + 1 < reach[e].length; i += 2) {
					if (at > reach[e][i] && at < reach[e][i + 1]) {
						inside = true;
						break;
					}
				}
				if (inside != this.edges[e].want()) return false;
			}

			return true;
		}
	}

	/**
	 * A test on the neighbor beside a face.
	 *
	 * @param axis the axis the face's edge on that side runs along
	 * @param want whether the neighbor must be connected rather than open
	 * @param boxes where the neighbor touches the tile, as {along from, to, across from, to} per box
	 * @param own the boxes of the block and what connects to it in the tile
	 */
	private record Edge(int axis, Direction across, boolean want, float[] boxes, float[] own) {
		private float[] reach(Direction face, float[] bounds) {
			final int toward = this.across.getAxis().ordinal();
			final boolean positive = this.across.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			final int depth = face.getAxis().ordinal();
			final float behind = bounds[depth] - face.getAxisDirection().getStep() * DEPTH;
			if (positive ? bounds[3 + toward] < 1F - EDGE : bounds[toward] > EDGE) return this.inside(bounds, toward, positive, depth, behind);

			float[] stretches = NONE;
			for (int i = 0; i + 3 < this.boxes.length; i += 4) {
				if (behind < this.boxes[i + 2] - EDGE || behind > this.boxes[i + 3] + EDGE) continue;

				final float from = Math.max(this.boxes[i], bounds[this.axis]);
				final float to = Math.min(this.boxes[i + 1], bounds[3 + this.axis]);
				if (to - from <= EDGE) continue;

				stretches = Arrays.copyOf(stretches, stretches.length + 2);
				stretches[stretches.length - 2] = from;
				stretches[stretches.length - 1] = to;
			}
			return stretches;
		}

		private float[] inside(float[] bounds, int toward, boolean positive, int depth, float behind) {
			final float past = positive ? bounds[3 + toward] + DEPTH : bounds[toward] - DEPTH;
			float[] stretches = NONE;
			for (int i = 0; i + 5 < this.own.length; i += 6) {
				if (past < this.own[i + toward] || past > this.own[i + 3 + toward]) continue;
				if (behind < this.own[i + depth] || behind > this.own[i + 3 + depth]) continue;

				final float from = Math.max(this.own[i + this.axis], bounds[this.axis]);
				final float to = Math.min(this.own[i + 3 + this.axis], bounds[3 + this.axis]);
				if (to - from <= EDGE) continue;

				stretches = Arrays.copyOf(stretches, stretches.length + 2);
				stretches[stretches.length - 2] = from;
				stretches[stretches.length - 1] = to;
			}
			return stretches;
		}
	}
}
