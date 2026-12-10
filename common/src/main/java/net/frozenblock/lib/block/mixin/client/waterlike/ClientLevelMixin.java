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

package net.frozenblock.lib.block.mixin.client.waterlike;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.frozenblock.lib.block.api.waterlike.WaterLikeBlock;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@ClientOnly
@Mixin(ClientLevel.class)
public class ClientLevelMixin {

	@ModifyExpressionValue(
		method = "doAnimateTick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FluidState;getDripParticle()Lnet/minecraft/core/particles/ParticleOptions;"
		)
	)
	public ParticleOptions frozenLib$useWaterLikeDripParticle(
		ParticleOptions original,
		@Local(name = "state") BlockState state,
		@Local(argsOnly = true) BlockPos.MutableBlockPos pos,
		@Share("frozenLib$waterLikeBlock") LocalRef<WaterLikeBlock> waterLikeRef
	) {
		final BlockState waterLikeState = EmbeddedBlocksImpl.waterLikeState(ClientLevel.class.cast(this), pos, state);
		final WaterLikeBlock waterLikeBlock = waterLikeState.getBlock() instanceof WaterLikeBlock block ? block : null;
		waterLikeRef.set(waterLikeBlock);
		return waterLikeBlock != null ? waterLikeBlock.dripParticle() : original;
	}

	@ModifyArg(
		method = "doAnimateTick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/util/RandomSource;nextInt(I)I",
			ordinal = 0
		),
		slice = @Slice(
			from = @At(
				value = "INVOKE",
				target = "Lnet/minecraft/world/level/material/FluidState;getDripParticle()Lnet/minecraft/core/particles/ParticleOptions;"
			)
		)
	)
	public int frozenLib$useWaterLikeDripParticleChance(int chance, @Share("frozenLib$waterLikeBlock") LocalRef<WaterLikeBlock> waterLikeRef) {
		final WaterLikeBlock waterLikeBlock = waterLikeRef.get();
		return waterLikeBlock != null ? waterLikeBlock.dripParticleChance() : chance;
	}

	@ModifyArg(
		method = "doAddParticle(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDDDD)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/particle/ParticleEngine;createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;"
		),
		index = 0
	)
	private ParticleOptions frozenLib$replaceWithWaterLikeParticles(ParticleOptions options, double x, double y, double z, double xa, double ya, double za) {
		final boolean bubble = options == ParticleTypes.BUBBLE;
		if (!bubble && options != ParticleTypes.SPLASH) return options;

		final ClientLevel level = ClientLevel.class.cast(this);
		final BlockPos pos = BlockPos.containing(x, y, z);
		final BlockState state = EmbeddedBlocksImpl.waterLikeState(level, pos, level.getBlockState(pos));
		if (!(state.getBlock() instanceof WaterLikeBlock waterLikeBlock)) return options;
		return bubble ? waterLikeBlock.bubbleParticle() : waterLikeBlock.splashParticle();
	}
}
