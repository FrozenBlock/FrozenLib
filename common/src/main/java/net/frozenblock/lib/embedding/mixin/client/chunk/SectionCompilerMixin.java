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

package net.frozenblock.lib.embedding.mixin.client.chunk;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.frozenblock.lib.embedding.impl.client.CellMeshing;
import net.frozenblock.lib.embedding.impl.fluid.FluidSides;
import net.frozenblock.lib.embedding.impl.client.CastQuads;
import net.frozenblock.lib.embedding.impl.client.CellBlockRenderer;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.CellTesselator;
import net.frozenblock.lib.embedding.impl.client.DividedFluidRendering;
import net.frozenblock.lib.embedding.impl.client.LoggedFluidRenderView;
import net.frozenblock.lib.embedding.impl.client.SectionCompileOutputs;
import net.frozenblock.lib.embedding.impl.client.VanillaCellDrawer;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// TODO: separate on neo and fabric
@ClientOnly
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerMixin {
	@Shadow
	@Final
	private boolean cutoutLeaves;
	@Shadow
	@Final
	private BlockStateModelSet blockModelSet;

	@WrapMethod(
		method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
	)
	private SectionCompiler.Results frozenLib$compileCells(
		SectionPos sectionPos,
		RenderSectionRegion region,
		VertexSorting vertexSorting,
		SectionBufferBuilderPack builders,
		Operation<SectionCompiler.Results> original
	) {
		return frozenLib$meshing(region, () -> original.call(sectionPos, region, vertexSorting, builders));
	}

	@WrapMethod(
		method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
		require = 0
	)
	private SectionCompiler.Results frozenLib$compileCellsWithRenderers(
		SectionPos sectionPos,
		RenderSectionRegion region,
		VertexSorting vertexSorting,
		SectionBufferBuilderPack builders,
		List<?> renderers,
		Operation<SectionCompiler.Results> original
	) {
		return frozenLib$meshing(region, () -> original.call(sectionPos, region, vertexSorting, builders, renderers));
	}

	@Unique
	private static SectionCompiler.Results frozenLib$meshing(RenderSectionRegion region, Supplier<SectionCompiler.Results> compile) {
		final CellPartRenderView view = (CellPartRenderView) region;
		if (!view.frozenLib$hasContents()) return compile.get();

		CellMeshing.begin(view);
		try {
			return compile.get();
		} finally {
			CellMeshing.end();
		}
	}

	@Inject(
		method = {
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"
		)
	)
	private void frozenLib$prepareCells(
		CallbackInfoReturnable<SectionCompiler.Results> info,
		@Local(argsOnly = true) RenderSectionRegion region,
		@Local(argsOnly = true) SectionBufferBuilderPack builders,
		@Local(ordinal = 0) BlockQuadOutput quadOutput,
		@Local(ordinal = 1) BlockQuadOutput opaqueQuadOutput,
		@Local SectionCompiler.Results results,
		@Local(name = "startedLayers") Map<ChunkSectionLayer, SectionBufferBuilder> startedLayers
	) {
		if (!((CellPartRenderView) region).frozenLib$hasContents()) {
			((SectionCompileOutputs) region).frozenLib$setCellDrawer(null);
			return;
		}
		final Object platform = CellBlockRenderer.prepare(SectionCompiler.class.cast(this), startedLayers, builders);
		((SectionCompileOutputs) region).frozenLib$setCellDrawer(new VanillaCellDrawer(quadOutput, opaqueQuadOutput, results, this.cutoutLeaves, this.blockModelSet, platform));
	}

	@ModifyVariable(
		method = {
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
		},
		at = @At("STORE"),
		ordinal = 1
	)
	private BlockQuadOutput frozenLib$keepCastsOverOpaqueBlocks(
		BlockQuadOutput opaque,
		@Local(ordinal = 0) BlockQuadOutput output
	) {
		return CastQuads.keepCastsLayered(output, opaque);
	}

	@ModifyExpressionValue(
		method = {
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;isSolidRender()Z"
		)
	)
	private boolean frozenLib$occludeFilledCell(
		boolean original,
		@Local(argsOnly = true) RenderSectionRegion region,
		@Local(ordinal = 2) BlockPos pos
	) {
		if (original) return true;

		final CellPartRenderView view = (CellPartRenderView) region;
		return view.frozenLib$hasContents() && view.frozenLib$isFilled(pos);
	}

	@ModifyExpressionValue(
		method = {
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$addLoggedFluid(
		FluidState original,
		@Local(argsOnly = true) RenderSectionRegion region,
		@Local(ordinal = 2) BlockPos pos
	) {
		if (!((CellPartRenderView) region).frozenLib$hasFluids() || !original.isEmpty()) return original;
		return ((LoggedFluidRenderView) region).frozenLib$getLoggedFluid(pos);
	}

	@ModifyExpressionValue(
		method = {
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/BlockStateModelSet;get(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;"
		)
	)
	private BlockStateModel frozenLib$decorate(
		BlockStateModel model,
		@Local(argsOnly = true) RenderSectionRegion region,
		@Local(ordinal = 2) BlockPos pos,
		@Local(name = "blockState") BlockState state
	) {
		final CellPartRenderView view = (CellPartRenderView) region;
		return view.frozenLib$hasContents() && view.frozenLib$contentsNear(pos) ? model : CellTesselator.decorated(region, pos, state, model);
	}

	@WrapWithCondition(
		method = {
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"
		)
	)
	private boolean frozenLib$tesselateCell(
		ModelBlockRenderer renderer,
		BlockQuadOutput output,
		float x,
		float y,
		float z,
		BlockAndTintGetter level,
		BlockPos pos,
		BlockState blockState,
		BlockStateModel model,
		long seed
	) {
		if (!(level instanceof CellPartRenderView view) || !view.frozenLib$hasContents() || !view.frozenLib$contentsNear(pos)) return true;

		final VanillaCellDrawer drawer = ((SectionCompileOutputs) view).frozenLib$cellDrawer();
		if (drawer == null) return true;

		drawer.tile(renderer, output, x, y, z, level, pos, blockState, model, seed, view);
		return false;
	}

	@WrapWithCondition(
		method = {
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
			"compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/FluidRenderer;tesselate(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/client/renderer/block/FluidRenderer$Output;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V"
		)
	)
	private boolean frozenLib$tesselateFluid(
		FluidRenderer renderer,
		BlockAndTintGetter level,
		BlockPos pos,
		FluidRenderer.Output output,
		BlockState blockState,
		FluidState fluidState
	) {
		if (!(level instanceof CellPartRenderView view) || !view.frozenLib$hasContents() && !view.frozenLib$hasFluids()) return true;

		frozenLib$tesselateCellFluid(renderer, level, pos, output, blockState, fluidState, view);
		return false;
	}

	@Unique
	private static void frozenLib$tesselateCellFluid(
		FluidRenderer renderer,
		BlockAndTintGetter level,
		BlockPos pos,
		FluidRenderer.Output output,
		BlockState state,
		FluidState fluid,
		CellPartRenderView view
	) {
		final boolean fluids = view.frozenLib$hasFluids();
		final FluidState[] sides = fluids ? view.frozenLib$getFluidSides(pos) : null;
		final FluidSides.Sides geometry = sides == null || !state.getFluidState().isEmpty() ? null : FluidSides.of(state);
		view.frozenLib$enter(pos);
		if (fluids) DividedFluidRendering.beginTile(level, pos, view, fluid);
		try {
			if (geometry != null && geometry.count() == sides.length) {
				((DividedFluidRendering.Renderer) renderer).frozenLib$tesselateSides(level, pos, output, state, sides, geometry, view);
			} else {
				renderer.tesselate(level, pos, output, state, fluid);
			}
		} finally {
			if (fluids) DividedFluidRendering.endTile();
			view.frozenLib$leave();
		}
	}
}
