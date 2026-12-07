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

package net.frozenblock.lib.renderer.mixin.shader;

import java.util.List;
import net.frozenblock.lib.renderer.shader.DefaultUniformEvents;
import net.frozenblock.lib.renderer.shader.FrozenLibDefaultUniform;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.resources.model.ModelManager;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Shadow
	@Final
	private GameRenderState gameRenderState;

	@Unique
	private @Nullable List<? extends FrozenLibDefaultUniform> frozenLib$defaultUniforms;

	@Inject(method = "<init>", at = @At("RETURN"))
	public void frozenLib$registerDefaultUniforms(
		Minecraft minecraft,
		FirstPersonHandsAndItemsRenderer firstPersonHandsAndItemsRenderer,
		ModelManager modelManager,
		ItemModelResolver itemModelResolver,
		CallbackInfo info
	) {
		final DefaultUniformEvents.Register.Context defaultUniformRegistry = new DefaultUniformEvents.Register.Context();
		DefaultUniformEvents.REGISTER.invoker().register(defaultUniformRegistry);

		final List<FrozenLibDefaultUniform> newDefaultUniforms = defaultUniformRegistry.newDefaultUniforms();
		if (newDefaultUniforms.isEmpty()) {
			this.frozenLib$defaultUniforms = null;
		} else {
			this.frozenLib$defaultUniforms = newDefaultUniforms;
		}
	}

	@Inject(method = "close", at = @At("HEAD"))
	public void frozenLib$closeDefaultUniforms(CallbackInfo info) {
		if (this.frozenLib$defaultUniforms == null) return;

		for (FrozenLibDefaultUniform defaultUniform : this.frozenLib$defaultUniforms) {
			try {
				defaultUniform.close();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}
	}

	@Inject(
		method = "render",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/GlobalSettingsUniform;update(IIDJFILnet/minecraft/world/phys/Vec3;Z)V"
		)
	)
	public void frozenLib$updateDefaultUniforms(CallbackInfo info) {
		if (this.frozenLib$defaultUniforms == null) return;

		for (FrozenLibDefaultUniform defaultUniform : this.frozenLib$defaultUniforms) defaultUniform.update(this.gameRenderState);
	}
}
