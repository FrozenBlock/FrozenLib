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

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.api.overlay.BlockOverlayFile;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

@ClientOnly
@ApiStatus.Internal
public final class Drapes {
	private static final double EDGE = 1.0E-4D;
	private static final float FLAT = 1.0E-4F;
	private static final int DROP_TILES = 4;
	private final BlockAndTintGetter level;
	private final BlockPos pos;
	private final List<Drape> drapes;

	private Drapes(BlockAndTintGetter level, BlockPos pos, List<Drape> drapes) {
		this.level = level;
		this.pos = pos.immutable();
		this.drapes = drapes;
	}

	public static boolean near(BlockAndTintGetter level, BlockPos pos) {
		if (!BlockOverlays.active()) return false;
		if (!(level instanceof CellPartRenderView sources)) return true;
		if (!sources.frozenLib$mayCast()) return false;

		final long[] reached = sources.frozenLib$reached(pos);
		if (reached != null) return OverlayCasters.holds(reached, pos.getX(), pos.getY(), pos.getZ());

		final int reach = BlockOverlays.reach();
		final BlockPos.MutableBlockPos tile = new BlockPos.MutableBlockPos();
		for (int ox = -1; ox <= 1; ox++) {
			for (int oy = -1; oy <= 1; oy++) {
				for (int oz = -1; oz <= 1; oz++) {
					if ((reach & 1 << BlockOverlays.index(ox, oy, oz)) != 0 && sources.frozenLib$casts(tile.setWithOffset(pos, ox, oy, oz))) return true;
				}
			}
		}

		return false;
	}

	/**
	 * @return the tiles of the section, as bits by {@link LoggedFluidStorage#pack}, that a caster in the region may paint, or {@link OverlayCasters#NONE}
	 */
	public static long[] reached(CellPartRenderView region, int sectionX, int sectionY, int sectionZ) {
		final int reach = BlockOverlays.reach();
		final long[] reached = new long[64];
		boolean any = false;
		for (int sx = -1; sx <= 1; sx++) {
			for (int sy = -1; sy <= 1; sy++) {
				for (int sz = -1; sz <= 1; sz++) {
					final long[] casters = region.frozenLib$sectionCasters(sectionX + sx, sectionY + sy, sectionZ + sz);
					if (casters == null || casters.length == 0) continue;

					final int fromX = sx > 0 ? 0 : sx < 0 ? 15 : 0;
					final int toX = sx > 0 ? 0 : 15;
					final int fromY = sy > 0 ? 0 : sy < 0 ? 15 : 0;
					final int toY = sy > 0 ? 0 : 15;
					final int fromZ = sz > 0 ? 0 : sz < 0 ? 15 : 0;
					final int toZ = sz > 0 ? 0 : 15;
					for (int x = fromX; x <= toX; x++) {
						for (int z = fromZ; z <= toZ; z++) {
							for (int y = fromY; y <= toY; y++) {
								final int index = LoggedFluidStorage.pack(x, y, z);
								if ((casters[index >>> 6] & 1L << index) == 0L) continue;

								any |= mark(reached, reach, x + sx * 16, y + sy * 16, z + sz * 16);
							}
						}
					}
				}
			}
		}

		return any ? reached : OverlayCasters.NONE;
	}

	private static boolean mark(long[] reached, int reach, int x, int y, int z) {
		boolean any = false;
		for (int ox = -1; ox <= 1; ox++) {
			final int tileX = x - ox;
			if (tileX < 0 || tileX > 15) continue;

			for (int oy = -1; oy <= 1; oy++) {
				final int tileY = y - oy;
				if (tileY < 0 || tileY > 15) continue;

				for (int oz = -1; oz <= 1; oz++) {
					final int tileZ = z - oz;
					if (tileZ < 0 || tileZ > 15 || (reach & 1 << BlockOverlays.index(ox, oy, oz)) == 0) continue;

					final int index = LoggedFluidStorage.pack(tileX, tileY, tileZ);
					reached[index >>> 6] |= 1L << index;
					any = true;
				}
			}
		}
		return any;
	}

	/**
	 * @param receiver the tile's only drawn block, or null when it draws several
	 */
	public static @Nullable Drapes at(BlockAndTintGetter level, @Nullable CellPartRenderView view, BlockPos pos, @Nullable BlockState receiver) {
		if (!BlockOverlays.active()) return null;

		final CellPartRenderView sources = level instanceof CellPartRenderView region ? region : null;
		if (sources != null && !sources.frozenLib$mayCast()) return null;
		final int reach = BlockOverlays.reach();
		final CellPartRenderView holder = sources != null ? sources : view;
		final CellPartRenderView parts = holder != null && holder.frozenLib$hasContents() ? holder : null;
		final Cache cache = sources == null ? null : sources.frozenLib$castCache();
		final BlockPos.MutableBlockPos tile = new BlockPos.MutableBlockPos();
		List<Drape> found = null;
		for (int ox = -1; ox <= 1; ox++) {
			for (int oy = -1; oy <= 1; oy++) {
				for (int oz = -1; oz <= 1; oz++) {
					if ((reach & 1 << BlockOverlays.index(ox, oy, oz)) == 0) continue;

					tile.setWithOffset(pos, ox, oy, oz);
					if (sources != null && !sources.frozenLib$casts(tile)) continue;

					final List<Local> locals = cache == null ? locals(level, parts, tile.immutable()) : cache.of(level, parts, tile);
					for (final Local local : locals) {
						if (receiver != null && local.overlay().connects(receiver) || !local.reaches(ox, oy, oz)) continue;

						if (found == null) found = new ArrayList<>(4);
						found.add(local.at(ox, oy, oz));
					}
				}
			}
		}
		return found == null ? null : new Drapes(level, pos, found);
	}

	public Member member(BlockState state, @Nullable Embed part) {
		return new Member(state, part);
	}

	private static List<Local> locals(BlockAndTintGetter level, @Nullable CellPartRenderView view, BlockPos tile) {
		List<Local> found = null;
		final BlockState primary = level.getBlockState(tile);
		final BlockOverlays.Overlay own = BlockOverlays.overlay(primary);
		if (own != null && !own.casts().isEmpty()) {
			final Source source = new Source(
				level,
				view,
				tile,
				primary,
				null,
				own,
				level.getBlockState(tile.below()),
				primary.getShape(level, tile),
				null,
				0D,
				0D,
				0D
			);
			found = source.cast(found);
		}

		if (view != null) {
			for (Embed part : view.frozenLib$getParts(tile)) {
				final BlockOverlays.Overlay overlay = BlockOverlays.overlay(part.state());
				if (overlay == null || overlay.casts().isEmpty()) continue;

				final VoxelShape shape = StepSurfaces.cutAtOrigin(primary, part, part.state().getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
				final Source source = new Source(
					level, view, tile, part.state(), part, overlay, primary, shape, footings(primary, part), part.offset().x, part.offset().y, part.offset().z
				);
				found = source.cast(found);
			}
		}
		return found == null ? List.of() : found;
	}

	/**
	 * @return the areas a layer on a joined step rests on, as {minX, minZ, maxX, maxZ, base}, or null when it rests at one height
	 */
	private static @Nullable List<double[]> footings(BlockState primary, Embed part) {
		if (!part.layer() || part.offset().y <= 0D || !part.isCentered() || !StepSurfaces.stepped(primary)) return null;

		final StepSurfaces.Step step = StepSurfaces.layerAt(primary, part.offset().y);
		if (step == null || step.tiers().size() == 1) return null;

		final List<double[]> footings = new ArrayList<>(step.footings().size());
		for (StepSurfaces.Footing footing : step.footings()) footings.add(new double[]{footing.minX(), footing.minZ(), footing.maxX(), footing.maxZ(), footing.height()});
		return footings;
	}

	private static BlockOverlayFile.Across status(List<Occupant> occupants, double at) {
		BlockOverlayFile.Across found = BlockOverlayFile.Across.OPEN;
		for (Occupant occupant : occupants) {
			if (at <= occupant.from() || at >= occupant.to()) continue;
			if (occupant.status() == BlockOverlayFile.Across.CONNECTED) return BlockOverlayFile.Across.CONNECTED;
			found = BlockOverlayFile.Across.SOLID;
		}

		return found;
	}

	private static int width(List<double[]> footprint, int normal, boolean positive, double plane, double at, double base) {
		final int along = 1 - normal;
		final List<double[]> spans = new ArrayList<>();
		for (double[] rect : footprint) {
			if (rect[4] >= base - EDGE && at >= rect[along] - EDGE && at <= rect[2 + along] + EDGE) spans.add(new double[]{rect[normal], rect[2 + normal]});
		}
		spans.sort(Comparator.comparingDouble(a -> a[0]));

		final double inside = plane + (positive ? -EDGE : EDGE);
		double from = Double.NaN;
		double to = Double.NaN;
		for (double[] span : spans) {
			if (!Double.isNaN(to) && span[0] <= to + EDGE) {
				to = Math.max(to, span[1]);
			} else {
				if (!Double.isNaN(from) && inside >= from && inside <= to) break;
				from = span[0];
				to = span[1];
			}
		}
		return Double.isNaN(from) ? 0 : (int) Math.round((to - from) * 16D);
	}

	private static boolean inside(double[] rect, double x, double z) {
		return x > rect[0] && x < rect[2] && z > rect[1] && z < rect[3];
	}

	private static boolean crosses(double min, double max, double plane, boolean positive) {
		return positive ? min <= plane + EDGE && max > plane + EDGE : max >= plane - EDGE && min < plane - EDGE;
	}

	private static List<double[]> subtract(List<double[]> open, double from, double to) {
		final List<double[]> left = new ArrayList<>(open.size() + 1);
		for (double[] edge : open) {
			if (to <= edge[0] + EDGE || from >= edge[1] - EDGE) {
				left.add(edge);
				continue;
			}

			if (from > edge[0] + EDGE) left.add(new double[]{edge[0], from});
			if (to < edge[1] - EDGE) left.add(new double[]{to, edge[1]});
		}
		return left;
	}

	public static boolean rectangular(Direction face, float[] x, float[] y, float[] z, float[] bounds) {
		final int[] axes = CasingClip.planeAxes(face);
		int corners = 0;
		for (int i = 0; i < 4; i++) {
			final float a = axes[0] == 0 ? x[i] : axes[0] == 1 ? y[i] : z[i];
			final float b = axes[1] == 0 ? x[i] : axes[1] == 1 ? y[i] : z[i];
			final boolean lowA = Math.abs(a - bounds[axes[0]]) <= FLAT;
			final boolean highA = Math.abs(a - bounds[3 + axes[0]]) <= FLAT;
			final boolean lowB = Math.abs(b - bounds[axes[1]]) <= FLAT;
			final boolean highB = Math.abs(b - bounds[3 + axes[1]]) <= FLAT;
			if (!(lowA || highA) || !(lowB || highB)) return false;

			corners |= 1 << ((highA ? 1 : 0) | (highB ? 2 : 0));
		}
		return corners == 0b1111;
	}

	private static List<Piece> cut(List<Piece> pieces, Hit hit, int[] axes) {
		final float reach = hit.cast().reach();
		final Drape drape = hit.drape();
		final float boxFromA = drape.from(axes[0], reach);
		final float boxToA = drape.to(axes[0], reach);
		final float boxFromB = drape.from(axes[1], reach);
		final float boxToB = drape.to(axes[1], reach);
		final List<Piece> cut = new ArrayList<>(pieces.size() + 4);
		for (Piece piece : pieces) {
			final float[] rect = piece.rect();
			final float fromA = Math.max(rect[axes[0]], boxFromA);
			final float toA = Math.min(rect[3 + axes[0]], boxToA);
			final float fromB = Math.max(rect[axes[1]], boxFromB);
			final float toB = Math.min(rect[3 + axes[1]], boxToB);
			if (toA - fromA <= FLAT || toB - fromB <= FLAT) {
				cut.add(piece);
				continue;
			}

			if (fromB - rect[axes[1]] > FLAT) cut.add(piece.part(axes, rect[axes[0]], rect[3 + axes[0]], rect[axes[1]], fromB));
			if (rect[3 + axes[1]] - toB > FLAT) cut.add(piece.part(axes, rect[axes[0]], rect[3 + axes[0]], toB, rect[3 + axes[1]]));
			if (fromA - rect[axes[0]] > FLAT) cut.add(piece.part(axes, rect[axes[0]], fromA, fromB, toB));
			if (rect[3 + axes[0]] - toA > FLAT) cut.add(piece.part(axes, toA, rect[3 + axes[0]], fromB, toB));
			cut.add(piece.part(axes, fromA, toA, fromB, toB).with(hit));
		}
		return cut;
	}

	private static BakedQuad painted(BakedQuad piece, Hit hit, BakedQuad.MaterialInfo material) {
		final TextureAtlasSprite sprite = material.sprite();
		final long[] uvs = new long[4];
		for (int i = 0; i < 4; i++) {
			final Vector3fc position = piece.position(i);
			final float[] uv = hit.uv(piece.direction(), position.x(), position.y(), position.z());
			uvs[i] = UVPair.pack(sprite.getU(uv[0]), sprite.getV(uv[1]));
		}
		return new BakedQuad(piece.position0(), piece.position1(), piece.position2(), piece.position3(), uvs[0], uvs[1], uvs[2], uvs[3], piece.direction(), material);
	}

	/**
	 * One piece of an overlay block casting in one direction, in the drawn tile's coordinates.
	 *
	 * @param source the piece, as {minX, minY, minZ, maxX, maxY, maxZ}
	 * @param casts the casts whose conditions hold here, in order
	 */
	public record Drape(
		float[] source,
		int dx,
		int dy,
		int dz,
		BlockOverlays.Overlay overlay,
		List<BlockOverlays.Cast> casts,
		long sourceTile,
		@Nullable Embed sourcePart,
		BlockState caster
	) {
		private int along(int axis) {
			return axis == 0 ? this.dx : axis == 1 ? this.dy : this.dz;
		}

		private float from(int axis, float reach) {
			final int step = this.along(axis);
			return step > 0 ? this.source[3 + axis] : step < 0 ? this.source[axis] - reach : this.source[axis];
		}

		private float to(int axis, float reach) {
			final int step = this.along(axis);
			return step > 0 ? this.source[3 + axis] + reach : step < 0 ? this.source[axis] : this.source[3 + axis];
		}

		private boolean reaches(int axis, float plane, float reach) {
			final int step = this.along(axis);
			if (step == 0) return plane > this.source[axis] + FLAT && plane < this.source[3 + axis] - FLAT;
			if (step > 0) return plane >= this.source[3 + axis] - FLAT && plane <= this.source[3 + axis] + reach + FLAT;
			return plane <= this.source[axis] + FLAT && plane >= this.source[axis] - reach - FLAT;
		}

		private float away(int axis, float coordinate) {
			final int step = this.along(axis);
			return step > 0 ? coordinate - this.source[3 + axis] : this.source[axis] - coordinate;
		}
	}

	public record Hit(Drape drape, BlockOverlays.Cast cast) {
		public float[] uv(Direction face, float x, float y, float z) {
			final int first;
			final int second;
			if (face.getAxis() == Direction.Axis.Y) {
				first = 0;
				second = 2;
			} else {
				first = face.getAxis() == Direction.Axis.X ? 2 : 0;
				second = 1;
			}

			final boolean awayFirst = this.drape.along(first) != 0;
			final boolean awaySecond = this.drape.along(second) != 0;
			final float a = coordinate(first, x, y, z);
			final float b = coordinate(second, x, y, z);

			if (awayFirst && awaySecond) return new float[]{this.drape.away(first, a), this.drape.away(second, b)};
			if (awayFirst) return new float[]{locked(face, second, x, y, z), this.drape.away(first, a)};
			if (awaySecond) return new float[]{locked(face, first, x, y, z), this.drape.away(second, b)};
			return new float[]{locked(face, first, x, y, z), locked(face, second, x, y, z)};
		}

		private static float coordinate(int axis, float x, float y, float z) {
			return axis == 0 ? x : axis == 1 ? y : z;
		}

		private static float locked(Direction face, int axis, float x, float y, float z) {
			if (axis == 1) return 1F - y;
			return switch (face) {
				case NORTH -> 1F - x;
				case SOUTH -> x;
				case WEST -> z;
				case EAST -> 1F - z;
				case DOWN -> axis == 0 ? x : 1F - z;
				default -> axis == 0 ? x : z;
			};
		}
	}

	public record Piece(float[] rect, List<Hit> hits) {
		private Piece part(int[] axes, float fromA, float toA, float fromB, float toB) {
			final float[] rect = this.rect.clone();
			rect[axes[0]] = fromA;
			rect[3 + axes[0]] = toA;
			rect[axes[1]] = fromB;
			rect[3 + axes[1]] = toB;
			return new Piece(rect, this.hits);
		}

		private Piece with(Hit hit) {
			final List<Hit> hits = new ArrayList<>(this.hits.size() + 1);
			hits.addAll(this.hits);
			hits.add(hit);
			return new Piece(this.rect, hits);
		}
	}

	/**
	 * Casts computed per tile while one region is meshed.
	 */
	public static final class Cache {
		private final Long2ObjectOpenHashMap<List<Local>> tiles = new Long2ObjectOpenHashMap<>();

		private List<Local> of(BlockAndTintGetter level, @Nullable CellPartRenderView parts, BlockPos tile) {
			final long key = tile.asLong();
			final List<Local> cached = this.tiles.get(key);
			if (cached != null) return cached;
			final List<Local> worked = locals(level, parts, tile.immutable());
			this.tiles.put(key, worked);
			return worked;
		}
	}

	/**
	 * One cast of a tile, in that tile's coordinates.
	 *
	 * @param rect the footprint rectangle it is cast from, as {minX, minZ, maxX, maxZ}
	 * @param source the piece, as {minX, minY, minZ, maxX, maxY, maxZ}
	 */
	private record Local(
		double[] rect,
		double base,
		double top,
		int dx,
		int dy,
		int dz,
		double[] source,
		BlockOverlays.Overlay overlay,
		List<BlockOverlays.Cast> casts,
		long tile,
		@Nullable Embed part,
		BlockState caster
	) {
		private boolean reaches(int ox, int oy, int oz) {
			return Source.overlapsTile(this.rect[0], this.rect[2], this.dx, ox)
				&& Source.overlapsTile(this.base, this.top, this.dy, oy)
				&& Source.overlapsTile(this.rect[1], this.rect[3], this.dz, oz);
		}

		private Drape at(int ox, int oy, int oz) {
			final float[] source = {
				(float) (this.source[0] + ox), (float) (this.source[1] + oy), (float) (this.source[2] + oz),
				(float) (this.source[3] + ox), (float) (this.source[4] + oy), (float) (this.source[5] + oz)
			};
			return new Drape(source, this.dx, this.dy, this.dz, this.overlay, this.casts, this.tile, this.part, this.caster);
		}
	}

	private record Occupant(double from, double to, BlockOverlayFile.Across status) {}

	private record Source(
		BlockAndTintGetter level,
		@Nullable CellPartRenderView view,
		BlockPos tile,
		BlockState state,
		@Nullable Embed part,
		BlockOverlays.Overlay overlay,
		BlockState restsOn,
		VoxelShape shape,
		@Nullable List<double[]> footings,
		double offsetX,
		double offsetY,
		double offsetZ
	) {
		private @Nullable List<Local> cast(@Nullable List<Local> found) {
			if (this.shape.isEmpty()) return found;

			final double lowest = this.shape.min(Direction.Axis.Y) + this.offsetY;
			final double highest = this.shape.max(Direction.Axis.Y) + this.offsetY;
			final List<double[]> footprint = this.footings != null ? this.footings : new ArrayList<>();
			if (this.footings == null) {
				for (AABB box : this.shape.toAabbs()) {
					if (box.minY + this.offsetY > lowest + EDGE) continue;
					final double minX = Math.max(box.minX + this.offsetX, 0D);
					final double minZ = Math.max(box.minZ + this.offsetZ, 0D);
					final double maxX = Math.min(box.maxX + this.offsetX, 1D);
					final double maxZ = Math.min(box.maxZ + this.offsetZ, 1D);
					if (maxX - minX > EDGE && maxZ - minZ > EDGE) footprint.add(new double[]{minX, minZ, maxX, maxZ, lowest});
				}
			}

			for (double[] rect : footprint) {
				final double base = rect[4];
				final double top = this.footings == null ? highest : highest - (this.offsetY - base);
				for (int dx = -1; dx <= 1; dx++) {
					for (int dy = -1; dy <= 1; dy++) {
						for (int dz = -1; dz <= 1; dz++) {
							if (dx == 0 && dy == 0 && dz == 0) continue;
							final int direction = BlockOverlays.index(dx, dy, dz);
							if (!this.overlay.toward(direction)) continue;
							found = dx == 0 && dz == 0
								? this.add(found, rect, rect, base, top, dx, dy, dz, direction, BlockOverlayFile.Across.ANY, 0, 0, 0)
								: dx != 0 && dz != 0 ? this.corner(found, footprint, rect, base, top, dx, dy, dz, direction)
								: this.side(found, footprint, rect, base, top, dx, dy, dz, direction);
						}
					}
				}
			}
			return found;
		}

		static boolean overlapsTile(double min, double max, int step, int offset) {
			final double from = (step > 0 ? max : step < 0 ? min - 1D : min) + offset;
			final double to = (step > 0 ? max + 1D : step < 0 ? min : max) + offset;
			return to >= -EDGE && from <= 1D + EDGE;
		}

		private @Nullable List<Local> side(@Nullable List<Local> found, List<double[]> footprint, double[] rect, double base, double top, int dx, int dy, int dz, int direction) {
			final int normal = dx != 0 ? 0 : 1;
			final int along = 1 - normal;
			final boolean positive = (dx != 0 ? dx : dz) > 0;
			final double plane = positive ? rect[2 + normal] : rect[normal];
			List<double[]> open = new ArrayList<>(List.of(new double[]{rect[along], rect[2 + along]}));
			DoubleArrayList splits = null;
			for (double[] other : footprint) {
				if (other == rect || !crosses(other[normal], other[2 + normal], plane, positive)) continue;

				if (other[4] >= rect[4] - EDGE) {
					open = subtract(open, other[along], other[2 + along]);
				} else {
					if (splits == null) splits = new DoubleArrayList(2);
					splits.add(other[along]);
					splits.add(other[2 + along]);
				}
			}
			if (open.isEmpty()) return found;

			final List<Occupant> occupants = this.across(normal, positive, plane, base);
			final int edge = (positive ? plane >= 1D - EDGE : plane <= EDGE) ? BlockOverlays.TILE : BlockOverlays.INNER;
			for (double[] span : open) {
				final double[] cuts = new double[2 + (splits == null ? 0 : splits.size()) + occupants.size() * 2];
				int count = 0;
				cuts[count++] = span[0];
				cuts[count++] = span[1];
				if (splits != null) {
					for (int i = 0; i < splits.size(); i++) {
						final double split = splits.getDouble(i);
						if (split > span[0] + EDGE && split < span[1] - EDGE) cuts[count++] = split;
					}
				}

				for (Occupant occupant : occupants) {
					if (occupant.from() > span[0] && occupant.from() < span[1]) cuts[count++] = occupant.from();
					if (occupant.to() > span[0] && occupant.to() < span[1]) cuts[count++] = occupant.to();
				}

				Arrays.sort(cuts, 0, count);
				for (int i = 1; i < count; i++) {
					final double previous = cuts[i - 1];
					final double cut = cuts[i];
					if (cut - previous > EDGE) {
						final double middle = (previous + cut) / 2D;
						final BlockOverlayFile.Across status = status(occupants, middle);
						final int width = width(footprint, normal, positive, plane, middle, base);
						final double outX = normal == 0 ? plane + (positive ? EDGE : -EDGE) : middle;
						final double outZ = normal == 0 ? middle : plane + (positive ? EDGE : -EDGE);
						final int drop = this.overlay.measuresDrop() ? this.drop(outX, outZ, base) : 0;
						final double[] piece = rect.clone();
						piece[along] = previous;
						piece[2 + along] = cut;
						found = this.add(found, rect, piece, base, top, dx, dy, dz, direction, status, edge, width, drop);
					}
				}
			}

			return found;
		}

		private @Nullable List<Local> corner(@Nullable List<Local> found, List<double[]> footprint, double[] rect, double base, double top, int dx, int dy, int dz, int direction) {
			final double cornerX = dx > 0 ? rect[2] : rect[0];
			final double cornerZ = dz > 0 ? rect[3] : rect[1];
			for (double[] other : footprint) {
				if (other == rect) continue;
				if (inside(other, cornerX + dx * EDGE, cornerZ - dz * EDGE)
					|| inside(other, cornerX - dx * EDGE, cornerZ + dz * EDGE)
					|| inside(other, cornerX + dx * EDGE, cornerZ + dz * EDGE)) {
					return found;
				}
			}

			final double pointX = cornerX + dx * EDGE;
			final double pointZ = cornerZ + dz * EDGE;
			final BlockOverlayFile.Across status = this.at(pointX, pointZ, base);
			final boolean onTile = (dx > 0 ? cornerX >= 1D - EDGE : cornerX <= EDGE) || (dz > 0 ? cornerZ >= 1D - EDGE : cornerZ <= EDGE);
			final int width = (int) Math.round(Math.min(rect[2] - rect[0], rect[3] - rect[1]) * 16D);
			final int drop = this.overlay.measuresDrop() ? this.drop(pointX, pointZ, base) : 0;
			return this.add(found, rect, rect, base, top, dx, dy, dz, direction, status, onTile ? BlockOverlays.TILE : BlockOverlays.INNER, width, drop);
		}

		private @Nullable List<Local> add(
			@Nullable List<Local> found,
			double[] reach,
			double[] rect,
			double base,
			double top,
			int dx,
			int dy,
			int dz,
			int direction,
			BlockOverlayFile.Across status,
			int edge,
			int width,
			int drop
		) {
			List<BlockOverlays.Cast> casts = null;
			for (BlockOverlays.Cast cast : this.overlay.casts()) {
				if (!cast.toward(direction) || !cast.when().source(this.state, this.restsOn, status, edge, width, drop)) continue;

				if (casts == null) casts = new ArrayList<>(2);
				casts.add(cast);
			}

			if (casts == null) return found;

			if (found == null) found = new ArrayList<>(4);
			found.add(new Local(
				reach, base, top, dx, dy, dz, new double[]{rect[0], base, rect[1], rect[2], top, rect[3]},
				this.overlay, casts, this.tile.asLong(), this.part, this.state
			));

			return found;
		}

		private List<Occupant> across(int normal, boolean positive, double plane, double base) {
			final boolean leaves = positive ? plane >= 1D - EDGE : plane <= EDGE;
			final BlockPos beside = leaves
				? this.tile.relative(normal == 0 ? (positive ? Direction.EAST : Direction.WEST) : (positive ? Direction.SOUTH : Direction.NORTH))
				: this.tile;
			final double besidePlane = leaves ? plane + (positive ? -1D : 1D) : plane;
			final List<Occupant> occupants = new ArrayList<>();
			this.occupants(beside, normal, positive, besidePlane, base, occupants);
			if (base >= 1D - EDGE) this.occupants(beside.above(), normal, positive, besidePlane, base - 1D, occupants);
			if (base <= EDGE && this.view != null) {
				final BlockPos below = beside.below();
				final List<Embed> parts = this.view.frozenLib$getParts(below);
				final BlockState primary = parts.isEmpty() ? null : this.level.getBlockState(below);
				for (Embed part : parts) {
					if (part.offset().y > 0D) {
						this.occupy(
							this.shapeOf(primary, below, part), part.offset().x, part.offset().y, part.offset().z,
							normal, positive, besidePlane, base + 1D, this.overlay.connects(part.state()), occupants
						);
					}
				}
			}

			return occupants;
		}

		private void occupants(BlockPos at, int normal, boolean positive, double plane, double base, List<Occupant> occupants) {
			final BlockState primary = this.level.getBlockState(at);
			final boolean self = at.equals(this.tile);
			if (!(self && this.part == null)) {
				this.occupy(
					this.shapeOf(primary, at, null),
					0D,
					0D,
					0D,
					normal,
					positive,
					plane, base,
					this.overlay.connects(primary),
					occupants
				);
			}
			if (this.view == null) return;

			for (Embed part : this.view.frozenLib$getParts(at)) {
				if (self && part.equals(this.part)) continue;

				this.occupy(
					this.shapeOf(primary, at, part), part.offset().x, part.offset().y, part.offset().z,
					normal, positive, plane, base, this.overlay.connects(part.state()), occupants
				);
			}
		}

		private VoxelShape shapeOf(BlockState primary, BlockPos at, @Nullable Embed part) {
			if (part == null) {
				if (this.overlay.connects(primary)) return primary.getShape(this.level, at);
				// Fence and wall collision is 1.5 blocks tall, above where layers rest.
				final VoxelShape collision = primary.getCollisionShape(this.level, at, CollisionContext.empty());
				return collision.max(Direction.Axis.Y) > 1D + EDGE ? StepSurfaces.surface(primary) : collision;
			}

			final BlockState state = part.state();
			final VoxelShape shape = this.overlay.connects(state)
				? state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
				: state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			return StepSurfaces.cutAtOrigin(primary, part, shape);
		}

		private void occupy(
			VoxelShape shape, double offsetX, double offsetY, double offsetZ,
			int normal, boolean positive, double plane, double base, boolean connects, List<Occupant> occupants
		) {
			for (AABB box : shape.toAabbs()) {
				if (box.minY + offsetY > base + EDGE || box.maxY + offsetY <= base + EDGE) continue;

				final double near = normal == 0 ? box.minX + offsetX : box.minZ + offsetZ;
				final double far = normal == 0 ? box.maxX + offsetX : box.maxZ + offsetZ;
				if (!crosses(near, far, plane, positive)) continue;
				final double from = normal == 0 ? box.minZ + offsetZ : box.minX + offsetX;
				final double to = normal == 0 ? box.maxZ + offsetZ : box.maxX + offsetX;
				occupants.add(new Occupant(from, to, connects ? BlockOverlayFile.Across.CONNECTED : BlockOverlayFile.Across.SOLID));
			}
		}

		private BlockOverlayFile.Across at(double x, double z, double base) {
			final int tileX = (int) Math.floor(x);
			final int tileZ = (int) Math.floor(z);
			final int tileY = base >= 1D - EDGE ? 1 : 0;
			BlockOverlayFile.Across found = BlockOverlayFile.Across.OPEN;
			for (int lift = base <= EDGE ? -1 : 0; lift <= tileY; lift++) {
				final BlockPos at = this.tile.offset(tileX, lift, tileZ);
				final BlockState primary = this.level.getBlockState(at);
				final boolean self = at.equals(this.tile);
				final double localBase = base - lift;
				if (lift >= 0 && !(self && this.part == null)) {
					found = stronger(
						found,
						contains(
							this.shapeOf(primary, at, null),
							0D,
							0D,
							0D,
							x - tileX,
							localBase,
							z - tileZ
						),
						this.overlay.connects(primary))
					;
				}
				if (this.view == null) continue;

				for (Embed part : this.view.frozenLib$getParts(at)) {
					if (self && part.equals(this.part) || lift < 0 && part.offset().y <= 0D) continue;

					final boolean inside = contains(this.shapeOf(primary, at, part), part.offset().x, part.offset().y, part.offset().z, x - tileX, localBase, z - tileZ);
					found = stronger(found, inside, this.overlay.connects(part.state()));
				}
			}
			return found;
		}

		private static BlockOverlayFile.Across stronger(BlockOverlayFile.Across found, boolean inside, boolean connects) {
			if (!inside || found == BlockOverlayFile.Across.CONNECTED) return found;
			return connects ? BlockOverlayFile.Across.CONNECTED : BlockOverlayFile.Across.SOLID;
		}

		private static boolean contains(VoxelShape shape, double offsetX, double offsetY, double offsetZ, double x, double y, double z) {
			for (AABB box : shape.toAabbs()) {
				if (x > box.minX + offsetX && x < box.maxX + offsetX && z > box.minZ + offsetZ && z < box.maxZ + offsetZ
					&& box.minY + offsetY <= y + EDGE && box.maxY + offsetY > y + EDGE) {
					return true;
				}
			}

			return false;
		}

		private int drop(double x, double z, double base) {
			final int tileX = (int) Math.floor(x);
			final int tileZ = (int) Math.floor(z);
			final double localX = x - tileX;
			final double localZ = z - tileZ;
			for (int down = 0; down <= DROP_TILES; down++) {
				final BlockPos at = this.tile.offset(tileX, -down, tileZ);
				final BlockState primary = this.level.getBlockState(at);
				double highest = highestBelow(this.shapeOf(primary, at, null), 0D, 0D, localX, localZ, base + down);
				if (this.view != null) {
					for (Embed part : this.view.frozenLib$getParts(at)) {
						highest = Math.max(
							highest,
							highestBelow(this.shapeOf(primary, at, part), part.offset().x, part.offset().z, localX, localZ, base + down - part.offset().y) + part.offset().y
						);
					}
				}
				if (highest > Double.NEGATIVE_INFINITY) return (int) Math.round((base + down - highest) * 16D);
			}
			return 16 * (DROP_TILES + 1);
		}

		private static double highestBelow(VoxelShape shape, double offsetX, double offsetZ, double x, double z, double limit) {
			double highest = Double.NEGATIVE_INFINITY;
			for (AABB box : shape.toAabbs()) {
				if (x > box.minX + offsetX && x < box.maxX + offsetX && z > box.minZ + offsetZ && z < box.maxZ + offsetZ && box.maxY <= limit + EDGE) {
					highest = Math.max(highest, box.maxY);
				}
			}
			return highest;
		}
	}

	public final class Member {
		private final BlockState state;
		@Nullable private final Embed part;
		private final long tile;
		private float @Nullable [] x;
		private float @Nullable [] y;
		private float @Nullable [] z;
		private float @Nullable [] bounds;

		private Member(BlockState state, @Nullable Embed part) {
			this.state = state;
			this.part = part;
			this.tile = Drapes.this.pos.asLong();
		}

		public int color(Hit hit) {
			return hit.cast().tintColor(Drapes.this.level, Drapes.this.pos, this.state);
		}

		private boolean hiddenBySame(Direction face) {
			if (this.part != null || this.state.canOcclude()) return false;

			final BlockPos next = Drapes.this.pos.relative(face);
			final BlockState neighbor = Drapes.this.level.getBlockState(next);
			return neighbor.is(this.state.getBlock())
				&& neighbor.isCollisionShapeFullBlock(Drapes.this.level, next)
				&& this.state.isCollisionShapeFullBlock(Drapes.this.level, Drapes.this.pos);
		}

		/**
		 * @param bounds the face, as {minX, minY, minZ, maxX, maxY, maxZ}
		 * @param from the model part the face comes from, when known
		 * @return the pieces to draw the face as, or null when no overlay paints it
		 */
		public @Nullable List<Piece> pieces(Direction face, float[] bounds, @Nullable BlockStateModelPart from) {
			final int normal = face.getAxis().ordinal();
			if (bounds[3 + normal] - bounds[normal] > FLAT || this.hiddenBySame(face)) return null;

			final int[] axes = CasingClip.planeAxes(face);
			final float plane = bounds[normal];
			final int kind = BlockOverlays.face(face);
			Set<Identifier> models = null;
			List<Piece> pieces = null;
			for (Drape drape : Drapes.this.drapes) {
				if (drape.sourceTile() == this.tile && Objects.equals(drape.sourcePart(), this.part) || drape.overlay().connects(this.state)) continue;

				BlockOverlays.Cast chosen = null;
				for (BlockOverlays.Cast cast : drape.casts()) {
					if (!cast.paints(kind) || !drape.reaches(normal, plane, cast.reach())) continue;

					if (cast.when().usesModels() && models == null) models = BlockOverlays.models(from, this.state);
					if (!cast.when().target(this.state, models == null ? Set.of() : models)) continue;

					chosen = cast;
					break;
				}

				if (chosen == null || !chosen.draws()) continue;

				if (pieces == null) pieces = List.of(new Piece(bounds.clone(), List.of()));
				pieces = cut(pieces, new Hit(drape, chosen), axes);
			}
			if (pieces == null) return null;

			for (Piece piece : pieces) if (!piece.hits().isEmpty()) return pieces;

			return null;
		}

		/**
		 * @param painted receives the cast quads, drawn after all of the face's quads
		 * @return the quad cut into the pieces casts paint, or null when none paints it
		 */
		public @Nullable List<BakedQuad> apply(BakedQuad quad, @Nullable BlockStateModelPart from, List<BakedQuad> painted) {
			final Direction face = quad.direction();
			if (this.bounds == null) {
				this.x = new float[4];
				this.y = new float[4];
				this.z = new float[4];
				this.bounds = new float[6];
			}

			final float[] x = this.x;
			final float[] y = this.y;
			final float[] z = this.z;
			final float[] bounds = this.bounds;
			bounds[0] = Float.MAX_VALUE;
			bounds[1] = Float.MAX_VALUE;
			bounds[2] = Float.MAX_VALUE;
			bounds[3] = -Float.MAX_VALUE;
			bounds[4] = -Float.MAX_VALUE;
			bounds[5] = -Float.MAX_VALUE;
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
			final List<Piece> pieces = this.pieces(face, bounds, from);
			if (pieces == null || !rectangular(face, x, y, z, bounds)) return null;

			final List<float[]> rects = new ArrayList<>(pieces.size());
			for (Piece piece : pieces) rects.add(piece.rect());
			final List<BakedQuad> split = CasingClip.split(quad, rects);
			if (CellRendering.overlays() && CellRendering.baseOf(quad.materialInfo().sprite()) != null) return split;

			final boolean tracked = CastQuads.tracked();
			for (int i = 0; i < split.size(); i++) {
				final BakedQuad piece = split.get(i);
				for (Hit hit : pieces.get(i).hits()) {
					final BakedQuad cast = painted(piece, hit, hit.cast().material(piece.materialInfo().layer(), true));
					painted.add(cast);
					if (tracked) CastQuads.mark(cast, hit.drape().caster());
					final BakedQuad.MaterialInfo overlay = hit.cast().overlay(piece.materialInfo().layer(), true);
					if (overlay == null) continue;

					final BakedQuad overlaid = painted(piece, hit, overlay);
					painted.add(overlaid);
					if (tracked) CastQuads.mark(overlaid, hit.drape().caster());
				}
			}

			return split;
		}
	}
}
