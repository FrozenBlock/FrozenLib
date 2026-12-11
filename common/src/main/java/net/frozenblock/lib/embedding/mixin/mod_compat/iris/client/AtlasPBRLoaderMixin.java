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

package net.frozenblock.lib.embedding.mixin.mod_compat.iris.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.Optional;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.client.StillSprites;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@ClientOnly
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pbr.loader.AtlasPBRLoader")
public abstract class AtlasPBRLoaderMixin {

	@Unique
	private static final EmbedThreadLocal<StillSprites.Frame> FROZENLIB$STILL = EmbedThreadLocal.create();

	@Inject(method = "createPBRSprite", at = @At("HEAD"), require = 0)
	private void frozenLib$forgetStill(CallbackInfoReturnable<?> info) {
		FROZENLIB$STILL.remove();
	}

	@WrapOperation(
		method = "createPBRSprite",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/resources/ResourceManager;getResource(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;"
		),
		require = 0
	)
	private Optional<Resource> frozenLib$readStillFromItsSource(
		ResourceManager manager,
		Identifier location,
		Operation<Optional<Resource>> original,
		@Local(argsOnly = true) TextureAtlasSprite sprite
	) {
		final StillSprites.Frame frame = StillSprites.frame(sprite.contents().name());
		if (frame == null) return original.call(manager, location);

		final Optional<Resource> source = original.call(manager, StillSprites.sourceFile(location));
		if (source.isPresent()) FROZENLIB$STILL.set(frame);
		return source;
	}

	@WrapOperation(
		method = "createPBRSprite",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/resources/Resource;metadata()Lnet/minecraft/server/packs/resources/ResourceMetadata;"
		),
		require = 0
	)
	private ResourceMetadata frozenLib$stillHasNoAnimation(Resource resource, Operation<ResourceMetadata> original) {
		return FROZENLIB$STILL.get() != null ? ResourceMetadata.EMPTY : original.call(resource);
	}

	@WrapOperation(
		method = "createPBRSprite",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/platform/NativeImage;read(Ljava/io/InputStream;)Lcom/mojang/blaze3d/platform/NativeImage;"
		),
		require = 0
	)
	private NativeImage frozenLib$cropToTheStillFrame(InputStream input, Operation<NativeImage> original) {
		final NativeImage sheet = original.call(input);
		final StillSprites.Frame frame = FROZENLIB$STILL.get();
		if (frame == null) return sheet;

		FROZENLIB$STILL.remove();
		final NativeImage cropped = StillSprites.crop(frame, sheet);
		if (cropped != sheet) sheet.close();
		return cropped;
	}
}
