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

package net.frozenblock.lib.embedding.mixin.chunk;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartSection;
import net.frozenblock.lib.embedding.impl.CellReplaceContext;
import net.frozenblock.lib.embedding.impl.ChunkSectionContents;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin implements EmbedBlockEntities.Holder {
	@Shadow
	@Final
	private Level level;

	@Unique
	private volatile Long2ObjectMap<List<BlockEntity>> frozenLib$embedBlockEntities = Long2ObjectMaps.emptyMap();

	@Unique
	@Override
	public Long2ObjectMap<List<BlockEntity>> frozenLib$embedBlockEntities() {
		return this.frozenLib$embedBlockEntities;
	}

	@Unique
	@Override
	public void frozenLib$setEmbedBlockEntities(Long2ObjectMap<List<BlockEntity>> map) {
		this.frozenLib$embedBlockEntities = map;
	}

	@Inject(method = "registerAllBlockEntitiesAfterLevelLoad", at = @At("TAIL"))
	private void frozenLib$loadEmbedBlockEntities(CallbackInfo info) {
		EmbedBlockEntities.load(this.level, LevelChunk.class.cast(this));
	}

	@Inject(method = "clearAllBlockEntities", at = @At("TAIL"))
	private void frozenLib$unloadEmbedBlockEntities(CallbackInfo info) {
		EmbedBlockEntities.unload(LevelChunk.class.cast(this));
	}

	@ModifyReturnValue(method = "setBlockState", at = @At("RETURN"))
	private @Nullable BlockState frozenLib$recheckContents(
		@Nullable BlockState previous,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) int flags
	) {
		if (previous == null) return null;

		final LevelChunk chunk = LevelChunk.class.cast(this);
		final LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
		final ChunkSectionContents contents = ((CellPartSection) section).frozenLib$heldContents();
		if (contents == null) return previous;

		if (EmbedBlockEntities.isPromoting()) EmbedBlockEntities.promoted(this.level, chunk, pos);
		frozenLib$recheckContents(this.level, section, contents, pos, flags);
		return previous;
	}

	@Unique
	private static void frozenLib$recheckContents(
		Level level,
		LevelChunkSection section,
		ChunkSectionContents contents,
		BlockPos pos,
		@Block.UpdateFlags int flags
	) {
		final int x = pos.getX() & 15;
		final int y = pos.getY() & 15;
		final int z = pos.getZ() & 15;
		final short key = LoggedFluidStorage.pack(x, y, z);

		if (!level.isClientSide()) {
			final PalettedContainer<FluidState> fluids = contents.loggedFluids;
			final FluidState logged = fluids == null ? LoggedFluidStorage.getEmptyState() : fluids.get(x, y, z);
			if (!logged.isEmpty()) {
				level.scheduleTick(pos, logged.getType(), logged.getType().getTickDelay(level));
				if (!logged.isSource() && contents.sides != null) EmbeddedFluidsImpl.scheduleOtherSides(level, level, pos, logged.getType(), contents.sides.get(key));
			}

			if (contents.fluidChanged) {
				contents.fluidChanged = false;
				EmbeddedFluidsImpl.resync(level, pos);
			}

			final List<Embed> parts = contents.parts == null ? null : contents.parts.get(key);
			if (parts != null && !parts.isEmpty()) {
				EmbeddedBlocksImpl.validate(
					level,
					pos,
					section.getBlockState(x, y, z),
					parts,
					(flags & Block.UPDATE_SUPPRESS_DROPS) == 0 && !CellReplaceContext.isActive()
				);
			}
		}
		final BlockState primary = section.getBlockState(x, y, z);
		if (!EmbedRulesImpl.mayHoldContent(primary) && contents.holds(key)) EmbedRulesImpl.markMayHoldContent(primary);
	}

	@ModifyExpressionValue(
		method = "postProcessGeneration",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$tickLoggedFluid(
		FluidState original,
		@Local(name = "blockPos") BlockPos blockPos
	) {
		return EmbeddedFluidsImpl.cellFluid(LevelChunk.class.cast(this), blockPos, original);
	}
}
