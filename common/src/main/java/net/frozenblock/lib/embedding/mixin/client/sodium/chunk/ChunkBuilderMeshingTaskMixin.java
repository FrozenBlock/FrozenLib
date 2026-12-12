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

package net.frozenblock.lib.embedding.mixin.client.sodium.chunk;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderCache;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.FluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.util.task.CancellationToken;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.frozenblock.lib.embedding.impl.client.CellMeshing;
import net.frozenblock.lib.embedding.impl.fluid.FluidSides;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.CellTesselator;
import net.frozenblock.lib.embedding.impl.client.DividedFluidRendering;
import net.frozenblock.lib.embedding.impl.client.ShaderBlockIds;
import net.frozenblock.lib.embedding.impl.client.sodium.SodiumMemberRenderer;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@ClientOnly
@Pseudo
@Mixin(ChunkBuilderMeshingTask.class)
public abstract class ChunkBuilderMeshingTaskMixin {

	@WrapMethod(
		method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;"
	)
	private ChunkBuildOutput frozenLib$finishCells(ChunkBuildContext buildContext, CancellationToken cancellationToken, Operation<ChunkBuildOutput> original) {
		try {
			return original.call(buildContext, cancellationToken);
		} finally {
			CellMeshing.endIfActive();
		}
	}

	@Inject(
		method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;prepare(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildBuffers;Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;)V",
			shift = At.Shift.AFTER
		)
	)
	private void frozenLib$beginCells(
		ChunkBuildContext buildContext,
		CancellationToken cancellationToken,
		CallbackInfoReturnable<ChunkBuildOutput> info,
		@Local(name = "blockRenderer") BlockRenderer blockRenderer,
		@Local(name = "slice") LevelSlice slice,
		@Local(name = "cache") BlockRenderCache cache,
		@Local(name = "renderData") BuiltSectionInfo.Builder renderData
	) {
		CellMeshing.endIfActive();
		((SodiumMemberRenderer) blockRenderer).frozenLib$beginSection(cache, renderData);
		if (!((Object) slice instanceof CellPartRenderView view)) return;

		if (ShaderBlockIds.PRESENT) view.frozenLib$setShaderRenderer(blockRenderer);
		if (view.frozenLib$hasContents()) CellMeshing.begin(view);
	}

	@ModifyExpressionValue(
		method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;isSolidRender()Z"
		)
	)
	private boolean frozenLib$occludeFilledCell(
		boolean original,
		@Local(name = "slice") LevelSlice slice,
		@Local(name = "blockPos") BlockPos.MutableBlockPos pos
	) {
		if (original) return true;
		return (Object) slice instanceof CellPartRenderView view && view.frozenLib$hasContents() && view.frozenLib$isFilled(pos);
	}

	@ModifyExpressionValue(
		method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$addLoggedFluid(
		FluidState original,
		@Local(name = "slice") LevelSlice slice,
		@Local(name = "blockPos") BlockPos.MutableBlockPos pos
	) {
		return (Object) slice instanceof CellPartRenderView view && view.frozenLib$hasFluids() && original.isEmpty() ? slice.getFluidState(pos) : original;
	}

	@ModifyArg(
		method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"
		),
		index = 0
	)
	private BlockStateModel frozenLib$decorate(
		BlockStateModel model,
		BlockState state,
		BlockPos pos,
		BlockPos origin,
		@Local(name = "slice") LevelSlice slice
	) {
		return (Object) slice instanceof CellPartRenderView view && (!view.frozenLib$hasContents() || !view.frozenLib$contentsNear(pos))
			? CellTesselator.decorated(slice, pos, state, model)
			: model;
	}

	@WrapWithCondition(
		method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"
		)
	)
	private boolean frozenLib$renderCell(
		BlockRenderer renderer,
		BlockStateModel model,
		BlockState state,
		BlockPos pos,
		BlockPos origin,
		@Local(name = "slice") LevelSlice slice
	) {
		if (!((Object) slice instanceof CellPartRenderView view) || !view.frozenLib$hasContents() || !view.frozenLib$contentsNear(pos)) return true;

		((SodiumMemberRenderer) renderer).frozenLib$cellDrawer().tile(model, state, pos, origin, slice, view);
		return false;
	}

	@WrapWithCondition(
		method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/FluidRenderer;render(Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/caffeinemc/mods/sodium/client/render/chunk/translucent_sorting/TranslucentGeometryCollector;Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildBuffers;)V"
		)
	)
	private boolean frozenLib$renderFluid(
		FluidRenderer renderer,
		LevelSlice slice,
		BlockState state,
		FluidState fluid,
		BlockPos pos,
		BlockPos origin,
		TranslucentGeometryCollector collector,
		ChunkBuildBuffers buffers
	) {
		if (!((Object) slice instanceof CellPartRenderView view) || !view.frozenLib$hasContents() && !view.frozenLib$hasFluids()) return true;

		frozenLib$renderCellFluid(renderer, slice, state, fluid, pos, origin, collector, buffers, view);
		return false;
	}

	@Unique
	private static void frozenLib$renderCellFluid(
		FluidRenderer renderer,
		LevelSlice slice,
		BlockState state,
		FluidState fluid,
		BlockPos pos,
		BlockPos origin,
		TranslucentGeometryCollector collector,
		ChunkBuildBuffers buffers,
		CellPartRenderView view
	) {
		final boolean fluids = view.frozenLib$hasFluids();
		final FluidState[] sides = fluids ? view.frozenLib$getFluidSides(pos) : null;
		final FluidSides.Sides geometry = sides == null || !state.getFluidState().isEmpty() ? null : FluidSides.of(state);
		view.frozenLib$enter(pos);
		if (fluids) DividedFluidRendering.beginTile(slice, pos, view, fluid);

		try {
			if (geometry != null && geometry.count() == sides.length) {
				for (int index = 0; index < sides.length; index++) {
					if (sides[index].isEmpty()) continue;
					DividedFluidRendering.beginSide(pos, index, geometry, sides, view);
					try {
						renderer.render(slice, state, sides[index], pos, origin, collector, buffers);
						if (DividedFluidRendering.needsInnerPass(state, geometry, index)) {
							DividedFluidRendering.beginInner();
							try {
								renderer.render(slice, state, sides[index], pos, origin, collector, buffers);
							} finally {
								DividedFluidRendering.endInner();
							}
						}
					} finally {
						DividedFluidRendering.endSide();
					}
				}
			} else {
				renderer.render(slice, state, fluid, pos, origin, collector, buffers);
			}
		} finally {
			if (fluids) DividedFluidRendering.endTile();
			view.frozenLib$leave();
		}
	}
}
