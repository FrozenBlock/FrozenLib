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

import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import java.util.Map;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.TerrainAltModelBlockRendererImpl;
import net.frozenblock.lib.embedding.mixin.fabric.client.SectionCompilerAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public final class CellBlockRendererImpl {

	public static @Nullable Object prepare(SectionCompiler compiler, Map<ChunkSectionLayer, SectionBufferBuilder> startedLayers, SectionBufferBuilderPack builders) {
		if (Renderer.get() != IndigoRenderer.INSTANCE) return null;
		final SectionCompilerAccessor section = (SectionCompilerAccessor) compiler;
		return new TerrainAltModelBlockRendererImpl(
			section.frozenLib$getAmbientOcclusion(),
			true,
			section.frozenLib$getBlockColors(),
			layer -> section.frozenLib$getOrBeginLayer(startedLayers, builders, layer)
		);
	}

	public static void tesselate(
		@Nullable Object prepared,
		ModelBlockRenderer renderer,
		BlockQuadOutput output,
		float x,
		float y,
		float z,
		BlockAndTintGetter level,
		BlockPos pos,
		BlockState state,
		BlockStateModel model,
		long seed
	) {
		if (prepared instanceof TerrainAltModelBlockRendererImpl terrain) {
			terrain.tesselateBlock(x, y, z, level, pos, state, model, seed);
		} else {
			renderer.tesselateBlock(output, x, y, z, level, pos, state, model, seed);
		}
	}
}
