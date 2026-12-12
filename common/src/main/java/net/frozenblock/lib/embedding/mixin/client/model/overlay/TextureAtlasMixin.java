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

import net.frozenblock.lib.embedding.impl.client.BlockOverlays;
import net.frozenblock.lib.embedding.impl.client.StillSprites;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(TextureAtlas.class)
public abstract class TextureAtlasMixin {

	@Inject(method = "upload", at = @At("TAIL"))
	private void frozenLib$findStillFrames(SpriteLoader.Preparations preparations, CallbackInfo info) {
		if (!TextureAtlas.class.cast(this).location().equals(TextureAtlas.LOCATION_BLOCKS)) return;

		StillSprites.register(preparations.regions());
		BlockOverlays.stitched(preparations.regions());
	}
}
