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

package net.frozenblock.lib.embedding.mixin.client.sodium.chunk;

import net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSection;
import net.frozenblock.lib.embedding.impl.client.OverlayCasters;
import net.frozenblock.lib.embedding.impl.client.SectionContents;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Pseudo
@Mixin(ClonedChunkSection.class)
public abstract class ClonedChunkSectionMixin implements SectionContents.Holder, OverlayCasters.Holder {
	@Unique
	@Nullable private SectionContents frozenLib$sectionContents;
	@Unique
	private volatile long @Nullable [] frozenLib$casters;

	@Shadow
	public abstract @Nullable PalettedContainerRO<BlockState> getBlockData();

	@Unique
	@Override
	public long[] frozenLib$casters() {
		long[] casters = this.frozenLib$casters;
		if (casters == null) {
			casters = OverlayCasters.find(this.getBlockData(), this.frozenLib$sectionContents);
			this.frozenLib$casters = casters;
		}
		return casters;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void frozenLib$copyContents(Level level, LevelChunk chunk, @Nullable LevelChunkSection section, SectionPos pos, CallbackInfo info) {
		if (section == null) return;

		final PalettedContainerRO<BlockState> blocks = this.getBlockData();
		this.frozenLib$sectionContents = SectionContents.copy(
			section,
			(x, y, z) -> blocks == null
				? Blocks.AIR.defaultBlockState()
				: blocks.get(x, y, z)
		);
	}

	@Unique
	@Override
	public @Nullable SectionContents frozenLib$contents() {
		return this.frozenLib$sectionContents;
	}
}
