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

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class CellMeshing {
	private static final EmbedThreadLocal<Context> CONTEXT = EmbedThreadLocal.withInitial(Context::new);
	private static final AtomicInteger COMPILING = new AtomicInteger();

	/**
	 * @return the tiles of the section that hold embeds or an encased block or touch a tile that does, as
	 * {@link net.frozenblock.lib.embedding.impl.client.OverlayCasters} bits
	 */
	public static long[] near(CellPartRenderView region, int sectionX, int sectionY, int sectionZ) {
		final long[] near = new long[64];
		for (int sx = -1; sx <= 1; sx++) {
			for (int sy = -1; sy <= 1; sy++) {
				for (int sz = -1; sz <= 1; sz++) {
					final long[] tiles = region.frozenLib$sectionContents(sectionX + sx, sectionY + sy, sectionZ + sz);
					if (tiles != null) markNear(near, tiles, sx * 16, sy * 16, sz * 16);
				}
			}
		}

		return near;
	}

	private static void markNear(long[] near, long[] tiles, int offsetX, int offsetY, int offsetZ) {
		for (int word = 0; word < tiles.length; word++) {
			long bits = tiles[word];
			while (bits != 0L) {
				final int index = word << 6 | Long.numberOfTrailingZeros(bits);
				bits &= bits - 1L;
				final int x = (index >>> 8 & 15) + offsetX;
				final int y = (index & 15) + offsetY;
				final int z = (index >>> 4 & 15) + offsetZ;
				for (int dx = Math.max(x - 1, 0); dx <= Math.min(x + 1, 15); dx++) {
					for (int dy = Math.max(y - 1, 0); dy <= Math.min(y + 1, 15); dy++) {
						for (int dz = Math.max(z - 1, 0); dz <= Math.min(z + 1, 15); dz++) {
							final int at = dx << 8 | dz << 4 | dy;
							near[at >>> 6] |= 1L << at;
						}
					}
				}
			}
		}
	}

	public static boolean near(long[] near, BlockPos pos) {
		final int index = (pos.getX() & 15) << 8 | (pos.getZ() & 15) << 4 | pos.getY() & 15;
		return (near[index >>> 6] & 1L << index) != 0L;
	}

	public static void begin(CellPartRenderView view) {
		final Context context = CONTEXT.get();
		context.view = view;
		context.inCell = false;
		COMPILING.incrementAndGet();
	}

	public static void enter(BlockPos pos) {
		final Context context = CONTEXT.get();
		if (context.view == null) return;

		context.pos.set(pos);
		context.inCell = true;
	}

	public static void leave() {
		CONTEXT.get().inCell = false;
	}

	public static void end() {
		final Context context = CONTEXT.get();
		context.view = null;
		context.inCell = false;
		COMPILING.decrementAndGet();
	}

	public static void endIfActive() {
		if (CONTEXT.get().view != null) end();
	}

	public static boolean shouldRenderFace(BlockState state, BlockState neighbor, Direction direction) {
		if (COMPILING.get() == 0 || neighbor.isAir() || !neighbor.getFluidState().isEmpty()) return true;

		final Context context = CONTEXT.get();
		final CellPartRenderView view = context.view;
		if (view == null || !context.inCell) return true;

		final BlockPos neighborPos = context.neighbor.setWithOffset(context.pos, direction);
		final List<Embed> parts = view.frozenLib$getParts(neighborPos);
		final BlockState encased = view.frozenLib$getEncased(neighborPos);
		if (parts.isEmpty() && encased == null) return true;

		final BlockState drawn = encased != null && EmbedRulesImpl.showsContents(neighbor) ? encased : null;
		if (drawn != null && state.skipRendering(drawn, direction)) return false;

		for (Embed part : parts) {
			if (part.offset().equals(Vec3.ZERO) && state.skipRendering(part.state(), direction)) return false;
		}

		final VoxelShape occluder = CellOcclusion.face(neighbor, drawn, parts, direction.getOpposite());
		if (occluder == Shapes.block()) return false;

		final VoxelShape face = state.getFaceOcclusionShape(direction);
		return face.isEmpty() || CellOcclusion.showsAgainst(face, occluder);
	}

	private static final class Context {
		private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		private final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		@Nullable private CellPartRenderView view;
		private boolean inCell;
	}
}
