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

package net.frozenblock.lib.embedding.mixin.client.chunk;

import java.util.List;
import java.util.function.BiConsumer;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.frozenblock.lib.embedding.impl.client.CellLightView;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.LoggedFluidRenderView;
import net.frozenblock.lib.embedding.impl.client.OverlayCasters;
import net.frozenblock.lib.embedding.impl.client.SectionContents;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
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

@ClientOnly
@Mixin(SectionCopy.class)
public abstract class SectionCopyMixin implements LoggedFluidRenderView, CellPartRenderView, CellLightView, OverlayCasters.Holder, SectionContents.Holder {
	@Shadow
	@Final
	private PalettedContainer<BlockState> section;

	@Unique
	@Nullable private SectionContents frozenLib$contents;
	@Unique private volatile long @Nullable [] frozenLib$casters;

	@Unique
	@Override
	public @Nullable SectionContents frozenLib$contents() {
		return this.frozenLib$contents;
	}

	@Unique
	@Override
	public long[] frozenLib$casters() {
		long[] casters = this.frozenLib$casters;
		if (casters == null) {
			casters = OverlayCasters.find(this.section, this.frozenLib$contents);
			this.frozenLib$casters = casters;
		}
		return casters;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void frozenLib$copyContents(LevelChunk levelChunk, int sectionIndex, CallbackInfo info) {
		final LevelChunkSection[] sections = levelChunk.getSections();
		if (sectionIndex < 0 || sectionIndex >= sections.length) return;

		final SectionCopy copy = SectionCopy.class.cast(this);
		this.frozenLib$contents = SectionContents.copy(sections[sectionIndex], (x, y, z) -> copy.getBlockState(new BlockPos(x, y, z)));
	}

	@Unique
	@Override
	public FluidState frozenLib$getLoggedFluid(BlockPos pos) {
		final SectionContents contents = this.frozenLib$contents;
		return contents == null ? LoggedFluidStorage.getEmptyState() : contents.loggedFluid(pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	@Override
	public FluidState @Nullable [] frozenLib$getFluidSides(BlockPos pos) {
		final SectionContents contents = this.frozenLib$contents;
		return contents == null ? null : contents.fluidSides(pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	@Override
	public List<Embed> frozenLib$getParts(BlockPos pos) {
		final SectionContents contents = this.frozenLib$contents;
		return contents == null ? List.of() : contents.parts(pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	@Override
	public @Nullable BlockState frozenLib$getEncased(BlockPos pos) {
		final EncasedTile cell = this.frozenLib$getEncasedCell(pos);
		return cell == null ? null : cell.state();
	}

	@Unique
	@Override
	public @Nullable EncasedTile frozenLib$getEncasedCell(BlockPos pos) {
		final SectionContents contents = this.frozenLib$contents;
		return contents == null ? null : contents.encased(pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	@Override
	public void frozenLib$forEachLight(BiConsumer<BlockPos, BlockState> consumer) {
		final SectionContents contents = this.frozenLib$contents;
		if (contents != null) contents.forEachLight(consumer);
	}

	@Unique
	@Override
	public boolean frozenLib$hasContents() {
		final SectionContents contents = this.frozenLib$contents;
		return contents != null && contents.hasContents();
	}

	@Unique
	@Override
	public boolean frozenLib$hasFluids() {
		final SectionContents contents = this.frozenLib$contents;
		return contents != null && contents.hasFluids();
	}

	@Unique
	@Override
	public boolean frozenLib$isFilled(BlockPos pos) {
		final SectionContents contents = this.frozenLib$contents;
		return contents != null && contents.isFilled(pos.getX(), pos.getY(), pos.getZ());
	}
}
