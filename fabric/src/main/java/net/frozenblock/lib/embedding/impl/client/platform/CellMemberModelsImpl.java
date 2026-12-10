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

package net.frozenblock.lib.embedding.impl.client.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.client.renderer.v1.sprite.FabricTextureAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.sprite.SpriteFinder;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.impl.client.BuriedQuads;
import net.frozenblock.lib.embedding.impl.client.CasingClip;
import net.frozenblock.lib.embedding.impl.client.CasingOverlay;
import net.frozenblock.lib.embedding.impl.client.CellMemberModel;
import net.frozenblock.lib.embedding.impl.client.CellOcclusion;
import net.frozenblock.lib.embedding.impl.client.Drapes;
import net.frozenblock.lib.embedding.impl.client.Retextures;
import net.frozenblock.lib.embedding.impl.client.ShaderBlockIds;
import net.frozenblock.lib.embedding.impl.client.StillSprites;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.client.renderer.block.dispatch.multipart.MultiPartModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public final class CellMemberModelsImpl {

	public static BlockStateModel wrap(BlockStateModel model, CellMemberModel.Style style) {
		return new FabricCellMemberModel(model, style, Vec3.ZERO);
	}

	public static BlockStateModel moved(BlockStateModel model, CellMemberModel.Style style, Vec3 offset) {
		return new FabricCellMemberModel(model, style, offset);
	}

	public static boolean movesVertices() {
		return true;
	}

	private static boolean vanilla(BlockStateModel model) {
		return model instanceof SingleVariant || model instanceof WeightedVariants || model instanceof MultiPartModel;
	}

	private static SpriteFinder sprites() {
		return ((FabricTextureAtlas) Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS)).spriteFinder();
	}

	private static void bake(MutableQuadView quad, BakedQuad.MaterialInfo info) {
		final int emission = info.lightEmission();
		quad.emissive(emission >= LightEngine.MAX_LEVEL);
		final int light = emission > 0 && emission < LightEngine.MAX_LEVEL ? LightCoordsUtil.pack(emission, emission) : 0;
		for (int vertex = 0; vertex < 4; vertex++) quad.lightmap(vertex, light);
		if (info.shadeDirectionOverride() != null) quad.shadeDirectionOverride(info.shadeDirectionOverride());
	}

	private static final class FabricCellMemberModel extends CellMemberModel {
		private final float offsetX;
		private final float offsetY;
		private final float offsetZ;

		private FabricCellMemberModel(BlockStateModel model, Style style, Vec3 offset) {
			super(model, style);
			this.offsetX = (float) offset.x;
			this.offsetY = (float) offset.y;
			this.offsetZ = (float) offset.z;
		}

		@Override
		public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<@Nullable Direction> cullTest) {
			final Pieces pieces = this.clip == null && this.casing == null && this.filter == null ? null : new Pieces();
			final Draped draped = this.drapes == null ? null : new Draped(this.drapes, this.buried);
			final Tiles tiles = this.textures == null ? null : new Tiles(this.textures);
			final SpriteFinder finder = this.still ? sprites() : null;
			emitter.pushTransform(quad -> this.edge(quad)
				&& (tiles == null || tiles.take(quad))
				&& this.keep(quad, pieces)
				&& this.still(quad, finder)
				&& this.lines(quad)
				&& this.move(quad)
				&& (draped == null || draped.take(quad))
			);
			try {
				final Predicate<@Nullable Direction> test = this.culling == null ? cullTest : direction -> false;
				if (draped != null && vanilla(this.model)) {
					draped.emitParts(this.model, emitter, state, random, test);
				} else {
					this.model.emitQuads(emitter, level, pos, state, random, test);
				}
			} finally {
				emitter.popTransform();
			}
			if (tiles != null && tiles.pending()) {
				emitter.pushTransform(quad -> this.keep(quad, pieces)
					&& this.still(quad, finder)
					&& this.lines(quad)
					&& this.move(quad)
					&& (draped == null || draped.take(quad))
				);
				try {
					tiles.emit(emitter);
				} finally {
					emitter.popTransform();
				}
			}
			if (pieces != null) {
				emitter.pushTransform(quad -> this.exposed(quad)
					&& this.still(quad, finder)
					&& this.lines(quad)
					&& this.move(quad)
					&& (draped == null || draped.take(quad))
				);
				try {
					pieces.emit(emitter);
				} finally {
					emitter.popTransform();
				}
			}
			if (draped != null) draped.emit(emitter, level, pos, state);
		}

		@Override
		public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
			return this.model.particleMaterial(level, pos, state);
		}

		@Override
		public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
			return this.model.materialFlags(level, pos, state, random);
		}

		private boolean edge(MutableQuadView quad) {
			if (this.edges == null) return true;
			final Direction face = quad.lightFace();
			if (!this.edges.tests(face)) return true;
			return !this.edges.culls(
				face,
				Math.min(Math.min(quad.x(0), quad.x(1)), Math.min(quad.x(2), quad.x(3))),
				Math.min(Math.min(quad.y(0), quad.y(1)), Math.min(quad.y(2), quad.y(3))),
				Math.min(Math.min(quad.z(0), quad.z(1)), Math.min(quad.z(2), quad.z(3))),
				Math.max(Math.max(quad.x(0), quad.x(1)), Math.max(quad.x(2), quad.x(3))),
				Math.max(Math.max(quad.y(0), quad.y(1)), Math.max(quad.y(2), quad.y(3))),
				Math.max(Math.max(quad.z(0), quad.z(1)), Math.max(quad.z(2), quad.z(3)))
			);
		}

		private boolean exposed(MutableQuadView quad) {
			if (this.buried == null) return true;
			return !this.buried.hides(
				quad.lightFace(),
				Math.min(Math.min(quad.x(0), quad.x(1)), Math.min(quad.x(2), quad.x(3))),
				Math.min(Math.min(quad.y(0), quad.y(1)), Math.min(quad.y(2), quad.y(3))),
				Math.min(Math.min(quad.z(0), quad.z(1)), Math.min(quad.z(2), quad.z(3))),
				Math.max(Math.max(quad.x(0), quad.x(1)), Math.max(quad.x(2), quad.x(3))),
				Math.max(Math.max(quad.y(0), quad.y(1)), Math.max(quad.y(2), quad.y(3))),
				Math.max(Math.max(quad.z(0), quad.z(1)), Math.max(quad.z(2), quad.z(3)))
			);
		}

		private boolean keep(MutableQuadView quad, @Nullable Pieces pieces) {
			if (this.footprint != null && !this.clampToFootprint(quad)) return false;
			float minX = quad.x(0);
			float minY = quad.y(0);
			float minZ = quad.z(0);
			float maxX = minX;
			float maxY = minY;
			float maxZ = minZ;
			for (int i = 1; i < 4; i++) {
				minX = Math.min(minX, quad.x(i));
				minY = Math.min(minY, quad.y(i));
				minZ = Math.min(minZ, quad.z(i));
				maxX = Math.max(maxX, quad.x(i));
				maxY = Math.max(maxY, quad.y(i));
				maxZ = Math.max(maxZ, quad.z(i));
			}
			final Direction face = quad.lightFace();
			if (this.buried != null && this.buried.hides(face, minX, minY, minZ, maxX, maxY, maxZ)) return false;
			final Direction cullFace = quad.cullFace();
			if (this.culling != null && cullFace != null) {
				if (!this.culling.visible(cullFace, minX, minY, minZ, maxX, maxY, maxZ)) return false;
				quad.cullFace(null);
			}
			if (this.slots != null && !this.slots.keeps((minX + maxX) / 2F, (minZ + maxZ) / 2F)) return false;
			if (this.filter != null && CellOcclusion.hidden(this.filter, face, minX, minY, minZ, maxX, maxY, maxZ)) return false;
			if (this.boundaryOnly && !CasingClip.onCellFace(face, minX, minY, minZ, maxX, maxY, maxZ)) return false;
			if (this.under != null && this.under.underlays(face, minX, minY, minZ, maxX, maxY, maxZ)) {
				final int axis = face.getAxis().ordinal();
				final float plane = CasingOverlay.plane(face);
				for (int i = 0; i < 4; i++) {
					quad.pos(i, axis == 0 ? plane : quad.x(i), axis == 1 ? plane : quad.y(i), axis == 2 ? plane : quad.z(i));
				}
				quad.chunkLayer(ChunkSectionLayer.TRANSLUCENT);
				return true;
			}
			if (this.filter != null && this.casing == null && this.clip == null) {
				final List<float[]> uncovered = CellOcclusion.visible(this.filter, face, minX, minY, minZ, maxX, maxY, maxZ);
				if (uncovered != null) return !uncovered.isEmpty() && pieces.split(quad, face, uncovered) && this.exposed(quad);
			}
			if (this.casing == null && this.clip == null) return true;

			final List<float[]> visible = this.casing != null
				? this.casing.pieces(face, minX, minY, minZ, maxX, maxY, maxZ, this.clip)
				: this.clip.visible(face, minX, minY, minZ, maxX, maxY, maxZ);
			if (visible == null) return true;
			if (visible.isEmpty()) return false;
			return pieces.split(quad, face, visible) && this.exposed(quad);
		}

		private boolean clampToFootprint(MutableQuadView quad) {
			final Direction face = quad.lightFace();
			final Direction.Axis axis = face.getAxis();
			final int[] axes = CasingClip.planeAxes(face);
			float minA = Float.MAX_VALUE;
			float maxA = -Float.MAX_VALUE;
			float minB = Float.MAX_VALUE;
			float maxB = -Float.MAX_VALUE;
			for (int i = 0; i < 4; i++) {
				minA = Math.min(minA, coordinate(quad, i, axes[0]));
				maxA = Math.max(maxA, coordinate(quad, i, axes[0]));
				minB = Math.min(minB, coordinate(quad, i, axes[1]));
				maxB = Math.max(maxB, coordinate(quad, i, axes[1]));
			}
			final float[] cornerU = new float[4];
			final float[] cornerV = new float[4];
			final float midA = (minA + maxA) / 2F;
			final float midB = (minB + maxB) / 2F;
			for (int i = 0; i < 4; i++) {
				final int corner = (coordinate(quad, i, axes[0]) > midA ? 1 : 0) | (coordinate(quad, i, axes[1]) > midB ? 2 : 0);
				cornerU[corner] = quad.u(i);
				cornerV[corner] = quad.v(i);
			}

			for (int i = 0; i < 4; i++) {
				final float x = Math.clamp(quad.x(i), this.footprint[0], this.footprint[2]);
				final float z = Math.clamp(quad.z(i), this.footprint[1], this.footprint[3]);
				quad.pos(i, x, quad.y(i), z);
			}
			float newMinA = Float.MAX_VALUE;
			float newMaxA = -Float.MAX_VALUE;
			float newMinB = Float.MAX_VALUE;
			float newMaxB = -Float.MAX_VALUE;
			for (int i = 0; i < 4; i++) {
				final float a = coordinate(quad, i, axes[0]);
				final float b = coordinate(quad, i, axes[1]);
				newMinA = Math.min(newMinA, a);
				newMaxA = Math.max(newMaxA, a);
				newMinB = Math.min(newMinB, b);
				newMaxB = Math.max(newMaxB, b);
				final float s = maxA - minA < 1.0E-4F ? 0F : (a - minA) / (maxA - minA);
				final float t = maxB - minB < 1.0E-4F ? 0F : (b - minB) / (maxB - minB);
				quad.uv(i, CasingClip.bilinear(cornerU, s, t), CasingClip.bilinear(cornerV, s, t));
			}
			final boolean kept = newMaxA - newMinA > 1.0E-4F && newMaxB - newMinB > 1.0E-4F;
			if (kept && axis != Direction.Axis.Y && quad.cullFace() != null) quad.cullFace(null);
			if (kept && this.footprint.length > 4 && this.footprint[4] > 1.0E-4F) {
				for (int i = 0; i < 4; i++) quad.pos(i, quad.x(i), quad.y(i) - this.footprint[4], quad.z(i));
			}
			return kept;
		}

		private static float coordinate(MutableQuadView quad, int vertex, int axis) {
			return axis == 0 ? quad.x(vertex) : axis == 1 ? quad.y(vertex) : quad.z(vertex);
		}

		private boolean move(MutableQuadView quad) {
			if (this.offsetX == 0F && this.offsetY == 0F && this.offsetZ == 0F) return true;
			for (int i = 0; i < 4; i++) quad.pos(i, quad.x(i) + this.offsetX, quad.y(i) + this.offsetY, quad.z(i) + this.offsetZ);
			return true;
		}

		private boolean lines(MutableQuadView quad) {
			if (this.lines == null) return true;

			final float[] x = new float[4];
			final float[] y = new float[4];
			final float[] z = new float[4];
			final float[] u = new float[4];
			final float[] v = new float[4];
			for (int i = 0; i < 4; i++) {
				x[i] = quad.x(i);
				y[i] = quad.y(i);
				z[i] = quad.z(i);
				u[i] = quad.u(i);
				v[i] = quad.v(i);
			}
			if (!this.lines.transform(x, y, z, u, v)) return true;
			for (int i = 0; i < 4; i++) {
				quad.pos(i, x[i], y[i], z[i]);
				quad.uv(i, u[i], v[i]);
			}
			return true;
		}

		private boolean still(MutableQuadView quad, @Nullable SpriteFinder finder) {
			if (finder == null || quad.atlas() != QuadAtlas.BLOCK) return true;

			final TextureAtlasSprite sprite = finder.find(quad);
			final TextureAtlasSprite still = StillSprites.still(sprite);
			if (still == null) return true;

			for (int i = 0; i < 4; i++) quad.uv(i, StillSprites.u(sprite, still, quad.u(i)), StillSprites.v(sprite, still, quad.v(i)));
			return true;
		}
	}

	private static final class Draped {
		private final Drapes.Member drapes;
		@Nullable
		private final BuriedQuads.Member buried;
		private final List<MutableMesh> quads = new ArrayList<>();
		private final List<List<Drapes.Piece>> pieces = new ArrayList<>();
		private final List<Boolean> overlays = new ArrayList<>();
		private final float[] x = new float[4];
		private final float[] y = new float[4];
		private final float[] z = new float[4];
		private final float[] bounds = new float[6];
		@Nullable
		private BlockStateModelPart part;

		private Draped(Drapes.Member drapes, @Nullable BuriedQuads.Member buried) {
			this.drapes = drapes;
			this.buried = buried;
		}

		private void emitParts(BlockStateModel model, QuadEmitter emitter, BlockState state, RandomSource random, Predicate<@Nullable Direction> cullTest) {
			final boolean forceOpaque = ModelBlockRenderer.forceOpaque(Minecraft.getInstance().options.cutoutLeaves().get(), state);
			if (forceOpaque) {
				emitter.pushTransform(quad -> {
					quad.chunkLayer(ChunkSectionLayer.SOLID);
					return true;
				});
			}
			try {
				final List<BlockStateModelPart> parts = new ArrayList<>();
				model.collectParts(random, parts);
				for (BlockStateModelPart part : parts) {
					this.part = part;
					part.emitQuads(emitter, cullTest);
				}
			} finally {
				this.part = null;
				if (forceOpaque) emitter.popTransform();
			}
		}

		private boolean take(MutableQuadView quad) {
			final Direction face = quad.lightFace();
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
				x[i] = quad.x(i);
				y[i] = quad.y(i);
				z[i] = quad.z(i);
				bounds[0] = Math.min(bounds[0], x[i]);
				bounds[1] = Math.min(bounds[1], y[i]);
				bounds[2] = Math.min(bounds[2], z[i]);
				bounds[3] = Math.max(bounds[3], x[i]);
				bounds[4] = Math.max(bounds[4], y[i]);
				bounds[5] = Math.max(bounds[5], z[i]);
			}
			final List<Drapes.Piece> pieces = this.drapes.pieces(face, bounds, this.part);
			if (pieces == null || !Drapes.rectangular(face, x, y, z, bounds)) return true;
			final List<Drapes.Piece> found = this.buried == null ? pieces : new ArrayList<>(pieces.size());
			if (this.buried != null) {
				for (Drapes.Piece piece : pieces) {
					final float[] rect = piece.rect();
					if (!this.buried.hides(face, rect[0], rect[1], rect[2], rect[3], rect[4], rect[5])) found.add(piece);
				}
			}
			if (found.isEmpty()) return false;

			final MutableMesh copy = Renderer.get().mutableMesh();
			copy.emitter().copyFrom(quad).emit();
			this.quads.add(copy);
			this.pieces.add(found);
			this.overlays.add(quad.atlas() == QuadAtlas.BLOCK && CellRendering.overlays() && CellRendering.baseOf(sprites().find(quad)) != null);
			return false;
		}

		private void emit(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state) {
			for (int i = 0; i < this.quads.size(); i++) {
				final List<Drapes.Piece> found = this.pieces.get(i);
				this.quads.get(i).forEach(original -> {
					final Direction face = original.lightFace();
					for (Drapes.Piece piece : found) {
						emitter.copyFrom(original);
						Pieces.reshape(original, emitter, face, piece.rect());
						emitter.emit();
					}
				});
			}
			for (int i = 0; i < this.quads.size(); i++) {
				if (this.overlays.get(i)) continue;
				final List<Drapes.Piece> found = this.pieces.get(i);
				this.quads.get(i).forEach(original -> {
					for (Drapes.Piece piece : found) {
						for (Drapes.Hit hit : piece.hits()) this.paint(emitter, level, pos, state, original, piece.rect(), hit);
					}
				});
			}
		}

		private void paint(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, QuadView original, float[] rect, Drapes.Hit hit) {
			final boolean listened = CellRendering.castListened();
			if (listened) CellRendering.beginCast(state, hit.drape().caster());
			if (ShaderBlockIds.PRESENT) ShaderBlockIds.begin(level, hit.drape().caster(), pos);
			try {
				final int color = this.drapes.color(hit);
				paint(emitter, original, rect, hit, hit.cast().material(original.chunkLayer(), false), color);
				final BakedQuad.MaterialInfo overlay = hit.cast().overlay(original.chunkLayer(), false);
				if (overlay != null) paint(emitter, original, rect, hit, overlay, color);
			} finally {
				if (ShaderBlockIds.PRESENT) ShaderBlockIds.begin(level, state, pos);
				if (listened) CellRendering.endCast(state, hit.drape().caster());
			}
		}

		private static void paint(QuadEmitter emitter, QuadView original, float[] rect, Drapes.Hit hit, BakedQuad.MaterialInfo material, int color) {
			final Direction face = original.lightFace();
			final TextureAtlasSprite sprite = material.sprite();
			emitter.copyFrom(original);
			Pieces.reshape(original, emitter, face, rect);
			for (int vertex = 0; vertex < 4; vertex++) {
				final float[] uv = hit.uv(face, emitter.x(vertex), emitter.y(vertex), emitter.z(vertex));
				emitter.uv(vertex, sprite.getU(uv[0]), sprite.getV(uv[1]));
				emitter.color(vertex, color);
			}
			emitter.tintIndex(-1);
			bake(emitter, material);
			emitter.chunkLayer(material.layer());
			emitter.emit();
		}
	}

	private record Pending(
		MutableMesh quad,
		float @Nullable [] rect,
		Retextures.@Nullable Choice choice,
		TextureAtlasSprite sprite,
		@Nullable TextureAtlasSprite base,
		@Nullable TextureAtlasSprite overlay
	) {}

	private static final class Tiles {
		private final Retextures.Member textures;
		private final List<Pending> pending = new ArrayList<>();
		@Nullable
		private SpriteFinder finder;

		private Tiles(Retextures.Member textures) {
			this.textures = textures;
		}

		private boolean pending() {
			return !this.pending.isEmpty();
		}

		private SpriteFinder finder() {
			if (this.finder == null) this.finder = sprites();
			return this.finder;
		}

		private void defer(
			QuadView quad,
			float @Nullable [] rect,
			Retextures.@Nullable Choice choice,
			TextureAtlasSprite sprite,
			@Nullable TextureAtlasSprite base,
			@Nullable TextureAtlasSprite overlay
		) {
			final MutableMesh copy = Renderer.get().mutableMesh();
			copy.emitter().copyFrom(quad).emit();
			this.pending.add(new Pending(copy, rect, choice, sprite, base, overlay));
		}

		private boolean take(MutableQuadView quad) {
			if (quad.atlas() != QuadAtlas.BLOCK) return true;
			final Direction face = quad.lightFace();
			final Retextures.Choice[] options = this.textures.choices(face);
			if (options == null) return true;

			final TextureAtlasSprite sprite = this.finder().find(quad);
			final TextureAtlasSprite base = CellRendering.overlays() ? CellRendering.baseOf(sprite) : null;
			final List<Retextures.Cut> cuts = Retextures.plan(options, base == null ? sprite : base, face, new QuadCorners(quad));
			if (cuts == null) return true;
			if (cuts.getFirst().rect() != null) {
				for (int i = 1; i < cuts.size(); i++) this.defer(quad, cuts.get(i).rect(), cuts.get(i).choice(), sprite, base, null);
				Pieces.reshape(quad, quad, face, cuts.getFirst().rect());
				return this.retexture(quad, face, sprite, base, cuts.getFirst().choice());
			}
			final Retextures.Choice choice = cuts.getFirst().choice();
			if (!choice.tiled()) return this.retexture(quad, face, sprite, base, choice);

			final float[] x = new float[4];
			final float[] y = new float[4];
			final float[] z = new float[4];
			final float[] bounds = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
			for (int i = 0; i < 4; i++) {
				x[i] = quad.x(i);
				y[i] = quad.y(i);
				z[i] = quad.z(i);
				bounds[0] = Math.min(bounds[0], x[i]);
				bounds[1] = Math.min(bounds[1], y[i]);
				bounds[2] = Math.min(bounds[2], z[i]);
				bounds[3] = Math.max(bounds[3], x[i]);
				bounds[4] = Math.max(bounds[4], y[i]);
				bounds[5] = Math.max(bounds[5], z[i]);
			}
			if (!Retextures.tileable(face, bounds) || !Drapes.rectangular(face, x, y, z, bounds)) return true;

			final List<float[]> parts = Retextures.quarters(face, bounds);
			for (int i = 1; i < parts.size(); i++) this.defer(quad, parts.get(i), choice, sprite, base, null);
			if (parts.size() > 1) Pieces.reshape(quad, quad, face, parts.getFirst());
			return this.retexture(quad, face, sprite, base, choice);
		}

		private void emit(QuadEmitter emitter) {
			for (int i = 0; i < this.pending.size(); i++) {
				final Pending entry = this.pending.get(i);
				entry.quad().forEach(original -> {
					final Direction face = original.lightFace();
					emitter.copyFrom(original);
					if (entry.overlay() != null) {
						swap(emitter, entry.sprite(), entry.overlay());
						bake(emitter, overlaid(emitter, entry.overlay()));
						emitter.emit();
						return;
					}
					if (entry.rect() != null) Pieces.reshape(original, emitter, face, entry.rect());
					if (this.retexture(emitter, face, entry.sprite(), entry.base(), entry.choice())) emitter.emit();
				});
			}
		}

		private boolean retexture(MutableQuadView quad, Direction face, TextureAtlasSprite sprite, @Nullable TextureAtlasSprite base, Retextures.@Nullable Choice choice) {
			if (choice == null) return true;
			final int tile = choice.tiled() ? choice.tile(quarter(quad, face)) : 0;
			final TextureAtlasSprite to = choice.texture().sprite(tile);
			if (base != null) {
				final TextureAtlasSprite overlay = CellRendering.overlayOf(to);
				if (overlay == null) return false;
				place(quad, face, sprite, overlay, choice, tile);
				bake(quad, overlaid(quad, overlay));
				return true;
			}
			place(quad, face, sprite, to, choice, tile);
			if (to == sprite || !CellRendering.overlays() || CellRendering.overlayOf(sprite) != null) return true;
			final TextureAtlasSprite overlay = CellRendering.overlayOf(to);
			if (overlay != null) this.defer(quad, null, null, to, null, overlay);
			return true;
		}

		private static BakedQuad.MaterialInfo overlaid(QuadView quad, TextureAtlasSprite overlay) {
			return CellRendering.material(new BakedQuad.MaterialInfo(
				overlay,
				quad.chunkLayer(),
				quad.itemRenderType(),
				quad.itemGlintRenderType(),
				quad.itemGlintSpecialRenderType(),
				quad.tintIndex(),
				quad.shadeDirectionOverride(),
				quad.emissive() ? LightEngine.MAX_LEVEL : 0
			));
		}

		private static void place(MutableQuadView quad, Direction face, TextureAtlasSprite sprite, TextureAtlasSprite to, Retextures.Choice choice, int tile) {
			if (choice.tiled()) {
				for (int i = 0; i < 4; i++) {
					final float s = Retextures.s(face, quad.x(i), quad.y(i), quad.z(i));
					final float t = Retextures.t(face, quad.x(i), quad.y(i), quad.z(i));
					quad.uv(i, to.getU(s), to.getV(1F - t));
				}
			} else {
				swap(quad, sprite, to);
			}
			quad.chunkLayer(Retextures.layer(quad.chunkLayer(), choice.texture().layer(tile)));
		}

		private static void swap(MutableQuadView quad, TextureAtlasSprite from, TextureAtlasSprite to) {
			if (from == to) return;
			for (int i = 0; i < 4; i++) quad.uv(i, StillSprites.u(from, to, quad.u(i)), StillSprites.v(from, to, quad.v(i)));
		}

		private static int quarter(QuadView quad, Direction face) {
			float centerX = 0F;
			float centerY = 0F;
			float centerZ = 0F;
			for (int i = 0; i < 4; i++) {
				centerX += quad.x(i) / 4F;
				centerY += quad.y(i) / 4F;
				centerZ += quad.z(i) / 4F;
			}
			return Retextures.quarter(face, centerX, centerY, centerZ);
		}

		private record QuadCorners(QuadView quad) implements Retextures.Corners {
			@Override
			public float x(int corner) {
				return this.quad.x(corner);
			}

			@Override
			public float y(int corner) {
				return this.quad.y(corner);
			}

			@Override
			public float z(int corner) {
				return this.quad.z(corner);
			}
		}
	}

	private static final class Pieces {
		private final List<MutableMesh> quads = new ArrayList<>();
		private final List<float[]> rects = new ArrayList<>();
		private final List<Direction> faces = new ArrayList<>();

		private boolean split(MutableQuadView quad, Direction face, List<float[]> visible) {
			for (int i = 1; i < visible.size(); i++) {
				final MutableMesh copy = Renderer.get().mutableMesh();
				copy.emitter().copyFrom(quad).emit();
				this.quads.add(copy);
				this.rects.add(visible.get(i));
				this.faces.add(face);
			}
			reshape(quad, quad, face, visible.getFirst());
			return true;
		}

		private void emit(QuadEmitter emitter) {
			for (int i = 0; i < this.quads.size(); i++) {
				final Direction face = this.faces.get(i);
				final float[] rect = this.rects.get(i);
				this.quads.get(i).forEach(original -> {
					emitter.copyFrom(original);
					reshape(original, emitter, face, rect);
					emitter.emit();
				});
			}
		}

		static void reshape(QuadView original, MutableQuadView target, Direction face, float[] rect) {
			final int[] axes = CasingClip.planeAxes(face);
			final int a = axes[0];
			final int b = axes[1];
			float minA = Float.MAX_VALUE;
			float maxA = -Float.MAX_VALUE;
			float minB = Float.MAX_VALUE;
			float maxB = -Float.MAX_VALUE;
			final float[][] positions = new float[4][];
			final float[] cornerU = new float[4];
			final float[] cornerV = new float[4];
			for (int i = 0; i < 4; i++) {
				positions[i] = new float[]{original.x(i), original.y(i), original.z(i)};
				minA = Math.min(minA, positions[i][a]);
				maxA = Math.max(maxA, positions[i][a]);
				minB = Math.min(minB, positions[i][b]);
				maxB = Math.max(maxB, positions[i][b]);
			}
			final float midA = (minA + maxA) / 2F;
			final float midB = (minB + maxB) / 2F;
			for (int i = 0; i < 4; i++) {
				final int corner = (positions[i][a] > midA ? 1 : 0) | (positions[i][b] > midB ? 2 : 0);
				cornerU[corner] = original.u(i);
				cornerV[corner] = original.v(i);
			}
			for (int i = 0; i < 4; i++) {
				final float[] moved = positions[i].clone();
				moved[a] = positions[i][a] > midA ? rect[3 + a] : rect[a];
				moved[b] = positions[i][b] > midB ? rect[3 + b] : rect[b];
				final float s = maxA - minA > 0F ? (moved[a] - minA) / (maxA - minA) : 0F;
				final float t = maxB - minB > 0F ? (moved[b] - minB) / (maxB - minB) : 0F;
				target.pos(i, moved[0], moved[1], moved[2]);
				target.uv(i, CasingClip.bilinear(cornerU, s, t), CasingClip.bilinear(cornerV, s, t));
			}
		}
	}
}
