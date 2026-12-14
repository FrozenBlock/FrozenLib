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

package net.frozenblock.lib.embedding.impl.fluid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.BlockShapeCompilerHelper;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * How a dividing block such as a pane or wall splits its tile into sides that each hold their own fluid, on a 16 by 16 grid.
 */
@ApiStatus.Internal
@UtilityClass
public final class FluidSides {
	public static final int GRID = 16;
	public static final int FULL_EDGE = 0xFFFF;
	private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
	private static final Map<BlockState, Optional<Sides>> CACHE = new ConcurrentHashMap<>();
	private static volatile int generation = Integer.MIN_VALUE;

	/**
	 * @return the sides of the tile, or null when the block does not divide it in two or more
	 */
	public static @Nullable Sides of(BlockState state) {
		if (!EmbedRulesImpl.dividesFluids(state)) return null;

		final int current = BlockShapeCompilerHelper.generation();
		if (generation != current) {
			CACHE.clear();
			generation = current;
		}
		return CACHE.computeIfAbsent(state, FluidSides::compute).orElse(null);
	}

	private static Optional<Sides> compute(BlockState state) {
		final boolean[] blocked = new boolean[GRID * GRID];
		final VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
		for (AABB box : shape.toAabbs()) {
			if (box.maxY <= 0D || box.minY >= 1D) continue;

			for (int x = 0; x < GRID; x++) {
				final double centerX = (x + 0.5D) / GRID;
				if (centerX < box.minX || centerX > box.maxX) continue;

				for (int z = 0; z < GRID; z++) {
					final double centerZ = (z + 0.5D) / GRID;
					if (centerZ >= box.minZ && centerZ <= box.maxZ) blocked[x + z * GRID] = true;
				}
			}
		}

		final boolean[] visited = new boolean[GRID * GRID];
		final List<BitSet> sides = new ArrayList<>();
		for (int start = 0; start < GRID * GRID; start++) {
			if (blocked[start] || visited[start]) continue;
			final BitSet cells = new BitSet(GRID * GRID);
			boolean edge = false;
			final ArrayDeque<Integer> queue = new ArrayDeque<>();
			queue.add(start);
			visited[start] = true;
			while (!queue.isEmpty()) {
				final int cell = queue.poll();
				cells.set(cell);
				final int x = cell % GRID;
				final int z = cell / GRID;
				if (x == 0 || z == 0 || x == GRID - 1 || z == GRID - 1) edge = true;
				for (int[] step : STEPS) {
					final int nx = x + step[0];
					final int nz = z + step[1];
					if (nx < 0 || nz < 0 || nx >= GRID || nz >= GRID) continue;

					final int next = nx + nz * GRID;
					if (blocked[next] || visited[next]) continue;

					visited[next] = true;
					queue.add(next);
				}
			}
			if (edge) sides.add(cells);
		}

		if (sides.size() < 2) return Optional.empty();

		final int count = sides.size();
		final int[][] contacts = new int[count][4];
		final List<List<float[]>> rects = new ArrayList<>(count);
		for (int side = 0; side < count; side++) {
			final BitSet cells = sides.get(side);
			for (int i = 0; i < GRID; i++) {
				if (cells.get(i)) contacts[side][Direction.NORTH.get2DDataValue()] |= 1 << i;
				if (cells.get(i + (GRID - 1) * GRID)) contacts[side][Direction.SOUTH.get2DDataValue()] |= 1 << i;
				if (cells.get(i * GRID)) contacts[side][Direction.WEST.get2DDataValue()] |= 1 << i;
				if (cells.get(GRID - 1 + i * GRID)) contacts[side][Direction.EAST.get2DDataValue()] |= 1 << i;
			}
			rects.add(rects(cells));
		}

		return Optional.of(new Sides(sides.toArray(BitSet[]::new), contacts, List.copyOf(rects)));
	}

	public static int cornerCell(boolean east, boolean south) {
		return (east ? GRID - 1 : 0) + (south ? GRID - 1 : 0) * GRID;
	}

	public static FluidState[] remap(@Nullable Sides before, FluidState[] fluids, Sides after) {
		final FluidState[] remapped = new FluidState[after.count()];
		for (int side = 0; side < remapped.length; side++) {
			FluidState strongest = LoggedFluidStorage.getEmptyState();
			for (int old = 0; before != null && old < before.count() && old < fluids.length; old++) {
				if (before.cells()[old].intersects(after.cells()[side])) strongest = DividedFluids.strongest(strongest, fluids[old]);
			}
			remapped[side] = strongest;
		}

		return remapped;
	}

	public static List<float[]> rects(BitSet cells) {
		final BitSet left = (BitSet) cells.clone();
		final List<float[]> rects = new ArrayList<>();
		for (int z = 0; z < GRID; z++) {
			for (int x = 0; x < GRID; x++) {
				if (!left.get(x + z * GRID)) continue;

				int width = 1;
				while (x + width < GRID && left.get(x + width + z * GRID)) width++;
				int depth = 1;
				grow:
				while (z + depth < GRID) {
					for (int i = 0; i < width; i++) {
						if (!left.get(x + i + (z + depth) * GRID)) break grow;
					}
					depth++;
				}
				for (int dz = 0; dz < depth; dz++) left.clear(x + (z + dz) * GRID, x + width + (z + dz) * GRID);
				rects.add(new float[]{(float) x / GRID, (float) z / GRID, (float) (x + width) / GRID, (float) (z + depth) / GRID});
			}
		}

		return List.copyOf(rects);
	}

	/**
	 * @param cells per side, its grid cells as bits {@code x + z * 16}
	 * @param contacts per side and edge ({@link Direction#get2DDataValue()}), the edge cells it reaches, as bits
	 * @param rects per side, its floor plan as {minX, minZ, maxX, maxZ} rectangles
	 */
	public record Sides(BitSet[] cells, int[][] contacts, List<List<float[]>> rects) {

		public int count() {
			return this.cells.length;
		}

		public boolean sameAs(Sides other) {
			return Arrays.equals(this.cells, other.cells);
		}

		public int corner(boolean east, boolean south) {
			final int cell = cornerCell(east, south);
			return this.at((cell % GRID + 0.5D) / GRID, (cell / GRID + 0.5D) / GRID);
		}

		public int contact(int side, Direction direction) {
			return direction.getAxis().isHorizontal() ? this.contacts[side][direction.get2DDataValue()] : FULL_EDGE;
		}

		public boolean covers(int side, int cell) {
			return this.cells[side].get(cell);
		}

		public boolean overlaps(int side, BitSet cells) {
			return this.cells[side].intersects(cells);
		}

		public int at(double x, double z) {
			final int cellX = Math.clamp((int) Math.floor(x * GRID), 0, GRID - 1);
			final int cellZ = Math.clamp((int) Math.floor(z * GRID), 0, GRID - 1);
			int nearest = 0;
			double closest = Double.MAX_VALUE;
			for (int side = 0; side < this.count(); side++) {
				final BitSet cells = this.cells[side];
				if (cells.get(cellX + cellZ * GRID)) return side;
				for (int cell = cells.nextSetBit(0); cell >= 0; cell = cells.nextSetBit(cell + 1)) {
					final double dx = (cell % GRID + 0.5D) / GRID - x;
					final double dz = (cell / GRID + 0.5D) / GRID - z;
					final double distance = dx * dx + dz * dz;
					if (distance < closest) {
						closest = distance;
						nearest = side;
					}
				}
			}
			return nearest;
		}
	}
}
