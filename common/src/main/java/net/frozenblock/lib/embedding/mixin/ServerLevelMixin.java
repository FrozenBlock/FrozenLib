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

package net.frozenblock.lib.embedding.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.HeldFluidScope;
import net.frozenblock.lib.embedding.impl.LayerSnowfall;
import net.frozenblock.lib.embedding.impl.LoggedFluidReactions;
import net.frozenblock.lib.embedding.impl.networking.CellPartEventPacket;
import net.frozenblock.lib.embedding.impl.networking.EmbedBlockEventPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

	@Unique
	private int frozenLib$contentTickSeed = RandomSource.create().nextInt();

	@ModifyExpressionValue(
		method = "tickBlock",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;is(Ljava/lang/Object;)Z"
		)
	)
	private boolean frozenLib$tickParts(
		boolean original,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) Block type,
		@Local(name = "state") BlockState state
	) {
		if (EmbedRulesImpl.mayHoldContent(state)) EmbeddedBlocksImpl.tickPart(ServerLevel.class.cast(this), pos, type);
		return original;
	}

	@Inject(method = "addFreshEntity", at = @At("HEAD"))
	private void frozenLib$spawnAtPart(Entity entity, CallbackInfoReturnable<Boolean> info) {
		CellPartContext.offsetSpawn(ServerLevel.class.cast(this), entity);
	}

	@ModifyExpressionValue(
		method = "tickFluid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$tickLoggedFluid(
		FluidState original,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) Fluid type
	) {
		return original.isEmpty() ? EmbeddedFluidsImpl.tickedFluid(ServerLevel.class.cast(this), pos, type) : original;
	}

	@Inject(method = "tickChunk", at = @At("TAIL"))
	private void frozenLib$randomTickContents(LevelChunk chunk, int tickSpeed, CallbackInfo info) {
		if (tickSpeed <= 0) return;
		this.frozenLib$contentTickSeed = EmbeddedBlocksImpl.randomTickContents(ServerLevel.class.cast(this), chunk, tickSpeed, this.frozenLib$contentTickSeed);
	}

	@WrapOperation(
		method = "tickPrecipitation",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private boolean frozenLib$freezeHeldWater(Biome biome, LevelReader level, BlockPos pos, Operation<Boolean> original) {
		return HeldFluidScope.test(() -> original.call(biome, level, pos));
	}

	@WrapOperation(
		method = "tickPrecipitation",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private boolean frozenLib$snowIntoHosts(Biome biome, LevelReader level, BlockPos pos, Operation<Boolean> original) {
		return HeldFluidScope.test(() -> original.call(biome, level, pos));
	}

	@WrapOperation(
		method = "tickPrecipitation",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
			ordinal = 0
		)
	)
	private boolean frozenLib$encaseInIce(ServerLevel level, BlockPos pos, BlockState ice, Operation<Boolean> original) {
		if (!(level.getBlockState(pos).getBlock() instanceof LiquidBlock)) return LoggedFluidReactions.freeze(level, pos);
		return original.call(level, pos, ice);
	}

	@WrapOperation(
		method = "tickPrecipitation",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
			ordinal = 2
		)
	)
	private boolean frozenLib$snowIntoTiles(ServerLevel level, BlockPos pos, BlockState snow, Operation<Boolean> original) {
		if (LayerSnowfall.vanillaPlaces(level, pos)) return original.call(level, pos, snow);
		return LayerSnowfall.fall(level, pos, snow, level.getGameRules().get(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT));
	}

	@Inject(method = "sendBlockUpdated", at = @At("HEAD"))
	private void frozenLib$sendPartBlockEntities(BlockPos pos, BlockState old, BlockState current, int updateFlags, CallbackInfo info) {
		EmbedBlockEntities.markDirty(ServerLevel.class.cast(this), pos);
	}

	@WrapMethod(method = "doBlockEvent")
	private boolean frozenLib$partBlockEvent(BlockEventData eventData, Operation<Boolean> original) {
		final ServerLevel level = ServerLevel.class.cast(this);
		final BlockPos pos = eventData.pos();
		if (level.getBlockState(pos).is(eventData.block())) return original.call(eventData);

		final Embed part = EmbedBlockEntities.eventPart(level, pos, eventData.block());
		if (part == null) return original.call(eventData);

		if (CellPartContext.call(level, pos, part, () -> part.state().triggerEvent(level, pos, eventData.paramA(), eventData.paramB()))) {
			EmbedBlockEventPacket.broadcast(level, pos, part, eventData.paramA(), eventData.paramB());
		}

		return false;
	}

	@WrapMethod(method = "levelEvent")
	private void frozenLib$partLevelEvent(@Nullable Entity source, int type, BlockPos pos, int data, Operation<Void> original) {
		final ServerLevel level = ServerLevel.class.cast(this);
		final CellPartContext.Frame frame = CellPartContext.owner(level, pos);
		final Embed part = frame == null ? null : frame.part();
		if (part == null) {
			original.call(source, type, pos, data);
			return;
		}

		CellPartEventPacket.broadcast(level, source instanceof Player player ? player : null, type, pos, data, part);
	}
}
