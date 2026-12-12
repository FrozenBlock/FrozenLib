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

import it.unimi.dsi.fastutil.shorts.ShortOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortSet;
import java.util.List;
import net.frozenblock.lib.embedding.impl.LoggedChunkHolder;
import net.frozenblock.lib.embedding.impl.networking.CellContentsUpdatePacket;
import net.frozenblock.lib.embedding.impl.networking.LoggedFluidsUpdatePacket;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkHolder.class)
public abstract class ChunkHolderMixin implements LoggedChunkHolder {
	@Shadow
	@Final
	private LevelHeightAccessor levelHeightAccessor;
	@Shadow
	@Final
	private ChunkHolder.PlayerProvider playerProvider;

	@Unique
	private ShortSet @Nullable [] frozenLib$changedLoggedFluids;
	@Unique
	private ShortSet @Nullable [] frozenLib$changedContents;

	@Shadow
	@Nullable
	public abstract LevelChunk getTickingChunk();

	@Unique
	@Override
	public boolean frozenLib$loggedFluidChanged(BlockPos pos) {
		if (this.getTickingChunk() == null) return false;

		final boolean first = this.frozenLib$changedLoggedFluids == null;
		if (first) this.frozenLib$changedLoggedFluids = new ShortSet[this.levelHeightAccessor.getSectionsCount()];
		frozenLib$track(this.frozenLib$changedLoggedFluids, this.levelHeightAccessor.getSectionIndex(pos.getY()), pos);
		return first;
	}

	@Unique
	@Override
	public boolean frozenLib$contentsChanged(BlockPos pos) {
		if (this.getTickingChunk() == null) return false;

		final boolean first = this.frozenLib$changedContents == null;
		if (first) this.frozenLib$changedContents = new ShortSet[this.levelHeightAccessor.getSectionsCount()];
		frozenLib$track(this.frozenLib$changedContents, this.levelHeightAccessor.getSectionIndex(pos.getY()), pos);
		return first;
	}

	@Unique
	private static void frozenLib$track(ShortSet[] changes, int index, BlockPos pos) {
		ShortSet changed = changes[index];
		if (changed == null) {
			changed = new ShortOpenHashSet();
			changes[index] = changed;
		}
		changed.add(SectionPos.sectionRelativePos(pos));
	}

	@Inject(method = "broadcastChanges", at = @At("RETURN"))
	private void frozenLib$broadcastLoggedFluids(LevelChunk chunk, CallbackInfo info) {
		final ShortSet[] fluidChanges = this.frozenLib$changedLoggedFluids;
		final ShortSet[] contentChanges = this.frozenLib$changedContents;
		if (fluidChanges == null && contentChanges == null) return;

		this.frozenLib$changedLoggedFluids = null;
		this.frozenLib$changedContents = null;

		final List<ServerPlayer> players = this.playerProvider.getPlayers(chunk.getPos(), false);
		if (players.isEmpty()) return;

		for (int index = 0; index < this.levelHeightAccessor.getSectionsCount(); index++) {
			final SectionPos sectionPos = SectionPos.of(chunk.getPos(), this.levelHeightAccessor.getSectionYFromSectionIndex(index));
			final ShortSet changedFluids = fluidChanges == null ? null : fluidChanges[index];
			if (changedFluids != null) {
				final LoggedFluidsUpdatePacket packet = LoggedFluidsUpdatePacket.of(sectionPos, changedFluids, chunk.getSection(index));
				for (ServerPlayer player : players) NetworkingHelper.sendToPlayer(player, packet);
			}

			final ShortSet changedContents = contentChanges == null ? null : contentChanges[index];
			if (changedContents != null) {
				final CellContentsUpdatePacket packet = CellContentsUpdatePacket.of(sectionPos, changedContents, chunk.getSection(index));
				for (ServerPlayer player : players) NetworkingHelper.sendToPlayer(player, packet);
			}
		}
	}
}
