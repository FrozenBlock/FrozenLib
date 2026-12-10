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

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class CastQuads {
	private static final EmbedThreadLocal<Reference2ObjectOpenHashMap<BakedQuad, BlockState>> CASTERS = EmbedThreadLocal.withInitial(Reference2ObjectOpenHashMap::new);

	public static boolean tracked() {
		return ShaderBlockIds.PRESENT || CellRendering.castListened();
	}

	public static void mark(BakedQuad quad, BlockState caster) {
		CASTERS.get().put(quad, caster);
	}

	@Nullable
	public static BlockState caster(BakedQuad quad) {
		final Reference2ObjectOpenHashMap<BakedQuad, BlockState> casters = CASTERS.get();
		return casters.isEmpty() ? null : casters.get(quad);
	}

	public static boolean isCast(@Nullable TextureAtlasSprite sprite) {
		return sprite != null && ((CastSprite) sprite).frozenLib$isCast();
	}

	public static BlockQuadOutput keepCastsLayered(BlockQuadOutput output, BlockQuadOutput opaque) {
		return (x, y, z, quad, instance) -> (isCast(quad.materialInfo().sprite()) ? output : opaque).put(x, y, z, quad, instance);
	}

	public static void clear() {
		final Reference2ObjectOpenHashMap<BakedQuad, BlockState> casters = CASTERS.get();
		if (!casters.isEmpty()) casters.clear();
	}
}
