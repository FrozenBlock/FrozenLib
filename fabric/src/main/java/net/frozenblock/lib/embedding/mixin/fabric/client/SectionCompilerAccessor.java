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

package net.frozenblock.lib.embedding.mixin.fabric.client;

import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import java.util.Map;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@ClientOnly
@Mixin(SectionCompiler.class)
public interface SectionCompilerAccessor {

	@Accessor("ambientOcclusion")
	boolean frozenLib$getAmbientOcclusion();

	@Accessor("blockColors")
	BlockColors frozenLib$getBlockColors();

	@Invoker("getOrBeginLayer")
	SectionBufferBuilder frozenLib$getOrBeginLayer(Map<ChunkSectionLayer, SectionBufferBuilder> startedLayers, SectionBufferBuilderPack builders, ChunkSectionLayer layer);
}
