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
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderCache;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
import net.frozenblock.lib.embedding.impl.client.CastQuads;
import net.frozenblock.lib.embedding.impl.client.sodium.SodiumCellDrawer;
import net.frozenblock.lib.embedding.impl.client.sodium.SodiumMemberLight;
import net.frozenblock.lib.embedding.impl.client.sodium.SodiumMemberRenderer;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Pseudo
@Mixin(BlockRenderer.class)
public abstract class BlockRendererMixin implements SodiumMemberRenderer {
	@Shadow
	@Final
	private Vector3f posOffset;

	@Unique
	@Nullable private Vec3 frozenLib$memberOffset;
	@Unique
	@Nullable private SodiumCellDrawer frozenLib$cellDrawer;

	@Inject(
		method = "renderModel",
		at = @At(
			value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/model/color/ColorProviderRegistry;getColorProvider(Lnet/minecraft/world/level/block/Block;)Lnet/caffeinemc/mods/sodium/client/model/color/ColorProvider;"
		)
	)
	private void frozenLib$offsetMember(CallbackInfo info) {
		final Vec3 offset = this.frozenLib$memberOffset;
		if (offset != null) this.posOffset.add((float) offset.x, (float) offset.y, (float) offset.z);
	}

	@ModifyExpressionValue(
		method = "processQuad",
		at = @At(
			value = "FIELD",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;forceOpaque:Z",
			opcode = Opcodes.GETFIELD
		)
	)
	private boolean frozenLib$keepMemberTranslucency(
		boolean original,
		@Local(argsOnly = true) MutableQuadViewImpl quad
	) {
		if (!original || CastQuads.isCast(quad.cachedSprite())) return false;
		return this.frozenLib$memberOffset == null || quad.getRenderType() != ChunkSectionLayer.TRANSLUCENT;
	}

	@Unique
	@Override
	public void frozenLib$beginMember(Vec3 offset, @Nullable BlockPos light) {
		this.frozenLib$memberOffset = offset;
		((SodiumMemberLight) this).frozenLib$lightAt(light);
	}

	@Unique
	@Override
	public void frozenLib$endMember() {
		this.frozenLib$memberOffset = null;
		((SodiumMemberLight) this).frozenLib$lightAt(null);
	}

	@Unique
	@Override
	public void frozenLib$beginSection(BlockRenderCache cache, BuiltSectionInfo.Builder renderData) {
		this.frozenLib$cellDrawer().section(cache, renderData);
	}

	@Unique
	@Override
	public SodiumCellDrawer frozenLib$cellDrawer() {
		if (this.frozenLib$cellDrawer == null) this.frozenLib$cellDrawer = new SodiumCellDrawer(BlockRenderer.class.cast(this));
		return this.frozenLib$cellDrawer;
	}
}
