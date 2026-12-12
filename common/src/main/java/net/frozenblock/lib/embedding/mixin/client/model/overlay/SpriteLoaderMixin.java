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

package net.frozenblock.lib.embedding.mixin.client.model.overlay;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import java.util.concurrent.Executor;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.impl.client.StillSprites;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.StitcherException;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.ReportedException;

@ClientOnly
@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderMixin {

	@Shadow
	@Final
	private Identifier location;

	@WrapMethod(method = "stitch")
	private SpriteLoader.Preparations frozenLib$stitchStillFrames(
		List<SpriteContents> sprites,
		int maxMipmapLevels,
		Executor executor,
		Operation<SpriteLoader.Preparations> original
	) {
		if (!this.location.equals(TextureAtlas.LOCATION_BLOCKS)) return original.call(sprites, maxMipmapLevels, executor);

		final List<SpriteContents> withStills = StillSprites.withStills(sprites);
		if (withStills == sprites) return original.call(sprites, maxMipmapLevels, executor);

		try {
			return original.call(withStills, maxMipmapLevels, executor);
		} catch (ReportedException exception) {
			if (!(exception.getCause() instanceof StitcherException)) throw exception;

			StillSprites.discard(withStills.subList(sprites.size(), withStills.size()));
			FrozenLibConstants.LOGGER.warn("Could not fit still copies of animated textures in the blocks atlas, encased blocks will animate");
			return original.call(sprites, maxMipmapLevels, executor);
		}
	}
}
