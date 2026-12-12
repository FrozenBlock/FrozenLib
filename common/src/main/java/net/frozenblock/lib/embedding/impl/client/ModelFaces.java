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
import net.frozenblock.lib.embedding.mixin.client.model.MultiPartModelAccessor;
import net.frozenblock.lib.embedding.mixin.client.model.WeightedVariantsAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.client.renderer.block.dispatch.multipart.MultiPartModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weighted;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

@ClientOnly
@ApiStatus.Internal
public final class ModelFaces {
	public static final int EVERY_FACE = 0b111111;
	private static final float EDGE = 1.0E-4F;
	private static final Direction[] DIRECTIONS = Direction.values();
	private final BlockStateModel model;
	@Nullable private final BlockStateModelSet set;
	private final int inner;
	private final int looseEdges;
	private final int partialEdges;
	private final int edges;
	private final int backs;
	private final VoxelShape @Nullable [] edgeShapes;
	private final boolean read;
	private final EdgeCulling.Cover[] mergedCovers = new EdgeCulling.Cover[DIRECTIONS.length];

	private ModelFaces(
		BlockStateModel model,
		@Nullable BlockStateModelSet set,
		int inner, int
			looseEdges,
		int partialEdges,
		int edges,
		int backs,
		VoxelShape @Nullable [] edgeShapes,
		boolean read
	) {
		this.model = model;
		this.set = set;
		this.inner = inner;
		this.looseEdges = looseEdges;
		this.partialEdges = partialEdges;
		this.edges = edges;
		this.backs = backs;
		this.edgeShapes = edgeShapes;
		this.read = read;
	}

	/**
	 * @return whether the model's quads could be read, which fails for models that build quads from the level
	 */
	public boolean read() {
		return this.read;
	}

	public static ModelFaces of(BlockState state) {
		final BlockStateModelSet set = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		final ModelFaces known = ((Cached) state).frozenLib$modelFaces();
		if (known != null && known.set == set) return known;
		return of(state, set.get(state));
	}

	public static ModelFaces of(BlockState state, BlockStateModel model) {
		final Cached cached = (Cached) state;
		final ModelFaces known = cached.frozenLib$modelFaces();
		if (known != null && known.model == model) return known;

		final BlockStateModelSet set = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		final ModelFaces built = build(model, set.get(state) == model ? set : null);
		cached.frozenLib$setModelFaces(built);
		return built;
	}

	/**
	 * @return the directions of the model's quads that no neighbor culls, as bits by direction
	 */
	public int inner() {
		return this.inner;
	}

	public boolean simple() {
		return this.looseEdges == 0 && this.partialEdges == 0;
	}

	public boolean drawsOn(Direction side) {
		return (this.edges & 1 << side.ordinal()) != 0;
	}

	public boolean needsQuadTest(Direction side) {
		return ((this.looseEdges | this.partialEdges) & 1 << side.ordinal()) != 0;
	}

	public boolean hasLooseEdges(Direction side) {
		return (this.looseEdges & 1 << side.ordinal()) != 0;
	}

	public boolean hasBacks(Direction side) {
		return (this.backs & 1 << side.ordinal()) != 0;
	}

	/**
	 * @return what the model always draws flat on that side of its tile, as a face shape, or null when the model is not one vanilla bakes
	 */
	public @Nullable VoxelShape edgeShape(Direction side) {
		return this.edgeShapes == null ? null : this.edgeShapes[side.ordinal()];
	}

	public EdgeCulling.Cover mergedCover(BlockState state, Direction side) {
		final EdgeCulling.Cover known = this.mergedCovers[side.ordinal()];
		if (known != null) return known;

		final VoxelShape edge = this.edgeShape(side);
		final VoxelShape face = state.getFaceOcclusionShape(side);
		final EdgeCulling.Cover built = edge == null || edge.isEmpty()
			? EdgeCulling.occlusion(state, side)
			: EdgeCulling.Cover.of(face.isEmpty() ? edge : Shapes.or(face, edge), side.getAxis());
		this.mergedCovers[side.ordinal()] = built;
		return built;
	}

	public static boolean onEdge(Direction face, float[] bounds) {
		final int axis = face.getAxis().ordinal();
		if (bounds[3 + axis] - bounds[axis] > EDGE) return false;

		final float plane = bounds[axis];
		return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? Math.abs(plane - 1F) <= EDGE : Math.abs(plane) <= EDGE;
	}

	public static boolean onBackEdge(Direction face, float[] bounds) {
		return onEdge(face.getOpposite(), bounds);
	}

	public static VoxelShape faceBox(Direction face, float[] bounds) {
		final int axis = face.getAxis().ordinal();
		return Shapes.box(
			axis == 0 ? 0D : clamp(bounds[0]), axis == 1 ? 0D : clamp(bounds[1]), axis == 2 ? 0D : clamp(bounds[2]),
			axis == 0 ? 1D : clamp(bounds[3]), axis == 1 ? 1D : clamp(bounds[4]), axis == 2 ? 1D : clamp(bounds[5])
		);
	}

	private static double clamp(float value) {
		return Math.clamp(value, 0F, 1F);
	}

	public static float[] bounds(BakedQuad quad) {
		final float[] bounds = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (int i = 0; i < 4; i++) {
			final Vector3fc position = quad.position(i);
			bounds[0] = Math.min(bounds[0], position.x());
			bounds[1] = Math.min(bounds[1], position.y());
			bounds[2] = Math.min(bounds[2], position.z());
			bounds[3] = Math.max(bounds[3], position.x());
			bounds[4] = Math.max(bounds[4], position.y());
			bounds[5] = Math.max(bounds[5], position.z());
		}
		return bounds;
	}

	private static ModelFaces build(BlockStateModel model, @Nullable BlockStateModelSet set) {
		final Profile profile = Profile.of(model);
		if (profile == null) return new ModelFaces(model, set, EVERY_FACE, EVERY_FACE, EVERY_FACE, EVERY_FACE, 0, null, false);
		return new ModelFaces(model, set, profile.inner, profile.loose, profile.partial, profile.edges, profile.backs, profile.shapes, true);
	}

	private static boolean full(Direction face, float[] bounds) {
		final int[] axes = CasingClip.planeAxes(face);
		return bounds[axes[0]] <= EDGE && bounds[axes[1]] <= EDGE && bounds[3 + axes[0]] >= 1F - EDGE && bounds[3 + axes[1]] >= 1F - EDGE;
	}

	private static final class Profile {
		private final VoxelShape[] shapes = new VoxelShape[DIRECTIONS.length];
		private int inner;
		private int loose;
		private int partial;
		private int edges;
		private int backs;

		private Profile() {
			for (int i = 0; i < this.shapes.length; i++) this.shapes[i] = Shapes.empty();
		}

		private static @Nullable Profile of(BlockStateModel model) {
			if (model instanceof SingleVariant) return parts(model);

			if (model instanceof WeightedVariants weighted) {
				Profile all = null;
				for (Weighted<BlockStateModel> variant : ((WeightedVariantsAccessor) weighted).frozenLib$getList().unwrap()) {
					final Profile one = of(variant.value());
					if (one == null) return null;

					all = all == null ? one : all.either(one);
				}

				return all == null ? new Profile() : all;
			}

			if (model instanceof MultiPartModel) {
				model.collectParts(RandomSource.create(42L), new ArrayList<>());
				final List<BlockStateModel> models = ((MultiPartModelAccessor) model).frozenLib$getModels();
				if (models == null) return null;

				final Profile all = new Profile();
				for (BlockStateModel selected : models) {
					final Profile one = of(selected);
					if (one == null) return null;

					all.both(one);
				}

				return all;
			}

			return null;
		}

		private static Profile parts(BlockStateModel model) {
			final Profile profile = new Profile();
			final List<BlockStateModelPart> parts = new ArrayList<>();
			model.collectParts(RandomSource.create(42L), parts);
			for (BlockStateModelPart part : parts) {
				for (int list = 0; list <= DIRECTIONS.length; list++) {
					final Direction cullFace = list == DIRECTIONS.length ? null : DIRECTIONS[list];
					for (BakedQuad quad : part.getQuads(cullFace)) profile.add(quad, cullFace);
				}
			}

			return profile;
		}

		private void add(BakedQuad quad, @Nullable Direction cullFace) {
			final Direction face = quad.direction();
			final int bit = 1 << face.ordinal();
			if (cullFace == null) this.inner |= bit;
			final float[] bounds = bounds(quad);
			if (onBackEdge(face, bounds)) this.backs |= 1 << face.getOpposite().ordinal();
			if (!onEdge(face, bounds)) return;

			this.edges |= bit;
			if (cullFace != face) this.loose |= bit;
			if (!full(face, bounds)) this.partial |= bit;
			this.shapes[face.ordinal()] = Shapes.or(this.shapes[face.ordinal()], faceBox(face, bounds));
		}

		private Profile either(Profile other) {
			this.flags(other);
			for (int i = 0; i < this.shapes.length; i++) this.shapes[i] = Shapes.join(this.shapes[i], other.shapes[i], BooleanOp.AND);
			return this;
		}

		private void both(Profile other) {
			this.flags(other);
			for (int i = 0; i < this.shapes.length; i++) {
				if (!other.shapes[i].isEmpty()) this.shapes[i] = this.shapes[i].isEmpty() ? other.shapes[i] : Shapes.or(this.shapes[i], other.shapes[i]);
			}
		}

		private void flags(Profile other) {
			this.inner |= other.inner;
			this.loose |= other.loose;
			this.partial |= other.partial;
			this.edges |= other.edges;
			this.backs |= other.backs;
		}
	}

	/**
	 * A block state's model faces, valid while its model is the one they were read from.
	 */
	public interface Cached {
		@Nullable ModelFaces frozenLib$modelFaces();

		void frozenLib$setModelFaces(ModelFaces faces);
	}
}
