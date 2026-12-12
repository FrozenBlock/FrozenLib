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

package net.frozenblock.lib.embedding.mixin.client.sodium.model;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.frozenblock.lib.embedding.impl.client.CellMeshing;
import net.frozenblock.lib.embedding.impl.client.CastQuads;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.sodium.SodiumMemberLight;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Pseudo
@Mixin(AbstractBlockRenderContext.class)
public abstract class AbstractBlockRenderContextMixin implements SodiumMemberLight {
	@Shadow
	protected LevelSlice slice;
	@Shadow
	protected BlockState state;

	@Unique
	@Nullable private BlockPos frozenLib$lightPos;

	@Unique
	@Override
	public void frozenLib$lightAt(@Nullable BlockPos pos) {
		this.frozenLib$lightPos = pos;
	}

	@ModifyExpressionValue(
		method = "shadeQuad",
		at = @At(
			value = "FIELD",
			target = "Lnet/caffeinemc/mods/sodium/client/render/model/AbstractBlockRenderContext;pos:Lnet/minecraft/core/BlockPos;",
			opcode = Opcodes.GETFIELD
		)
	)
	private BlockPos frozenLib$lightMemberWhereItSits(BlockPos original) {
		final BlockPos light = this.frozenLib$lightPos;
		return light != null ? light : original;
	}

	@ModifyExpressionValue(
		method = "bufferDefaultModel",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/model/MutableQuadViewImpl;fromBakedQuad(Lnet/minecraft/client/resources/model/geometry/BakedQuad;)Lnet/caffeinemc/mods/sodium/client/render/model/MutableQuadViewImpl;"
		)
	)
	private MutableQuadViewImpl frozenLib$markCastSprite(
		MutableQuadViewImpl quad,
		@Local(name = "q") BakedQuad baked
	) {
		final TextureAtlasSprite sprite = baked.materialInfo().sprite();
		if (CastQuads.isCast(sprite)) quad.cachedSprite(sprite);
		return quad;
	}

	@ModifyReturnValue(method = "shouldDrawSide", at = @At("RETURN"))
	private boolean frozenLib$cullAgainstCellContents(
		boolean original,
		@Local(argsOnly = true) Direction facing,
		@Local(name = "neighborBlockState") BlockState neighbor
	) {
		if (!original) return false;

		if (!((Object) this.slice instanceof CellPartRenderView view) || !view.frozenLib$hasContents()) return true;
		return CellMeshing.shouldRenderFace(this.state, neighbor, facing);
	}
}
