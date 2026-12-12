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
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.CellPartSection;
import net.frozenblock.lib.embedding.impl.ChunkSectionContents;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.view.EmbedViews;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidReactions;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = Level.class, priority = 1100)
public abstract class LevelMixin {
	@Unique
	private int frozenLib$removing;
	@Unique
	@Nullable private Long2ObjectMap<LoggedFluidReactions.Restored> frozenLib$pendingRestores;

	@ModifyReturnValue(method = "getBlockState", at = @At("RETURN"))
	private BlockState frozenLib$partInContext(
		BlockState original,
		@Local(argsOnly = true) BlockPos pos
	) {
		return EmbedViews.anyOpen() ? EmbedViews.seen(Level.class.cast(this), pos, original) : original;
	}

	@ModifyReturnValue(method = "getBlockEntity", at = @At("RETURN"))
	private @Nullable BlockEntity frozenLib$partBlockEntity(
		@Nullable BlockEntity original,
		@Local(argsOnly = true) BlockPos pos
	) {
		return CellPartContext.isOpen() ? EmbedBlockEntities.inFrame(Level.class.cast(this), pos, original) : original;
	}

	@ModifyVariable(
		method = {
			"getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
			"getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;Ljava/util/List;I)V"
		},
		at = @At("HEAD"),
		argsOnly = true
	)
	private AABB frozenLib$entitiesAroundPart(AABB box) {
		return CellPartContext.offsetBox(Level.class.cast(this), box);
	}

	@ModifyExpressionValue(
		method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;isInValidBounds(Lnet/minecraft/core/BlockPos;)Z"
		)
	)
	private boolean frozenLib$setPartInContext(
		boolean inBounds,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true, ordinal = 0) int flags
	) {
		return CellPartContext.isOpen() ? CellPartContext.beginSet(Level.class.cast(this), pos, state, flags, inBounds) : inBounds;
	}

	@ModifyReturnValue(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
	private boolean frozenLib$endSetInContext(boolean result) {
		return CellPartContext.isOpen() ? CellPartContext.endSet(result) : result;
	}

	@ModifyVariable(
		method = {"removeBlock", "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z"},
		at = @At("HEAD"),
		argsOnly = true
	)
	private BlockPos frozenLib$beginRemoving(BlockPos pos) {
		this.frozenLib$removing++;
		return pos;
	}

	@ModifyReturnValue(
		method = {"removeBlock", "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z"},
		at = @At("RETURN")
	)
	private boolean frozenLib$endRemoving(boolean removed) {
		this.frozenLib$removing--;
		return removed;
	}

	@ModifyVariable(
		method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getBlock()Lnet/minecraft/world/level/block/Block;",
			ordinal = 0
		),
		argsOnly = true
	)
	private BlockState frozenLib$restoreCellContents(
		BlockState state,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "chunk") LevelChunk chunk
	) {
		final Level level = Level.class.cast(this);
		if (level.isClientSide()) return state;
		final ChunkSectionContents contents = ((CellPartSection) chunk.getSection(chunk.getSectionIndex(pos.getY()))).frozenLib$heldContents();
		if (contents == null || !contents.holds(LoggedFluidStorage.pack(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15))) return state;

		final LoggedFluidReactions.Restored restored = LoggedFluidReactions.restore(level, chunk, pos, state, this.frozenLib$removing > 0);
		if (restored == null) return state;
		if (restored.loggedWater() || restored.encased() != null) {
			if (this.frozenLib$pendingRestores == null) this.frozenLib$pendingRestores = new Long2ObjectOpenHashMap<>();
			this.frozenLib$pendingRestores.put(pos.asLong(), restored);
		}
		return restored.state();
	}

	@ModifyExpressionValue(
		method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/LevelChunk;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private @Nullable BlockState frozenLib$finishRestore(
		@Nullable BlockState previous,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true, ordinal = 0) int flags
	) {
		final Long2ObjectMap<LoggedFluidReactions.Restored> pending = this.frozenLib$pendingRestores;
		if (pending == null || pending.isEmpty()) return previous;
		final LoggedFluidReactions.Restored restored = pending.remove(pos.asLong());
		if (restored != null && previous != null) LoggedFluidReactions.finishRestore(Level.class.cast(this), pos, restored, flags);
		return previous;
	}
}
