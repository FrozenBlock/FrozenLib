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

package net.frozenblock.lib.embedding.mixin.client.sodium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.caffeinemc.mods.sodium.client.model.color.ColorProvider;
import net.caffeinemc.mods.sodium.client.model.light.LightPipeline;
import net.caffeinemc.mods.sodium.client.model.light.data.QuadLightData;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadViewMutable;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.DividedFluidRendering;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@ClientOnly
@Pseudo
@Mixin(DefaultFluidRenderer.class)
public abstract class DefaultFluidRendererMixin {

	@Shadow
	@Final
	private BlockPos.MutableBlockPos scratchPos;
	@Shadow
	@Final
	private BlockPos.MutableBlockPos secondScratchPos;
	@Shadow
	@Final
	private ModelQuadViewMutable quad;
	@Shadow
	@Final
	private QuadLightData quadLightData;
	@Shadow
	@Final
	private int[] quadColors;
	@Shadow
	@Final
	private float[] brightness;
	@Unique
	@Nullable
	private LightPipeline frozenLib$innerLighter;
	@Unique
	@Nullable
	private Direction frozenLib$innerDirection;
	@Unique
	@Nullable
	private ModelQuadFacing frozenLib$innerFacing;
	@Unique
	private float frozenLib$innerBrightness;
	@Unique
	private float frozenLib$cornerSelf;
	@Unique
	private int frozenLib$cornerX;
	@Unique
	private int frozenLib$cornerZ;
	@Unique
	private BlockPos frozenLib$asked;
	@Unique
	private final float[] frozenLib$x = new float[4];
	@Unique
	private final float[] frozenLib$y = new float[4];
	@Unique
	private final float[] frozenLib$z = new float[4];
	@Unique
	private final float[] frozenLib$u = new float[4];
	@Unique
	private final float[] frozenLib$v = new float[4];
	@Unique
	private final float[] frozenLib$face = new float[20];
	@Unique
	private final int[] frozenLib$colors = new int[4];
	@Unique
	private final float[] frozenLib$shades = new float[4];
	@Unique
	private final int[] frozenLib$lights = new int[4];

	@Shadow
	protected abstract void updateQuad(
		ModelQuadViewMutable quad, LevelSlice level, BlockPos pos, LightPipeline lighter, Direction dir, ModelQuadFacing facing, float brightness,
		ColorProvider<FluidState> colorProvider, FluidState fluidState
	);

	@Shadow
	protected abstract float sampleFluidHeight(BlockAndTintGetter world, Fluid fluid, BlockPos pos);

	@Shadow
	protected abstract boolean isFullBlockFluidSelfVisible(BlockState state, Direction direction);

	@Shadow
	protected abstract boolean isSideExposedOffset(BlockAndTintGetter world, BlockState state, BlockPos origin, Direction direction, float height);

	@Shadow
	protected abstract void writeQuad(
		ChunkModelBuilder builder, TranslucentGeometryCollector collector, Material material, BlockPos offset,
		ModelQuadView quad, ModelQuadFacing facing, boolean flip
	);

	@Shadow
	protected abstract float fluidCornerHeight(
		BlockAndTintGetter world, BlockPos origin, Fluid fluid, float self,
		Direction alongZ, Direction alongX, float heightZ, float heightX, boolean exposedZ, boolean exposedX
	);

	@ModifyArg(
		method = "isFullBlockFluidSideVisible",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockPos frozenLib$noteSideNeighbor(BlockPos pos) {
		this.frozenLib$asked = pos;
		return pos;
	}

	@ModifyExpressionValue(
		method = "isFullBlockFluidSideVisible",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$hideSideNeighbor(BlockState state) {
		return DividedFluidRendering.hidden(this.frozenLib$asked) ? Blocks.AIR.defaultBlockState() : state;
	}

	@ModifyArg(
		method = "isFluidSideExposed(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;F)Z",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockPos frozenLib$noteExposingNeighbor(BlockPos pos) {
		this.frozenLib$asked = pos;
		return pos;
	}

	@ModifyExpressionValue(
		method = "isFluidSideExposed(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;F)Z",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$hideExposingNeighbor(BlockState state) {
		return DividedFluidRendering.hidden(this.frozenLib$asked) ? Blocks.AIR.defaultBlockState() : state;
	}

	@ModifyArg(
		method = "render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/caffeinemc/mods/sodium/client/model/color/ColorProvider;Lnet/minecraft/client/renderer/block/FluidModel;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockPos frozenLib$noteOverlayNeighbor(BlockPos pos) {
		this.frozenLib$asked = pos;
		return pos;
	}

	@ModifyExpressionValue(
		method = "render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/caffeinemc/mods/sodium/client/model/color/ColorProvider;Lnet/minecraft/client/renderer/block/FluidModel;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$hideOverlayNeighbor(BlockState state) {
		return DividedFluidRendering.hidden(this.frozenLib$asked) ? Blocks.AIR.defaultBlockState() : state;
	}

	@WrapWithCondition(
		method = "render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/caffeinemc/mods/sodium/client/model/color/ColorProvider;Lnet/minecraft/client/renderer/block/FluidModel;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/DefaultFluidRenderer;updateQuad(Lnet/caffeinemc/mods/sodium/client/model/quad/ModelQuadViewMutable;Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/model/light/LightPipeline;Lnet/minecraft/core/Direction;Lnet/caffeinemc/mods/sodium/client/model/quad/properties/ModelQuadFacing;FLnet/caffeinemc/mods/sodium/client/model/color/ColorProvider;Lnet/minecraft/world/level/material/FluidState;)V"
		)
	)
	private boolean frozenLib$rememberSideLighting(
		DefaultFluidRenderer renderer,
		ModelQuadViewMutable quad,
		LevelSlice level,
		BlockPos pos,
		LightPipeline lighter,
		Direction direction,
		ModelQuadFacing facing,
		float brightness,
		ColorProvider<FluidState> colorProvider,
		FluidState fluid
	) {
		if (DividedFluidRendering.inner(pos)) {
			this.frozenLib$innerLighter = lighter;
			this.frozenLib$innerDirection = direction;
			this.frozenLib$innerFacing = facing;
			this.frozenLib$innerBrightness = brightness;
		}
		return true;
	}

	@ModifyExpressionValue(
		method = "isFullBlockFluidSideVisible",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$addLoggedSideFluid(FluidState original, @Local(argsOnly = true) BlockGetter level) {
		if (!frozenLib$holdsFluids(level) || !original.isEmpty()) return original;
		final FluidState logged = level.getFluidState(this.secondScratchPos);
		return level instanceof BlockAndTintGetter tinted ? DividedFluidRendering.facing(tinted, this.secondScratchPos, logged) : logged;
	}

	@ModifyExpressionValue(
		method = "sampleFluidHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;)F",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$addLoggedSampledFluid(
		FluidState original,
		@Local(argsOnly = true) BlockAndTintGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		return frozenLib$holdsFluids(level) && original.isEmpty() ? DividedFluidRendering.heightFacing(level, pos, level.getFluidState(pos)) : original;
	}

	@ModifyArg(
		method = "sampleFluidHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;)F",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private BlockPos frozenLib$noteAbove(BlockPos pos) {
		this.frozenLib$asked = pos;
		return pos;
	}

	@ModifyExpressionValue(
		method = "sampleFluidHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;)F",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$sampleFluidAboveFacing(FluidState fluid, @Local(argsOnly = true) BlockAndTintGetter level) {
		if (!frozenLib$holdsFluids(level)) return fluid;
		final BlockPos above = this.frozenLib$asked;
		final BlockState aboveState = level.getBlockState(above);
		return aboveState.getFluidState().isEmpty() ? DividedFluidRendering.heightFacing(level, above.immutable(), fluid) : fluid;
	}

	@ModifyArg(
		method = "render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/caffeinemc/mods/sodium/client/model/color/ColorProvider;Lnet/minecraft/client/renderer/block/FluidModel;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/DefaultFluidRenderer;fluidCornerHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/Fluid;FLnet/minecraft/core/Direction;Lnet/minecraft/core/Direction;FFZZ)F"
		),
		index = 4
	)
	private Direction frozenLib$rememberCorner(
		BlockAndTintGetter world,
		BlockPos origin,
		Fluid fluid,
		float self,
		Direction alongZ,
		Direction alongX,
		float heightZ,
		float heightX,
		boolean exposedZ,
		boolean exposedX
	) {
		this.frozenLib$cornerSelf = self;
		this.frozenLib$cornerX = alongX.getStepX();
		this.frozenLib$cornerZ = alongZ.getStepZ();
		return alongZ;
	}

	@ModifyExpressionValue(
		method = "render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/caffeinemc/mods/sodium/client/model/color/ColorProvider;Lnet/minecraft/client/renderer/block/FluidModel;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/DefaultFluidRenderer;fluidCornerHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/Fluid;FLnet/minecraft/core/Direction;Lnet/minecraft/core/Direction;FFZZ)F"
		)
	)
	private float frozenLib$sharedCorner(
		float original,
		@Local(argsOnly = true) LevelSlice level,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) FluidState fluid,
		@Local(argsOnly = true, ordinal = 0) BlockPos pos
	) {
		final int dx = this.frozenLib$cornerX;
		final int dz = this.frozenLib$cornerZ;
		if (!DividedFluidRendering.sharesCorner(pos, dx, dz)) return original;
		return this.frozenLib$cornerHeight(level, pos.immutable(), state, fluid.getType(), this.frozenLib$cornerSelf, dx, dz);
	}

	@Unique
	private float frozenLib$cornerHeight(BlockAndTintGetter world, BlockPos pos, BlockState state, Fluid fluid, float self, int dx, int dz) {
		return DividedFluidRendering.corner(pos, dx, dz, self, (cornerX, cornerZ) -> {
			final Direction z = cornerZ < 0 ? Direction.NORTH : Direction.SOUTH;
			final Direction x = cornerX < 0 ? Direction.WEST : Direction.EAST;
			final float zHeight = this.sampleFluidHeight(world, fluid, pos.relative(z));
			final float xHeight = this.sampleFluidHeight(world, fluid, pos.relative(x));
			final boolean zExposed = this.isFullBlockFluidSelfVisible(state, z) && this.isSideExposedOffset(world, state, pos, z, 1.0F);
			final boolean xExposed = this.isFullBlockFluidSelfVisible(state, x) && this.isSideExposedOffset(world, state, pos, x, 1.0F);
			return this.fluidCornerHeight(world, pos, fluid, self, z, x, zHeight, xHeight, zExposed, xExposed);
		});
	}

	@ModifyExpressionValue(
		method = "visitExposureNeighbor",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;",
			ordinal = 0
		)
	)
	private FluidState frozenLib$addLoggedFluidAbove(FluidState original, @Local(argsOnly = true) BlockAndTintGetter level) {
		return frozenLib$holdsFluids(level) && original.isEmpty() ? DividedFluidRendering.facing(level, this.scratchPos, level.getFluidState(this.scratchPos)) : original;
	}

	@ModifyExpressionValue(
		method = "visitExposureNeighbor",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;",
			ordinal = 1
		)
	)
	private FluidState frozenLib$addLoggedNeighborFluid(FluidState original, @Local(argsOnly = true) BlockAndTintGetter level) {
		if (!frozenLib$holdsFluids(level) || !original.isEmpty()) return original;
		final BlockPos below = this.scratchPos.below();
		return DividedFluidRendering.facing(level, below, level.getFluidState(below));
	}

	@Unique
	private static boolean frozenLib$holdsFluids(BlockGetter level) {
		return !(level instanceof CellPartRenderView view) || view.frozenLib$hasFluids();
	}

	@WrapWithCondition(
		method = "render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/caffeinemc/mods/sodium/client/model/color/ColorProvider;Lnet/minecraft/client/renderer/block/FluidModel;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/DefaultFluidRenderer;writeQuad(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuilder;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/model/quad/ModelQuadView;Lnet/caffeinemc/mods/sodium/client/model/quad/properties/ModelQuadFacing;Z)V"
		)
	)
	private boolean frozenLib$cutToSide(
		DefaultFluidRenderer renderer,
		ChunkModelBuilder builder,
		TranslucentGeometryCollector collector,
		Material material,
		BlockPos offset,
		ModelQuadView view,
		ModelQuadFacing facing,
		boolean flip,
		@Local(argsOnly = true, ordinal = 0) BlockPos blockPos,
		@Local(argsOnly = true) LevelSlice level,
		@Local(argsOnly = true) FluidState fluid,
		@Local(argsOnly = true) ColorProvider<FluidState> colorProvider
	) {
		if (DividedFluidRendering.inner(blockPos)) {
			this.frozenLib$writeInnerFaces(builder, collector, material, offset, view, facing, flip, blockPos, level, fluid, colorProvider);
			return false;
		}
		return !DividedFluidRendering.cuts(blockPos) || !this.frozenLib$writeCutFaces(builder, collector, material, offset, view, facing, flip, blockPos);
	}

	@Unique
	private boolean frozenLib$writeCutFaces(
		ChunkModelBuilder builder,
		TranslucentGeometryCollector collector,
		Material material,
		BlockPos offset,
		ModelQuadView view,
		ModelQuadFacing facing,
		boolean flip,
		BlockPos blockPos
	) {
		final ModelQuadViewMutable quad = this.quad;
		final float[] x = this.frozenLib$x;
		final float[] y = this.frozenLib$y;
		final float[] z = this.frozenLib$z;
		final float[] u = this.frozenLib$u;
		final float[] v = this.frozenLib$v;
		final int[] colors = this.frozenLib$colors;
		final float[] shades = this.frozenLib$shades;
		final int[] lights = this.frozenLib$lights;
		System.arraycopy(this.quadColors, 0, colors, 0, 4);
		System.arraycopy(this.brightness, 0, shades, 0, 4);
		System.arraycopy(this.quadLightData.lm, 0, lights, 0, 4);
		for (int i = 0; i < 4; i++) {
			x[i] = quad.sodium$getX(i);
			y[i] = quad.sodium$getY(i);
			z[i] = quad.sodium$getZ(i);
			u[i] = quad.sodium$getTexU(i);
			v[i] = quad.sodium$getTexV(i);
		}

		final List<float[]> weights = DividedFluidRendering.weights(blockPos, x, y, z);
		if (weights == null) return false;
		try {
			for (float[] weight : weights) {
				for (int vertex = 0; vertex < 4; vertex++) {
					quad.setX(vertex, frozenLib$sum(weight, vertex, x));
					quad.setY(vertex, Float.isNaN(weight[16 + vertex]) ? frozenLib$sum(weight, vertex, y) : weight[16 + vertex]);
					quad.setZ(vertex, frozenLib$sum(weight, vertex, z));
					quad.setTexU(vertex, frozenLib$sum(weight, vertex, u));
					quad.setTexV(vertex, frozenLib$sum(weight, vertex, v));
					this.quadColors[vertex] = frozenLib$channels(weight, vertex, colors, 8, 4);
					this.brightness[vertex] = frozenLib$sum(weight, vertex, shades);
					this.quadLightData.lm[vertex] = frozenLib$channels(weight, vertex, lights, 16, 2);
				}
				this.writeQuad(builder, collector, material, offset, view, facing, flip);
			}
		} finally {
			for (int i = 0; i < 4; i++) {
				quad.setX(i, x[i]);
				quad.setY(i, y[i]);
				quad.setZ(i, z[i]);
				quad.setTexU(i, u[i]);
				quad.setTexV(i, v[i]);
			}
			System.arraycopy(colors, 0, this.quadColors, 0, 4);
			System.arraycopy(shades, 0, this.brightness, 0, 4);
			System.arraycopy(lights, 0, this.quadLightData.lm, 0, 4);
		}
		return true;
	}

	@Unique
	private void frozenLib$writeInnerFaces(
		ChunkModelBuilder builder,
		TranslucentGeometryCollector collector,
		Material material,
		BlockPos offset,
		ModelQuadView view,
		ModelQuadFacing facing,
		boolean flip,
		BlockPos pos,
		LevelSlice level,
		FluidState fluid,
		ColorProvider<FluidState> colorProvider
	) {
		final LightPipeline lighter = this.frozenLib$innerLighter;
		final Direction direction = this.frozenLib$innerDirection;
		final ModelQuadFacing sideFacing = this.frozenLib$innerFacing;
		if (lighter == null || direction == null || sideFacing == null || direction.getAxis().isVertical()) return;

		final ModelQuadViewMutable quad = this.quad;
		final float[] face = this.frozenLib$face;
		for (int i = 0; i < 4; i++) {
			face[i * 5] = quad.sodium$getX(i);
			face[i * 5 + 1] = quad.sodium$getY(i);
			face[i * 5 + 2] = quad.sodium$getZ(i);
			face[i * 5 + 3] = quad.sodium$getTexU(i);
			face[i * 5 + 4] = quad.sodium$getTexV(i);
		}
		final List<float[]> faces = DividedFluidRendering.innerFaces(pos, face);
		if (faces.isEmpty()) return;

		final int[] colors = this.frozenLib$colors;
		final float[] shades = this.frozenLib$shades;
		final int[] lights = this.frozenLib$lights;
		System.arraycopy(this.quadColors, 0, colors, 0, 4);
		System.arraycopy(this.brightness, 0, shades, 0, 4);
		System.arraycopy(this.quadLightData.lm, 0, lights, 0, 4);
		try {
			for (float[] inner : faces) {
				for (int i = 0; i < 4; i++) {
					quad.setX(i, inner[i * 5]);
					quad.setY(i, inner[i * 5 + 1]);
					quad.setZ(i, inner[i * 5 + 2]);
					quad.setTexU(i, inner[i * 5 + 3]);
					quad.setTexV(i, inner[i * 5 + 4]);
				}
				this.updateQuad(quad, level, pos, lighter, direction, sideFacing, this.frozenLib$innerBrightness, colorProvider, fluid);
				this.writeQuad(builder, collector, material, offset, view, facing, flip);
			}
		} finally {
			for (int i = 0; i < 4; i++) {
				quad.setX(i, face[i * 5]);
				quad.setY(i, face[i * 5 + 1]);
				quad.setZ(i, face[i * 5 + 2]);
				quad.setTexU(i, face[i * 5 + 3]);
				quad.setTexV(i, face[i * 5 + 4]);
			}
			System.arraycopy(colors, 0, this.quadColors, 0, 4);
			System.arraycopy(shades, 0, this.brightness, 0, 4);
			System.arraycopy(lights, 0, this.quadLightData.lm, 0, 4);
		}
	}

	@Unique
	private static float frozenLib$sum(float[] weight, int vertex, float[] values) {
		float sum = 0F;
		for (int from = 0; from < 4; from++) sum += weight[vertex * 4 + from] * values[from];
		return sum;
	}

	@Unique
	private static int frozenLib$channels(float[] weight, int vertex, int[] values, int bits, int count) {
		final int mask = (1 << bits) - 1;
		int packed = 0;
		for (int channel = 0; channel < count; channel++) {
			float sum = 0F;
			for (int from = 0; from < 4; from++) sum += weight[vertex * 4 + from] * (values[from] >>> channel * bits & mask);
			packed |= Math.clamp(Math.round(sum), 0, mask) << channel * bits;
		}
		return packed;
	}
}
