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
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.fluid.FluidSides;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Renders the fluid of each side of a divided tile by running vanilla's fluid renderer once per side, cut to the side's floor plan.
 */
@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class DividedFluidRendering {
	private static final int GRID = FluidSides.GRID;
	private static final BitSet ALL_CELLS = all();
	private static final EmbedThreadLocal<Side> CURRENT = EmbedThreadLocal.create();
	private static final EmbedThreadLocal<Drawing> DRAWING = EmbedThreadLocal.create();
	private static final EmbedThreadLocal<Corner> CORNER = EmbedThreadLocal.create();
	private static final EmbedThreadLocal<Boolean> INNER = EmbedThreadLocal.withInitial(() -> false);
	private static final AtomicInteger OPEN = new AtomicInteger();
	private static final float INSET = 0.001F;
	private static final int[] CORNER_X = {-1, -1, 1, 1};
	private static final int[] CORNER_Z = {-1, 1, 1, -1};

	public static void beginTile(BlockAndTintGetter level, BlockPos pos, CellPartRenderView view, FluidState fluid) {
		DRAWING.set(new Drawing(level, pos.immutable(), view, fluid));
		OPEN.incrementAndGet();
	}

	public static void endTile() {
		OPEN.decrementAndGet();
		DRAWING.remove();
	}

	public static Side beginSide(BlockPos pos, int index, FluidSides.Sides geometry, FluidState[] sides, CellPartRenderView view) {
		final Side side = new Side(pos.immutable(), index, geometry, sides, view, new float[]{Float.NaN, Float.NaN, Float.NaN, Float.NaN}, new float[]{0F});
		CURRENT.set(side);
		OPEN.incrementAndGet();
		return side;
	}

	public static void endSide() {
		OPEN.decrementAndGet();
		CURRENT.remove();
	}

	public static boolean needsInnerPass(BlockState state, FluidSides.Sides geometry, int side) {
		return !state.canOcclude() && !innerEdges(geometry, side).isEmpty();
	}

	/**
	 * Starts the second pass, which draws the side's faces against the dividing block.
	 */
	public static void beginInner() {
		INNER.set(true);
		OPEN.incrementAndGet();
	}

	public static void endInner() {
		OPEN.decrementAndGet();
		INNER.set(false);
	}

	public static boolean inner(BlockPos pos) {
		if (OPEN.getPlain() == 0 || !INNER.get()) return false;
		final Side side = CURRENT.get();
		return side != null && side.pos().equals(pos);
	}

	public static boolean hidden(BlockPos queried) {
		if (OPEN.getPlain() == 0 || !INNER.get()) return false;
		final Side side = CURRENT.get();
		return side != null && !queried.equals(side.pos());
	}

	/**
	 * Turns a side face into the side's faces against the dividing block facing the same way.
	 *
	 * @param face the face's four vertices as x, y, z, u, v each, in the tile
	 * @return the faces in the same layout; none for a top or bottom face
	 */
	public static List<float[]> innerFaces(BlockPos pos, float[] face) {
		final Side side = CURRENT.get();
		if (side == null || !side.pos().equals(pos)) return List.of();

		float minX = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float minY = Float.MAX_VALUE;
		float minZ = Float.MAX_VALUE;
		float maxZ = -Float.MAX_VALUE;
		for (int i = 0; i < 4; i++) {
			minX = Math.min(minX, face[i * 5]);
			maxX = Math.max(maxX, face[i * 5]);
			minY = Math.min(minY, face[i * 5 + 1]);
			minZ = Math.min(minZ, face[i * 5 + 2]);
			maxZ = Math.max(maxZ, face[i * 5 + 2]);
		}
		final Direction facing;
		if (maxZ - minZ < 0.01F && maxX - minX > 0.5F) {
			facing = minZ < 0.5F ? Direction.NORTH : Direction.SOUTH;
		} else if (maxX - minX < 0.01F && maxZ - minZ > 0.5F) {
			facing = minX < 0.5F ? Direction.WEST : Direction.EAST;
		} else {
			return List.of();
		}

		final boolean alongX = facing.getAxis() == Direction.Axis.Z;
		final int alongIndex = alongX ? 0 : 2;
		int low = 0;
		int high = 0;
		int top = -1;
		int bottom = -1;
		for (int i = 1; i < 4; i++) {
			if (face[i * 5 + alongIndex] < face[low * 5 + alongIndex]) low = i;
			if (face[i * 5 + alongIndex] > face[high * 5 + alongIndex]) high = i;
		}
		for (int i = 0; i < 4; i++) {
			if (Math.abs(face[i * 5 + alongIndex] - face[low * 5 + alongIndex]) > 1.0E-4F) continue;
			if (face[i * 5 + 1] > minY + 1.0E-4F) {
				top = i;
			} else {
				bottom = i;
			}
		}
		if (top < 0 || bottom < 0) return List.of();

		final float alongLow = face[low * 5 + alongIndex];
		final float alongHigh = face[high * 5 + alongIndex];
		final float uLow = face[low * 5 + 3];
		final float uHigh = face[high * 5 + 3];
		final float yBottom = face[bottom * 5 + 1];
		final float yTop = face[top * 5 + 1];
		final float vBottom = face[bottom * 5 + 4];
		final float vTop = face[top * 5 + 4];

		final Drawing drawing = DRAWING.get();
		final BitSet below = drawing == null || !drawing.pos.equals(pos) ? null : wetCells(drawing, drawing.pos.below(), side.fluid());
		final List<float[]> faces = new ArrayList<>();
		for (Edge edge : innerEdges(side.geometry(), side.index())) {
			if (edge.facing() != facing) continue;
			final float plane = edge.plane() + (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? -INSET : INSET);
			final int wet = below == null ? 0 : wetAlong(below, facing, edge.plane());
			final FloatArrayList stops = new FloatArrayList(GRID + 1);
			stops.add(edge.from());
			stops.add(edge.to());
			if (below != null) changes(stops, wet, edge.from(), edge.to());
			final float[] cuts = sorted(stops);
			for (int k = 0; k + 1 < cuts.length; k++) {
				final float from = cuts[k];
				final float to = cuts[k + 1];
				final float floor = wetAt(wet, (from + to) * 0.5F) ? 0F : side.floor()[0];
				final float[] inner = new float[20];
				for (int i = 0; i < 4; i++) {
					final boolean highEnd = face[i * 5 + alongIndex] > (alongLow + alongHigh) * 0.5F;
					final float along = highEnd ? to : from;
					final float x = alongX ? along : plane;
					final float z = alongX ? plane : along;
					final float y = face[i * 5 + 1] > minY + 1.0E-4F ? surfaceOf(side, x, z) : floor;
					inner[i * 5] = x;
					inner[i * 5 + 1] = y;
					inner[i * 5 + 2] = z;
					inner[i * 5 + 3] = uLow + (uHigh - uLow) * (along - alongLow) / (alongHigh - alongLow);
					inner[i * 5 + 4] = vBottom + (vTop - vBottom) * (y - yBottom) / (yTop - yBottom);
				}
				faces.add(inner);
			}
		}
		return faces;
	}

	public static FluidState facing(BlockAndTintGetter level, BlockPos queried, FluidState fluid) {
		return facing(level, queried, fluid, true);
	}

	public static FluidState heightFacing(BlockAndTintGetter level, BlockPos queried, FluidState fluid) {
		return facing(level, queried, fluid, false);
	}

	private static FluidState facing(BlockAndTintGetter level, BlockPos queried, FluidState fluid, boolean faces) {
		if (OPEN.getPlain() == 0) return fluid;
		if (hidden(queried)) return LoggedFluidStorage.getEmptyState();
		final Side side = CURRENT.get();
		final Drawing drawing = DRAWING.get();
		final BlockPos drawn = side != null ? side.pos() : drawing != null ? drawing.pos : null;
		if (drawn == null) return fluid;
		if (side != null && queried.equals(side.pos())) return side.fluid();
		if (queried.equals(drawn)) return fluid;

		final CellPartRenderView view = side != null ? side.view() : drawing.view;
		final Corner corner = CORNER.get();
		if (corner != null) {
			final int cornerX = corner.x() - queried.getX();
			final int cornerZ = corner.z() - queried.getZ();
			if ((cornerX == 0 || cornerX == 1) && (cornerZ == 0 || cornerZ == 1)) {
				if (queried.getY() == drawn.getY()) return atCorner(level, view, queried, fluid, cornerX == 1, cornerZ == 1);
				if (queried.getY() == drawn.getY() + 1) return aboveCorner(level, view, queried, fluid, cornerX == 1, cornerZ == 1);
			}
		}

		final Direction toward = direction(drawn, queried);
		if (toward == null) return fluid;
		if (side != null && toward.getAxis().isHorizontal() && side.geometry().contact(side.index(), toward) == 0) return side.fluid();
		final FluidState own = side != null ? side.fluid() : drawing.fluid;
		return seen(level, view, queried, toward, fluid, side, own, faces);
	}

	private static FluidState seen(
		BlockAndTintGetter level, CellPartRenderView view, BlockPos queried, Direction toward, FluidState fluid, @Nullable Side from, FluidState own, boolean faces
	) {
		final FluidState[] sides = view.frozenLib$getFluidSides(queried);
		if (sides == null) return fluid;
		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(queried));
		if (geometry == null || geometry.count() != sides.length) return fluid;

		final Direction back = toward.getOpposite();
		final boolean vertical = toward.getAxis().isVertical();
		final BitSet ownCells = from == null ? ALL_CELLS : from.geometry().cells()[from.index()];
		final int ownEdge = from == null ? FluidSides.FULL_EDGE : from.geometry().contact(from.index(), toward);
		final BitSet wetCells = vertical ? new BitSet(GRID * GRID) : null;
		int wetEdge = 0;
		FluidState strongest = LoggedFluidStorage.getEmptyState();
		boolean same = false;
		boolean other = false;
		for (int i = 0; i < sides.length; i++) {
			final boolean meets = vertical ? geometry.overlaps(i, ownCells) : (geometry.contact(i, back) & ownEdge) != 0;
			if (!meets) continue;

			strongest = DividedFluids.strongest(strongest, sides[i]);
			if (sides[i].is(own.getType())) {
				same = true;
				if (vertical) {
					wetCells.or(geometry.cells()[i]);
				} else {
					wetEdge |= geometry.contact(i, back);
				}
			} else {
				other = true;
			}
		}

		if (!faces || !same) return strongest;

		final boolean dry;
		if (vertical) {
			final BitSet uncovered = (BitSet) ownCells.clone();
			uncovered.andNot(wetCells);
			dry = !uncovered.isEmpty();
		} else {
			dry = (ownEdge & ~wetEdge) != 0;
		}
		return other || dry ? LoggedFluidStorage.getEmptyState() : strongest;
	}

	private static FluidState atCorner(BlockAndTintGetter level, CellPartRenderView view, BlockPos queried, FluidState fluid, boolean east, boolean south) {
		final FluidState[] sides = view.frozenLib$getFluidSides(queried);
		if (sides == null) return fluid;

		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(queried));
		if (geometry == null || geometry.count() != sides.length) return fluid;

		return sides[geometry.corner(east, south)];
	}

	private static FluidState aboveCorner(BlockAndTintGetter level, CellPartRenderView view, BlockPos queried, FluidState fluid, boolean east, boolean south) {
		final FluidState[] sides = view.frozenLib$getFluidSides(queried);
		if (sides == null) return fluid;

		final FluidSides.Sides geometry = FluidSides.of(level.getBlockState(queried));
		if (geometry == null || geometry.count() != sides.length) return fluid;

		final BlockPos below = queried.below();
		final FluidState[] belowSides = view.frozenLib$getFluidSides(below);
		final FluidSides.Sides belowGeometry = belowSides == null ? null : FluidSides.of(level.getBlockState(below));
		final BitSet cells = belowGeometry == null || belowGeometry.count() != belowSides.length
			? ALL_CELLS
			: belowGeometry.cells()[belowGeometry.corner(east, south)];
		FluidState strongest = LoggedFluidStorage.getEmptyState();
		for (int i = 0; i < sides.length; i++) {
			if (geometry.overlaps(i, cells)) strongest = DividedFluids.strongest(strongest, sides[i]);
		}

		return strongest;
	}

	public static boolean sharesCorner(BlockPos pos, int dx, int dz) {
		if (OPEN.getPlain() == 0) return false;

		final Side side = CURRENT.get();
		if (side != null && side.pos().equals(pos)) return true;

		final Drawing drawing = DRAWING.get();
		if (drawing == null || !drawing.pos.equals(pos)) return false;

		final CellPartRenderView view = drawing.view;
		return view.frozenLib$getFluidSides(pos.offset(dx, 0, 0)) != null
			|| view.frozenLib$getFluidSides(pos.offset(0, 0, dz)) != null
			|| view.frozenLib$getFluidSides(pos.offset(dx, 0, dz)) != null;
	}

	public static float corner(BlockPos pos, int dx, int dz, float own, CornerHeight height) {
		final Side side = CURRENT.get();
		if (side == null || !side.pos().equals(pos) || side.holds(dx, dz)) return around(pos, dx, dz, height);

		float sum = 0F;
		int count = 0;
		if (side.holds(-dx, dz)) {
			sum += around(pos, -dx, dz, height);
			count++;
		}
		if (side.holds(dx, -dz)) {
			sum += around(pos, dx, -dz, height);
			count++;
		}
		if (count == 0 && side.holds(-dx, -dz)) {
			sum += around(pos, -dx, -dz, height);
			count++;
		}
		return count == 0 ? own : sum / count;
	}

	private static float around(BlockPos pos, int dx, int dz, CornerHeight height) {
		final Corner outer = CORNER.get();
		CORNER.set(new Corner(pos.getX() + (dx > 0 ? 1 : 0), pos.getZ() + (dz > 0 ? 1 : 0)));
		try {
			return height.height(dx, dz);
		} finally {
			CORNER.set(outer);
		}
	}

	private static BitSet all() {
		final BitSet cells = new BitSet(GRID * GRID);
		cells.set(0, GRID * GRID);
		return cells;
	}

	private static @Nullable Direction direction(BlockPos from, BlockPos to) {
		final int dx = to.getX() - from.getX();
		final int dy = to.getY() - from.getY();
		final int dz = to.getZ() - from.getZ();
		if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) return null;

		if (dx != 0) return dx > 0 ? Direction.EAST : Direction.WEST;
		if (dy != 0) return dy > 0 ? Direction.UP : Direction.DOWN;
		return dz > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	public static boolean cuts(BlockPos pos) {
		if (OPEN.getPlain() == 0) return false;

		final Side side = CURRENT.get();
		if (side != null && side.pos().equals(pos)) return true;

		final Drawing drawing = DRAWING.get();
		return drawing != null && drawing.pos.equals(pos) && drawing.bordersDivided();
	}

	/**
	 * Cuts a vanilla fluid face to the side being drawn and to dry parts of divided neighbors, bending its top edges to meet them.
	 *
	 * @param face the face's four vertices as x, y, z, u, v each, in section coordinates
	 * @return the pieces to draw instead, or null to draw the face whole
	 */
	public static @Nullable List<float[]> clip(BlockPos pos, float[] face) {
		final float ox = pos.getX() & 15;
		final float oy = pos.getY() & 15;
		final float oz = pos.getZ() & 15;
		final float[] x = new float[4];
		final float[] y = new float[4];
		final float[] z = new float[4];
		for (int i = 0; i < 4; i++) {
			x[i] = face[i * 5] - ox;
			y[i] = face[i * 5 + 1] - oy;
			z[i] = face[i * 5 + 2] - oz;
		}
		final List<float[]> weights = weights(pos, x, y, z);
		if (weights == null) return null;
		final List<float[]> pieces = new ArrayList<>(weights.size());
		for (float[] weight : weights) {
			final float[] piece = new float[20];
			for (int vertex = 0; vertex < 4; vertex++) {
				for (int value = 0; value < 5; value++) {
					float sum = 0F;
					for (int from = 0; from < 4; from++) sum += weight[vertex * 4 + from] * face[from * 5 + value];
					piece[vertex * 5 + value] = sum;
				}
				if (!Float.isNaN(weight[16 + vertex])) piece[vertex * 5 + 1] = oy + weight[16 + vertex];
			}
			pieces.add(piece);
		}
		return pieces;
	}

	/**
	 * Like {@link #clip}, but returns each piece as weights: piece vertex {@code j} is the sum of {@code weight[j * 4 + k]} times
	 * original vertex {@code k}, with its height set to {@code weight[16 + j]} when that is a number.
	 *
	 * @return the weights of each piece, or null to draw the face whole
	 */
	public static @Nullable List<float[]> weights(BlockPos pos, float[] x, float[] y, float[] z) {
		if (OPEN.getPlain() == 0) return null;

		final Side current = CURRENT.get();
		final Side side = current != null && current.pos().equals(pos) ? current : null;
		final Drawing tile = DRAWING.get();
		final Drawing drawing = tile != null && tile.pos.equals(pos) ? tile : null;
		if (side == null && (drawing == null || !drawing.bordersDivided())) return null;

		final FluidState own = side != null ? side.fluid() : drawing.fluid;

		float minX = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float minZ = Float.MAX_VALUE;
		float maxZ = -Float.MAX_VALUE;
		boolean top = false;
		for (int i = 0; i < 4; i++) {
			minX = Math.min(minX, x[i]);
			maxX = Math.max(maxX, x[i]);
			minZ = Math.min(minZ, z[i]);
			maxZ = Math.max(maxZ, z[i]);
			if (y[i] > 0.01F) top = true;
		}

		if (maxX - minX > 0.5F && maxZ - minZ > 0.5F) {
			final int[] corner = new int[4];
			for (int i = 0; i < 4; i++) corner[i] = (x[i] > 0.5F ? 1 : 0) | (z[i] > 0.5F ? 2 : 0);
			if (top) capture(side != null ? side.heights() : drawing.heights, corner, y);
			if (!top && side != null) side.floor()[0] = Math.min(Math.min(y[0], y[1]), Math.min(y[2], y[3]));
			final BitSet wet = drawing == null ? null : wetCells(drawing, pos.relative(top ? Direction.UP : Direction.DOWN), own);
			final Surface surface = !top ? null : side != null ? SideSurface.of(side) : conformed(drawing);
			if (side == null && wet == null && surface == null) return null;

			final BitSet region = (BitSet) (side == null ? ALL_CELLS : side.geometry().cells()[side.index()]).clone();
			if (wet != null) region.andNot(wet);
			return grid(region, surface, corner);
		}

		final Direction direction;
		if (maxX - minX < 0.01F) {
			direction = minX < 0.5F ? Direction.WEST : Direction.EAST;
		} else {
			direction = minZ < 0.5F ? Direction.NORTH : Direction.SOUTH;
		}
		int contact = side == null ? FluidSides.FULL_EDGE : side.geometry().contact(side.index(), direction);
		if (drawing != null) contact &= ~wetContact(drawing, pos.relative(direction), direction.getOpposite(), own);
		final Surface surface = side != null ? SideSurface.of(side) : conformed(drawing);
		final FloatArrayList breaks = surface == null ? new FloatArrayList() : surface.breaks(direction.getAxis() == Direction.Axis.Z);
		final float bottom = Math.min(Math.min(y[0], y[1]), Math.min(y[2], y[3]));
		final BitSet below = drawing == null || bottom <= 0F ? null : wetCells(drawing, drawing.pos.below(), own);
		final int wet = below == null ? 0 : wetAlong(below, direction, direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1F : 0F);
		if (wet != 0) changes(breaks, wet, 0F, 1F);
		if (side == null && contact == FluidSides.FULL_EDGE && breaks.isEmpty() && wet == 0) return null;

		return vertical(contact, x, y, z, direction, surface, breaks, wet);
	}

	private static float[] ends(float[] corners, Direction direction) {
		return switch (direction) {
			case NORTH -> new float[]{corners[0], corners[3]};
			case SOUTH -> new float[]{corners[1], corners[2]};
			case WEST -> new float[]{corners[0], corners[1]};
			default -> new float[]{corners[3], corners[2]};
		};
	}

	private static void capture(float[] surface, int[] corner, float[] y) {
		final float[] heights = new float[4];
		for (int i = 0; i < 4; i++) heights[corner[i]] = y[i];
		surface[0] = heights[0];
		surface[1] = heights[2];
		surface[2] = heights[3];
		surface[3] = heights[1];
	}

	private static @Nullable Surface conformed(Drawing drawing) {
		if (drawing.conformedKnown) return drawing.conformed;
		for (float height : drawing.heights) if (Float.isNaN(height)) return null;

		final float[][] edges = new float[4][];
		boolean bent = false;
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			edges[direction.get2DDataValue()] = profile(drawing, direction);
			bent |= edges[direction.get2DDataValue()] != null;
		}
		drawing.conformed = bent ? new Conformed(drawing.heights.clone(), edges) : null;
		drawing.conformedKnown = true;
		return drawing.conformed;
	}

	/**
	 * @return the tile's edge toward a divided neighbor as points {t, height}, or null when the edge is straight
	 */
	private static float @Nullable [] profile(Drawing drawing, Direction direction) {
		final BlockPos neighbor = drawing.pos.relative(direction);
		final FluidState[] sides = drawing.view.frozenLib$getFluidSides(neighbor);
		if (sides == null) return null;

		final FluidSides.Sides geometry = FluidSides.of(drawing.level.getBlockState(neighbor));
		if (geometry == null || geometry.count() != sides.length) return null;

		final Direction back = direction.getOpposite();
		final boolean alongX = back.getAxis() == Direction.Axis.Z;
		final int lowCell = FluidSides.cornerCell(!alongX && back == Direction.EAST, alongX && back == Direction.SOUTH);
		final int highCell = FluidSides.cornerCell(alongX || back == Direction.EAST, alongX ? back == Direction.SOUTH : true);
		final float[] ends = ends(drawing.heights, direction);
		final List<float[]> points = new ArrayList<>();
		points.add(new float[]{0F, ends[0]});
		points.add(new float[]{1F, ends[1]});
		boolean bent = false;
		for (int i = 0; i < sides.length; i++) {
			if (sides[i].isEmpty() || !sides[i].is(drawing.fluid.getType())) continue;

			final boolean low = geometry.covers(i, lowCell);
			final boolean high = geometry.covers(i, highCell);
			if (low == high) continue;

			final float value = low ? ends[0] : ends[1];
			final int contact = geometry.contact(i, back);
			int cell = 0;
			while (cell < GRID) {
				if ((contact & 1 << cell) == 0) {
					cell++;
					continue;
				}

				int to = cell;
				while (to < GRID && (contact & 1 << to) != 0) to++;
				points.add(new float[]{(float) cell / GRID, value});
				points.add(new float[]{(float) to / GRID, value});
				bent = true;
				cell = to;
			}
		}

		if (!bent) return null;
		points.sort((a, b) -> Float.compare(a[0], b[0]));
		final float[] flat = new float[points.size() * 2];
		for (int i = 0; i < points.size(); i++) {
			flat[i * 2] = points.get(i)[0];
			flat[i * 2 + 1] = points.get(i)[1];
		}

		return flat;
	}

	private static @Nullable BitSet wetCells(Drawing drawing, BlockPos neighbor, FluidState own) {
		final FluidState[] sides = drawing.view.frozenLib$getFluidSides(neighbor);
		if (sides == null) return null;

		final FluidSides.Sides geometry = FluidSides.of(drawing.level.getBlockState(neighbor));
		if (geometry == null || geometry.count() != sides.length) return null;

		final BitSet wet = new BitSet(GRID * GRID);
		for (int i = 0; i < sides.length; i++) {
			if (sides[i].is(own.getType())) wet.or(geometry.cells()[i]);
		}

		return wet.isEmpty() ? null : wet;
	}

	private static int wetAlong(BitSet cells, Direction facing, float plane) {
		final boolean alongX = facing.getAxis() == Direction.Axis.Z;
		final int line = Math.clamp(Math.round(plane * GRID) - (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0), 0, GRID - 1);
		int wet = 0;
		for (int along = 0; along < GRID; along++) {
			if (cells.get(alongX ? along + line * GRID : line + along * GRID)) wet |= 1 << along;
		}
		return wet;
	}

	private static void changes(FloatArrayList into, int wet, float from, float to) {
		for (int cell = 1; cell < GRID; cell++) {
			final float at = (float) cell / GRID;
			if (at <= from || at >= to) continue;
			if (((wet >> cell) & 1) != ((wet >> (cell - 1)) & 1)) into.add(at);
		}
	}

	private static boolean wetAt(int wet, float along) {
		return (wet >> Math.clamp((int) (along * GRID), 0, GRID - 1) & 1) != 0;
	}

	private static int wetContact(Drawing drawing, BlockPos neighbor, Direction back, FluidState own) {
		final FluidState[] sides = drawing.view.frozenLib$getFluidSides(neighbor);
		if (sides == null) return 0;

		final FluidSides.Sides geometry = FluidSides.of(drawing.level.getBlockState(neighbor));
		if (geometry == null || geometry.count() != sides.length) return 0;
		int wet = 0;
		for (int i = 0; i < sides.length; i++) {
			if (sides[i].is(own.getType())) wet |= geometry.contact(i, back);
		}

		return wet;
	}

	private static List<float[]> grid(BitSet region, @Nullable Surface surface, int[] corner) {
		final FloatArrayList xs = FloatArrayList.wrap(new float[]{0F, 1F});
		final FloatArrayList zs = FloatArrayList.wrap(new float[]{0F, 1F});
		for (float[] rect : FluidSides.rects(region)) {
			xs.add(rect[0]);
			xs.add(rect[2]);
			zs.add(rect[1]);
			zs.add(rect[3]);
		}
		if (surface != null) {
			xs.addAll(surface.breaks(true));
			zs.addAll(surface.breaks(false));
		}
		final float[] gridX = sorted(xs);
		final float[] gridZ = sorted(zs);

		final List<float[]> pieces = new ArrayList<>();
		for (int i = 0; i + 1 < gridX.length; i++) {
			for (int j = 0; j + 1 < gridZ.length; j++) {
				final int cellX = Math.clamp((int) ((gridX[i] + gridX[i + 1]) * 0.5F * GRID), 0, GRID - 1);
				final int cellZ = Math.clamp((int) ((gridZ[j] + gridZ[j + 1]) * 0.5F * GRID), 0, GRID - 1);
				if (!region.get(cellX + cellZ * GRID)) continue;

				final float[] weight = new float[20];
				for (int vertex = 0; vertex < 4; vertex++) {
					final float s = (corner[vertex] & 1) != 0 ? gridX[i + 1] : gridX[i];
					final float t = (corner[vertex] & 2) != 0 ? gridZ[j + 1] : gridZ[j];
					for (int from = 0; from < 4; from++) {
						final int c = corner[from];
						weight[vertex * 4 + from] = ((c & 1) != 0 ? s : 1F - s) * ((c & 2) != 0 ? t : 1F - t);
					}
					weight[16 + vertex] = surface == null ? Float.NaN : surface.at(s, t);
				}
				pieces.add(weight);
			}
		}
		return pieces;
	}

	private static float[] sorted(FloatArrayList values) {
		final float[] sorted = values.elements();
		final int size = values.size();
		Arrays.sort(sorted, 0, size);
		int kept = 0;
		for (int i = 0; i < size; i++) {
			final float value = sorted[i];
			if (value < -1.0E-6F || value > 1F + 1.0E-6F) continue;

			if (kept == 0 || value - sorted[kept - 1] > 1.0E-5F) sorted[kept++] = value;
		}
		return Arrays.copyOf(sorted, kept);
	}

	private static List<float[]> vertical(int contact, float[] x, float[] y, float[] z, Direction direction, @Nullable Surface surface, FloatArrayList breaks, int wet) {
		if (contact == 0) return List.of();

		final boolean alongX = direction.getAxis() == Direction.Axis.Z;
		final float[] along = alongX ? x : z;
		final int[] order = pairs(along);
		final float start = along[order[0]];
		final float end = along[order[1]];
		if (Math.abs(end - start) < 1.0E-4F) return List.of(whole(x, z, y, surface));

		final List<float[]> pieces = new ArrayList<>();
		int cell = 0;
		while (cell < GRID) {
			if ((contact & 1 << cell) == 0) {
				cell++;
				continue;
			}

			int to = cell;
			while (to < GRID && (contact & 1 << to) != 0) to++;
			final FloatArrayList cuts = new FloatArrayList(breaks.size() + 2);
			cuts.add((float) cell / GRID);
			cuts.add((float) to / GRID);
			for (int b = 0; b < breaks.size(); b++) {
				final float at = breaks.getFloat(b);
				if (at > (float) cell / GRID && at < (float) to / GRID) cuts.add(at);
			}

			final float[] stops = sorted(cuts);
			for (int k = 0; k + 1 < stops.length; k++) {
				final float first = (stops[k] - start) / (end - start);
				final float second = (stops[k + 1] - start) / (end - start);
				final boolean onWet = wetAt(wet, (stops[k] + stops[k + 1]) * 0.5F);
				final float[] weight = new float[20];
				for (int vertex = 0; vertex < 4; vertex++) {
					final boolean atStart = Math.abs(along[vertex] - start) < Math.abs(along[vertex] - end);
					final int partner = partner(y, vertex);
					final float amount = atStart ? Math.min(first, second) : Math.max(first, second);
					final int startVertex = atStart ? vertex : partner;
					final int endVertex = atStart ? partner : vertex;
					weight[vertex * 4 + startVertex] += 1F - amount;
					weight[vertex * 4 + endVertex] += amount;
					weight[16 + vertex] = onWet && !isTop(y, vertex) ? 0F : Float.NaN;
					if (surface != null && isTop(y, vertex)) {
						float px = 0F;
						float pz = 0F;
						for (int from = 0; from < 4; from++) {
							px += weight[vertex * 4 + from] * x[from];
							pz += weight[vertex * 4 + from] * z[from];
						}
						weight[16 + vertex] = surface.at(px, pz);
					}
				}
				pieces.add(weight);
			}

			cell = to;
		}
		return pieces;
	}

	private static float[] whole(float[] x, float[] z, float[] y, @Nullable Surface surface) {
		final float[] weight = new float[20];
		for (int i = 0; i < 4; i++) {
			weight[i * 4 + i] = 1F;
			weight[16 + i] = surface != null && isTop(y, i) ? surface.at(x[i], z[i]) : Float.NaN;
		}
		return weight;
	}

	private static boolean isTop(float[] y, int vertex) {
		int below = 0;
		for (int i = 0; i < 4; i++) {
			if (y[i] < y[vertex] || y[i] == y[vertex] && i < vertex) below++;
		}
		return below >= 2;
	}

	private static int[] pairs(float[] along) {
		int low = 0;
		int high = 0;
		for (int i = 1; i < 4; i++) {
			if (along[i] < along[low]) low = i;
			if (along[i] > along[high]) high = i;
		}
		return new int[]{low, high};
	}

	private static int partner(float[] y, int vertex) {
		final int[] order = {0, 1, 2, 3};
		for (int i = 0; i < 4; i++) {
			for (int j = i + 1; j < 4; j++) {
				if (y[order[j]] < y[order[i]]) {
					final int swap = order[i];
					order[i] = order[j];
					order[j] = swap;
				}
			}
		}
		final boolean bottom = vertex == order[0] || vertex == order[1];
		final int first = bottom ? order[0] : order[2];
		final int second = bottom ? order[1] : order[3];
		return vertex == first ? second : first;
	}

	private static float surfaceOf(Side side, float x, float z) {
		final SideSurface surface = SideSurface.of(side);
		return surface == null ? 1F : surface.at(x, z);
	}

	public static List<Edge> innerEdges(FluidSides.Sides geometry, int side) {
		final BitSet cells = geometry.cells()[side];
		final List<Edge> edges = new ArrayList<>();
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			final boolean alongX = facing.getAxis() == Direction.Axis.Z;
			for (int line = 0; line < GRID; line++) {
				int run = -1;
				for (int along = 0; along <= GRID; along++) {
					boolean open = false;
					if (along < GRID) {
						final int x = alongX ? along : line;
						final int z = alongX ? line : along;
						final int nx = x + facing.getStepX();
						final int nz = z + facing.getStepZ();
						open = cells.get(x + z * GRID) && nx >= 0 && nz >= 0 && nx < GRID && nz < GRID && !cells.get(nx + nz * GRID);
					}
					if (open && run < 0) run = along;
					if (!open && run >= 0) {
						final float plane = (line + (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1F : 0F)) / GRID;
						edges.add(new Edge(facing, plane, (float) run / GRID, (float) along / GRID));
						run = -1;
					}
				}
			}
		}
		return edges;
	}

	public interface Renderer {
		void frozenLib$tesselateSides(
			BlockAndTintGetter level, BlockPos pos, FluidRenderer.Output output, BlockState state, FluidState[] sides, FluidSides.Sides geometry, CellPartRenderView view
		);
	}

	@FunctionalInterface
	public interface CornerHeight {
		float height(int dx, int dz);
	}

	/**
	 * @param heights the side's surface height at its north-west, south-west, south-east and north-east corners, once its top is drawn
	 * @param floor where the side's faces start above the tile's bottom
	 */
	public record Side(BlockPos pos, int index, FluidSides.Sides geometry, FluidState[] sides, CellPartRenderView view, float[] heights, float[] floor) {
		public FluidState fluid() {
			return this.sides[this.index];
		}

		public boolean holds(int dx, int dz) {
			return this.geometry.covers(this.index, FluidSides.cornerCell(dx > 0, dz > 0));
		}
	}

	private static final class Drawing {
		private final BlockAndTintGetter level;
		private final BlockPos pos;
		private final CellPartRenderView view;
		private final FluidState fluid;
		private final float[] heights = {Float.NaN, Float.NaN, Float.NaN, Float.NaN};
		@Nullable private Surface conformed;
		private boolean conformedKnown;
		private int bordersDivided = -1;

		private Drawing(BlockAndTintGetter level, BlockPos pos, CellPartRenderView view, FluidState fluid) {
			this.level = level;
			this.pos = pos;
			this.view = view;
			this.fluid = fluid;
		}

		private boolean bordersDivided() {
			if (this.bordersDivided < 0) {
				this.bordersDivided = 0;
				for (Direction direction : Direction.values()) {
					if (this.view.frozenLib$getFluidSides(this.pos.relative(direction)) != null) this.bordersDivided = 1;
				}
			}
			return this.bordersDivided == 1;
		}
	}

	private record Corner(int x, int z) {}

	/**
	 * A fluid surface over the tile, in the tile's coordinates.
	 */
	private interface Surface {
		float at(float x, float z);

		FloatArrayList breaks(boolean alongX);
	}

	private record SideSurface(Side side, float[] heights) implements Surface {
		private static @Nullable SideSurface of(Side side) {
			final float[] heights = side.heights();
			for (int corner = 0; corner < 4; corner++) {
				if (side.holds(CORNER_X[corner], CORNER_Z[corner]) && Float.isNaN(heights[corner])) return null;
			}

			return new SideSurface(side, heights);
		}

		@Override
		public float at(float x, float z) {
			float sum = 0F;
			float weight = 0F;
			float held = 0F;
			int count = 0;
			for (int corner = 0; corner < 4; corner++) {
				if (!this.side.holds(CORNER_X[corner], CORNER_Z[corner])) continue;
				final float w = (CORNER_X[corner] > 0 ? x : 1F - x) * (CORNER_Z[corner] > 0 ? z : 1F - z);
				sum += w * this.heights[corner];
				weight += w;
				held += this.heights[corner];
				count++;
			}
			if (count == 0) return 1F;
			return weight > 1.0E-6F ? sum / weight : held / count;
		}

		@Override
		public FloatArrayList breaks(boolean alongX) {
			return new FloatArrayList();
		}
	}

	private record Conformed(float[] corners, float[][] edges) implements Surface {
		@Override
		public float at(float x, float z) {
			final float north = edge(Direction.NORTH, x);
			final float south = edge(Direction.SOUTH, x);
			final float west = edge(Direction.WEST, z);
			final float east = edge(Direction.EAST, z);
			final float bilinear = (1F - x) * (1F - z) * this.corners[0] + (1F - x) * z * this.corners[1] + x * z * this.corners[2] + x * (1F - z) * this.corners[3];
			return (1F - z) * north + z * south + (1F - x) * west + x * east - bilinear;
		}

		private float edge(Direction direction, float t) {
			final float[] points = this.edges[direction.get2DDataValue()];
			if (points == null) {
				final float[] ends = ends(this.corners, direction);
				return ends[0] + (ends[1] - ends[0]) * t;
			}
			for (int i = 2; i < points.length; i += 2) {
				if (t <= points[i] || i == points.length - 2) {
					final float span = points[i] - points[i - 2];
					return span < 1.0E-6F ? points[i + 1] : points[i - 1] + (points[i + 1] - points[i - 1]) * (t - points[i - 2]) / span;
				}
			}
			return points[1];
		}

		@Override
		public FloatArrayList breaks(boolean alongX) {
			final FloatArrayList breaks = new FloatArrayList();
			for (Direction direction : alongX ? new Direction[]{Direction.NORTH, Direction.SOUTH} : new Direction[]{Direction.WEST, Direction.EAST}) {
				final float[] points = this.edges[direction.get2DDataValue()];
				if (points == null) continue;
				for (int i = 0; i < points.length; i += 2) {
					if (points[i] > 1.0E-6F && points[i] < 1F - 1.0E-6F) breaks.add(points[i]);
				}
			}
			return breaks;
		}
	}

	public record Edge(Direction facing, float plane, float from, float to) {}
}
