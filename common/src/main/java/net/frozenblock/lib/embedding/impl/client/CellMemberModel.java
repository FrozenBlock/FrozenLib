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
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

@ClientOnly
@ApiStatus.Internal
public class CellMemberModel implements BlockStateModel {
	private static final float EDGE = 1.0E-4F;
	private static final Direction[] DIRECTIONS = Direction.values();
	protected final BlockStateModel model;
	@Nullable protected final CellOcclusion.Filter filter;
	@Nullable protected final CasingOverlay under;
	@Nullable protected final CasingOverlay casing;
	@Nullable
	protected final CasingClip clip;
	protected final boolean boundaryOnly;
	@Nullable protected final Culling culling;
	protected final boolean still;
	@Nullable protected final Lines lines;
	protected final float @Nullable [] footprint;
	@Nullable protected final Slots slots;
	@Nullable protected final Drapes.Member drapes;
	@Nullable protected final Retextures.Member textures;
	@Nullable protected final EdgeCulling.Member edges;
	@Nullable protected final BuriedQuads.Member buried;

	public CellMemberModel(BlockStateModel model, Style style) {
		this.model = model;
		this.filter = style.filter();
		this.under = style.under();
		this.casing = style.casing();
		this.clip = style.clip();
		this.boundaryOnly = style.boundaryOnly();
		this.culling = style.culling();
		this.still = style.still();
		this.lines = style.lines();
		this.footprint = style.footprint();
		this.slots = style.slots();
		this.drapes = style.drapes();
		this.textures = style.textures();
		this.edges = style.edges();
		this.buried = style.buried();
	}

	public static int side(Direction direction) {
		return 1 << direction.ordinal();
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
		final int start = output.size();
		this.model.collectParts(random, output);
		this.wrapParts(output, start);
	}

	protected final void wrapParts(List<BlockStateModelPart> output, int start) {
		for (int i = start; i < output.size(); i++) output.set(i, this.part(output.get(i)));
	}

	protected BlockStateModelPart part(BlockStateModelPart part) {
		return new Part(part, this);
	}

	@Override
	public Material.Baked particleMaterial() {
		return this.model.particleMaterial();
	}

	@Override
	public int materialFlags() {
		return this.model.materialFlags();
	}

	private @Nullable List<BakedQuad> styled(BakedQuad quad, @Nullable BlockStateModelPart part, List<BakedQuad> painted) {
		if (this.edges != null && this.edges.culls(quad)) return List.of();

		final List<BakedQuad> textured = this.textures == null ? null : this.textures.apply(quad);
		if (textured == null) return this.decorated(quad, part, painted);

		final List<BakedQuad> drawn = new ArrayList<>(textured.size());
		for (BakedQuad piece : textured) {
			final List<BakedQuad> decorated = this.decorated(piece, part, painted);
			if (decorated == null) {
				drawn.add(piece);
			} else {
				drawn.addAll(decorated);
			}
		}

		return drawn;
	}

	private @Nullable List<BakedQuad> decorated(BakedQuad quad, @Nullable BlockStateModelPart part, List<BakedQuad> painted) {
		final List<BakedQuad> finished = this.finished(quad);
		if (this.drapes == null) return finished;

		if (finished == null) return this.draped(quad, part, painted);

		List<BakedQuad> draped = null;
		for (int i = 0; i < finished.size(); i++) {
			final List<BakedQuad> pieces = this.draped(finished.get(i), part, painted);
			if (pieces == null) {
				if (draped != null) draped.add(finished.get(i));
				continue;
			}

			if (draped == null) draped = new ArrayList<>(finished.subList(0, i));
			draped.addAll(pieces);
		}

		return draped == null ? finished : draped;
	}

	private @Nullable List<BakedQuad> draped(BakedQuad quad, @Nullable BlockStateModelPart part, List<BakedQuad> painted) {
		final int from = painted.size();
		final List<BakedQuad> pieces = this.drapes.apply(quad, part, painted);
		if (pieces == null) return null;

		if (this.buried != null && painted.size() > from) {
			final List<BakedQuad> exposed = this.exposed(new ArrayList<>(painted.subList(from, painted.size())));
			painted.subList(from, painted.size()).clear();
			painted.addAll(exposed);
		}

		return this.exposed(pieces);
	}

	private @Nullable List<BakedQuad> finished(BakedQuad quad) {
		final List<BakedQuad> drawn = this.shaped(quad);
		if (!this.still && this.lines == null) return drawn;

		if (drawn == null) {
			final BakedQuad finished = this.finish(quad);
			return finished == quad ? null : List.of(finished);
		}

		final List<BakedQuad> finished = new ArrayList<>(drawn.size());
		for (BakedQuad piece : drawn) finished.add(this.finish(piece));
		return finished;
	}

	private BakedQuad finish(BakedQuad quad) {
		final BakedQuad still = this.still ? StillSprites.still(quad) : quad;
		return this.lines == null ? still : this.lines.apply(still);
	}

	private @Nullable List<BakedQuad> shaped(BakedQuad quad) {
		if (this.footprint != null) {
			final BakedQuad clamped = CasingClip.clamp(quad, this.footprint);
			if (clamped == null) return List.of();

			final List<BakedQuad> pieces = this.unclamped(clamped);
			return pieces == null ? List.of(clamped) : pieces;
		}

		return this.unclamped(quad);
	}

	private @Nullable List<BakedQuad> unclamped(BakedQuad quad) {
		final Vector3fc a = quad.position0();
		final Vector3fc b = quad.position1();
		final Vector3fc c = quad.position2();
		final Vector3fc d = quad.position3();
		final float minX = Math.min(Math.min(a.x(), b.x()), Math.min(c.x(), d.x()));
		final float minY = Math.min(Math.min(a.y(), b.y()), Math.min(c.y(), d.y()));
		final float minZ = Math.min(Math.min(a.z(), b.z()), Math.min(c.z(), d.z()));
		final float maxX = Math.max(Math.max(a.x(), b.x()), Math.max(c.x(), d.x()));
		final float maxY = Math.max(Math.max(a.y(), b.y()), Math.max(c.y(), d.y()));
		final float maxZ = Math.max(Math.max(a.z(), b.z()), Math.max(c.z(), d.z()));

		if (this.buried != null && this.buried.hides(quad.direction(), minX, minY, minZ, maxX, maxY, maxZ)) return List.of();
		if (this.slots != null && !this.slots.keeps((minX + maxX) / 2F, (minZ + maxZ) / 2F)) return List.of();
		if (this.filter != null && CellOcclusion.hidden(this.filter, quad.direction(), minX, minY, minZ, maxX, maxY, maxZ)) return List.of();
		if (this.boundaryOnly && !CasingClip.onCellFace(quad.direction(), minX, minY, minZ, maxX, maxY, maxZ)) return List.of();
		if (this.under != null && this.under.underlays(quad.direction(), minX, minY, minZ, maxX, maxY, maxZ)) return List.of(CasingOverlay.underlay(quad));

		if (this.filter != null && this.casing == null && this.clip == null) {
			final List<float[]> uncovered = CellOcclusion.visible(this.filter, quad.direction(), minX, minY, minZ, maxX, maxY, maxZ);
			if (uncovered != null) return uncovered.isEmpty() ? List.of() : this.exposed(CasingClip.split(quad, uncovered));
		}

		final List<float[]> visible = this.casing != null
			? this.casing.pieces(quad.direction(), minX, minY, minZ, maxX, maxY, maxZ, this.clip)
			: this.clip == null ? null : this.clip.visible(quad.direction(), minX, minY, minZ, maxX, maxY, maxZ);
		if (visible == null) return null;

		return visible.isEmpty() ? List.of() : this.exposed(CasingClip.split(quad, visible));
	}

	private List<BakedQuad> exposed(List<BakedQuad> pieces) {
		if (this.buried == null) return pieces;
		List<BakedQuad> exposed = null;
		for (int i = 0; i < pieces.size(); i++) {
			final boolean hidden = this.buried.hides(pieces.get(i));
			if (hidden && exposed == null) exposed = new ArrayList<>(pieces.subList(0, i));
			if (!hidden && exposed != null) exposed.add(pieces.get(i));
		}
		return exposed == null ? pieces : exposed;
	}

	public record Style(
		@Nullable CellOcclusion.Filter filter,
		@Nullable CasingOverlay under,
		@Nullable CasingOverlay casing,
		@Nullable CasingClip clip,
		boolean boundaryOnly,
		@Nullable Culling culling,
		boolean still,
		@Nullable Lines lines,
		float @Nullable [] footprint,
		@Nullable Slots slots,
		@Nullable Drapes.Member drapes,
		@Nullable Retextures.Member textures,
		@Nullable EdgeCulling.Member edges,
		@Nullable BuriedQuads.Member buried
	) {
		public static final Style NONE = new Style(null, null, null, null, false, null, false, null, null, null, null, null, null, null);

		public Style(
			@Nullable CellOcclusion.Filter filter,
			@Nullable CasingOverlay under,
			@Nullable CasingOverlay casing,
			@Nullable CasingClip clip,
			boolean boundaryOnly,
			@Nullable Culling culling,
			boolean still,
			@Nullable Lines lines
		) {
			this(filter, under, casing, clip, boundaryOnly, culling, still, lines, null, null, null, null, null, null);
		}

		public static Style filtered(@Nullable CellOcclusion.Filter filter) {
			return filter == null ? NONE : new Style(filter, null, null, null, false, null, false, null);
		}

		public Style underlaid(@Nullable CasingOverlay under) {
			return under == this.under ? this : new Style(
				this.filter, under, this.casing, this.clip, this.boundaryOnly, this.culling, this.still,
				this.lines, this.footprint, this.slots, this.drapes, this.textures, this.edges, this.buried
			);
		}

		public Style cased(@Nullable CasingOverlay casing, @Nullable CasingClip clip) {
			return new Style(
				this.filter, this.under, casing, clip, this.boundaryOnly, this.culling, this.still,
				this.lines, this.footprint, this.slots, this.drapes, this.textures, this.edges, this.buried
			);
		}

		public Style culled(Culling culling) {
			return new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, culling, this.still,
				this.lines, this.footprint, this.slots, this.drapes, this.textures, this.edges, this.buried
			);
		}

		public Style stilled(boolean still) {
			return still == this.still ? this : new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, this.culling, still,
				this.lines, this.footprint, this.slots, this.drapes, this.textures, this.edges, this.buried
			);
		}

		public Style lined(@Nullable Lines lines) {
			return lines == this.lines ? this : new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, this.culling, this.still,
				lines, this.footprint, this.slots, this.drapes, this.textures, this.edges, this.buried
			);
		}

		/**
		 * @param footprint the area to clamp quads into, as {minX, minZ, maxX, maxZ}, or {minX, minZ, maxX, maxZ, floor} to also lower
		 * what stands at 0 to the floor
		 */
		public Style footprinted(float @Nullable [] footprint) {
			return new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, this.culling, this.still,
				this.lines, footprint, this.slots, this.drapes, this.textures, this.edges, this.buried
			);
		}

		public Style slotted(@Nullable Slots slots) {
			return new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, this.culling, this.still,
				this.lines, this.footprint, slots, this.drapes, this.textures, this.edges, this.buried
			);
		}

		public Style draped(@Nullable Drapes.Member drapes) {
			return drapes == this.drapes ? this : new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, this.culling, this.still,
				this.lines, this.footprint, this.slots, drapes, this.textures, this.edges, this.buried
			);
		}

		public Style retextured(@Nullable Retextures.Member textures) {
			return textures == this.textures ? this : new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, this.culling, this.still,
				this.lines, this.footprint, this.slots, this.drapes, textures, this.edges, this.buried
			);
		}

		public Style edged(@Nullable EdgeCulling.Member edges) {
			return edges == this.edges ? this : new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, this.culling, this.still,
				this.lines, this.footprint, this.slots, this.drapes, this.textures, edges, this.buried
			);
		}

		public Style buried(@Nullable BuriedQuads.Member buried) {
			return buried == this.buried ? this : new Style(
				this.filter, this.under, this.casing, this.clip, this.boundaryOnly, this.culling, this.still,
				this.lines, this.footprint, this.slots, this.drapes, this.textures, this.edges, buried
			);
		}

		public boolean changes() {
			return this.filter != null || this.under != null || this.casing != null || this.clip != null || this.boundaryOnly
				|| this.culling != null || this.still || this.lines != null || this.footprint != null || this.slots != null
				|| this.drapes != null || this.textures != null || this.edges != null || this.buried != null;
		}
	}

	/**
	 * @param centers the x and z of each slot, in pairs
	 * @param kept the slots whose quads are drawn, as bits
	 */
	public record Slots(float[] centers, int kept) {
		public boolean keeps(float x, float z) {
			int nearest = -1;
			float closest = Float.MAX_VALUE;
			for (int i = 0; i < this.centers.length / 2; i++) {
				final float dx = this.centers[i * 2] - x;
				final float dz = this.centers[i * 2 + 1] - z;
				final float distance = dx * dx + dz * dz;
				if (distance < closest) {
					closest = distance;
					nearest = i;
				}
			}
			return nearest < 0 || (this.kept & 1 << nearest) != 0;
		}
	}

	public record Lines(float[] risers, float ramp) {
		private static final float BASE = 1F / 16F;
		private static final float NEAR = 1F / 16F + EDGE;

		public static float[] noRisers() {
			return new float[]{1F, 1F, 1F, 1F};
		}

		public boolean transform(float[] x, float[] y, float[] z, float[] u, float[] v) {
			boolean changed = false;
			if (this.ramp < 1F) {
				for (int i = 0; i < 4; i++) {
					if (y[i] > BASE) {
						y[i] = BASE + (y[i] - BASE) * this.ramp;
						changed = true;
					}
				}
			}
			for (Direction direction : Direction.Plane.HORIZONTAL) {
				final float height = this.risers[direction.get2DDataValue()];
				if (height < 1F && riser(direction, x, y, z)) changed |= clip(height, x, y, z, u, v);
			}
			return changed;
		}

		private static boolean riser(Direction direction, float[] x, float[] y, float[] z) {
			float low = Float.MAX_VALUE;
			float high = -Float.MAX_VALUE;
			for (int i = 0; i < 4; i++) {
				final float across = direction.getAxis() == Direction.Axis.X ? x[i] : z[i];
				final float depth = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1F - across : across;
				if (depth > NEAR) return false;

				low = Math.min(low, y[i]);
				high = Math.max(high, y[i]);
			}
			return low < BASE && high > 1F - BASE;
		}

		private static boolean clip(float height, float[] x, float[] y, float[] z, float[] u, float[] v) {
			boolean changed = false;
			for (int i = 0; i < 4; i++) {
				if (y[i] <= height) continue;

				for (int j = 0; j < 4; j++) {
					if (y[j] > height || Math.abs(x[j] - x[i]) > EDGE || Math.abs(z[j] - z[i]) > EDGE) continue;

					final float t = (height - y[j]) / (y[i] - y[j]);
					u[i] = u[j] + (u[i] - u[j]) * t;
					v[i] = v[j] + (v[i] - v[j]) * t;
					y[i] = height;
					changed = true;
					break;
				}
			}

			return changed;
		}

		public BakedQuad apply(BakedQuad quad) {
			final float[] x = new float[4];
			final float[] y = new float[4];
			final float[] z = new float[4];
			final float[] u = new float[4];
			final float[] v = new float[4];
			for (int i = 0; i < 4; i++) {
				final Vector3fc position = quad.position(i);
				x[i] = position.x();
				y[i] = position.y();
				z[i] = position.z();
				u[i] = UVPair.unpackU(quad.packedUV(i));
				v[i] = UVPair.unpackV(quad.packedUV(i));
			}

			if (!this.transform(x, y, z, u, v)) return quad;

			return new BakedQuad(
				new Vector3f(x[0], y[0], z[0]),
				new Vector3f(x[1], y[1], z[1]),
				new Vector3f(x[2], y[2], z[2]),
				new Vector3f(x[3], y[3], z[3]),
				UVPair.pack(u[0], v[0]),
				UVPair.pack(u[1], v[1]),
				UVPair.pack(u[2], v[2]),
				UVPair.pack(u[3], v[3]),
				quad.direction(),
				quad.materialInfo()
			);
		}
	}

	public record Culling(Vec3 offset, VoxelShape[] neighborFaces, int skipped) {
		/**
		 * Moves the quads by the part of the offset under a whole tile, where the platform leaves vertices in place.
		 */
		public List<BakedQuad> shifted(List<BakedQuad> quads) {
			if (CellMemberModels.movesVertices()) return quads;

			final Vec3 tiles = CellTesselator.tiles(this.offset);
			final float x = (float) (this.offset.x - tiles.x);
			final float y = (float) (this.offset.y - tiles.y);
			final float z = (float) (this.offset.z - tiles.z);
			if (Math.abs(x) < EDGE && Math.abs(y) < EDGE && Math.abs(z) < EDGE) return quads;

			final List<BakedQuad> shifted = new ArrayList<>(quads.size());
			for (BakedQuad quad : quads) {
				shifted.add(new BakedQuad(
					new Vector3f(quad.position0()).add(x, y, z),
					new Vector3f(quad.position1()).add(x, y, z),
					new Vector3f(quad.position2()).add(x, y, z),
					new Vector3f(quad.position3()).add(x, y, z),
					quad.packedUV(0),
					quad.packedUV(1),
					quad.packedUV(2),
					quad.packedUV(3),
					quad.direction(),
					quad.materialInfo()
				));
			}
			return shifted;
		}

		public boolean visible(Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
			final Direction.Axis axis = face.getAxis();
			final boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			final double plane = (positive ? axis.choose(maxX, maxY, maxZ) : axis.choose(minX, minY, minZ)) + this.offset.get(axis);
			if (Math.abs(plane - (positive ? 1D : 0D)) > EDGE) return true;
			if ((this.skipped & side(face)) != 0) return false;

			final VoxelShape occluder = this.neighborFaces[face.ordinal()];
			if (occluder.isEmpty()) return true;

			final double x0 = axis == Direction.Axis.X ? 0D : minX + this.offset.x;
			final double y0 = axis == Direction.Axis.Y ? 0D : minY + this.offset.y;
			final double z0 = axis == Direction.Axis.Z ? 0D : minZ + this.offset.z;
			final double x1 = axis == Direction.Axis.X ? 1D : maxX + this.offset.x;
			final double y1 = axis == Direction.Axis.Y ? 1D : maxY + this.offset.y;
			final double z1 = axis == Direction.Axis.Z ? 1D : maxZ + this.offset.z;
			if (x0 < -EDGE || y0 < -EDGE || z0 < -EDGE || x1 > 1D + EDGE || y1 > 1D + EDGE || z1 > 1D + EDGE) return true;
			if (x1 - x0 <= EDGE || y1 - y0 <= EDGE || z1 - z0 <= EDGE) return true;

			return Shapes.joinIsNotEmpty(
				Shapes.box(Math.max(x0, 0D), Math.max(y0, 0D), Math.max(z0, 0D), Math.min(x1, 1D), Math.min(y1, 1D), Math.min(z1, 1D)),
				occluder,
				BooleanOp.ONLY_FIRST
			);
		}
	}

	protected static class Part implements BlockStateModelPart {
		protected final BlockStateModelPart part;
		private final CellMemberModel model;

		protected Part(BlockStateModelPart part, CellMemberModel model) {
			this.part = part;
			this.model = model;
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable Direction direction) {
			final Culling culling = this.model.culling;
			if (this.model.drapes != null) CastQuads.clear();
			final List<BakedQuad> painted = this.model.drapes == null ? List.of() : new ArrayList<>();

			if (culling != null) {
				if (direction != null) return List.of();

				final List<BakedQuad> kept = new ArrayList<>();
				this.keep(this.part.getQuads(null), kept, painted);
				for (Direction face : DIRECTIONS) {
					final boolean clamped = this.model.footprint != null && face.getAxis() != Direction.Axis.Y;
					for (BakedQuad quad : this.part.getQuads(face)) {
						final Vector3fc a = quad.position0();
						final Vector3fc b = quad.position1();
						final Vector3fc c = quad.position2();
						final Vector3fc d = quad.position3();
						if (clamped || culling.visible(
							face,
							Math.min(Math.min(a.x(), b.x()), Math.min(c.x(), d.x())),
							Math.min(Math.min(a.y(), b.y()), Math.min(c.y(), d.y())),
							Math.min(Math.min(a.z(), b.z()), Math.min(c.z(), d.z())),
							Math.max(Math.max(a.x(), b.x()), Math.max(c.x(), d.x())),
							Math.max(Math.max(a.y(), b.y()), Math.max(c.y(), d.y())),
							Math.max(Math.max(a.z(), b.z()), Math.max(c.z(), d.z()))
						)) {
							this.keep(quad, kept, painted);
						}
					}
				}

				kept.addAll(painted);
				return culling.shifted(kept);
			}

			final List<BakedQuad> quads = this.part.getQuads(direction);
			List<BakedQuad> kept = null;
			for (int i = 0; i < quads.size(); i++) {
				final BakedQuad quad = quads.get(i);
				final List<BakedQuad> drawn = this.model.styled(quad, this.part, painted);
				if (drawn == null) {
					if (kept != null) kept.add(quad);
					continue;
				}

				if (kept == null) kept = new ArrayList<>(quads.subList(0, i));
				kept.addAll(drawn);
			}

			if (painted.isEmpty()) return kept == null ? quads : kept;

			if (kept == null) kept = new ArrayList<>(quads);
			kept.addAll(painted);
			return kept;
		}

		private void keep(List<BakedQuad> quads, List<BakedQuad> kept, List<BakedQuad> painted) {
			for (BakedQuad quad : quads) this.keep(quad, kept, painted);
		}

		private void keep(BakedQuad quad, List<BakedQuad> kept, List<BakedQuad> painted) {
			final List<BakedQuad> drawn = this.model.styled(quad, this.part, painted);
			if (drawn == null) {
				kept.add(quad);
			} else {
				kept.addAll(drawn);
			}
		}

		@Override
		public boolean useAmbientOcclusion() {
			return this.part.useAmbientOcclusion();
		}

		@Override
		public Material.Baked particleMaterial() {
			return this.part.particleMaterial();
		}

		@Override
		public int materialFlags() {
			return this.part.materialFlags();
		}
	}
}
