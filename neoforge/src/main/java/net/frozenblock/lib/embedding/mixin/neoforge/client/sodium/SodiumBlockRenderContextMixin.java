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

package net.frozenblock.lib.embedding.mixin.neoforge.client.sodium;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.impl.client.CastQuads;
import net.frozenblock.lib.embedding.impl.client.ShaderBlockIds;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(AbstractBlockRenderContext.class)
public abstract class SodiumBlockRenderContextMixin {

	@Shadow
	protected BlockState state;
	@Shadow
	protected BlockPos pos;

	@WrapWithCondition(
		method = "bufferDefaultModel",
		at = @At(
			value = "INVOKE",
			target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"
		),
		require = 0
	)
	private boolean frozenLib$drawCastAsItsCaster(Consumer<Object> consumer, Object quad, @Local BakedQuad baked) {
		final BlockState caster = CastQuads.caster(baked);
		if (caster == null) return true;

		final boolean listened = CellRendering.castListened();
		if (listened) CellRendering.beginCast(this.state, caster);
		ShaderBlockIds.begin(this, caster, this.pos);
		try {
			consumer.accept(quad);
		} finally {
			ShaderBlockIds.begin(this, this.state, this.pos);
			if (listened) CellRendering.endCast(this.state, caster);
		}
		return false;
	}
}
