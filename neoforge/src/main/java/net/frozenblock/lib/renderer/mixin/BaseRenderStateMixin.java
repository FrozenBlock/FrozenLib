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

package net.frozenblock.lib.renderer.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import java.util.Map;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.renderer.FrozenLibRenderState;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.util.context.ContextKey;
import net.neoforged.neoforge.client.renderstate.BaseRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(BaseRenderState.class)
public abstract class BaseRenderStateMixin implements FrozenLibRenderState {

	@WrapWithCondition(
		method = "resetRenderData",
		at = @At(
			value = "INVOKE",
			target = "Ljava/util/Map;clear()V"
		)
	)
	private boolean frozenLib$keepFrozenLibData(Map<ContextKey<?>, Object> extensions) {
		final BaseRenderState state = BaseRenderState.class.cast(this);
		// These three RenderStates are manually reset by NeoForge at a strange time.
		if (!(state instanceof EntityRenderState || state instanceof MapRenderState || state instanceof MapRenderState.MapDecorationRenderState)) return false;
		if (!extensions.isEmpty()) extensions.keySet().removeIf(BaseRenderStateMixin::frozenLib$isForeign);
		return false;
	}

	@Unique
	private static boolean frozenLib$isForeign(ContextKey<?> key) {
		return !FrozenLibConstants.MOD_ID.equals(key.name().getNamespace());
	}
}
