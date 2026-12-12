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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.client.CellMeshing;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.Drapes;
import net.frozenblock.lib.embedding.impl.client.LoggedFluidRenderView;
import net.frozenblock.lib.embedding.impl.client.OverlayCasters;
import net.frozenblock.lib.embedding.impl.client.SectionCompileOutputs;
import net.frozenblock.lib.embedding.impl.client.SectionContents;
import net.frozenblock.lib.embedding.impl.client.VanillaCellDrawer;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(RenderSectionRegion.class)
public abstract class RenderSectionRegionMixin implements CellPartRenderView, LoggedFluidRenderView, SectionCompileOutputs {
	@Shadow
	@Final
	private int minSectionX;
	@Shadow
	@Final
	private int minSectionY;
	@Shadow
	@Final
	private int minSectionZ;

	@Unique
	private boolean frozenLib$inCell;
	@Unique
	private long frozenLib$cell;
	@Unique
	private byte frozenLib$contents;
	@Unique
	private byte frozenLib$fluids;
	@Unique
	private byte frozenLib$casting;
	@Unique
	@Nullable private Drapes.Cache frozenLib$castCache;
	@Unique
	private long frozenLib$reachedSection = Long.MAX_VALUE;
	@Unique
	private long[] frozenLib$reachedTiles = OverlayCasters.NONE;
	@Unique
	@Nullable private VanillaCellDrawer frozenLib$cellDrawer;
	@Unique
	private long frozenLib$nearSection = Long.MAX_VALUE;
	@Unique
	private long[] frozenLib$nearTiles = OverlayCasters.NONE;

	@ModifyReturnValue(method = "getBlockState", at = @At("RETURN"))
	private BlockState frozenLib$occludeFilledNeighbor(
		BlockState original,
		@Local(argsOnly = true) BlockPos pos
	) {
		return this.frozenLib$inCell ? this.frozenLib$seenFromCell(original, pos) : original;
	}

	@Unique
	private BlockState frozenLib$seenFromCell(BlockState original, BlockPos pos) {
		if (original.isAir() || original.isSolidRender() || pos.asLong() == this.frozenLib$cell) return original;
		return this.frozenLib$isFilled(pos) ? CellPartRules.occluder() : original;
	}

	@Unique
	@Override
	public FluidState @Nullable [] frozenLib$getFluidSides(BlockPos pos) {
		return ((CellPartRenderView) this.frozenLib$sectionOf(pos)).frozenLib$getFluidSides(pos);
	}

	@ModifyReturnValue(method = "getFluidState", at = @At("RETURN"))
	private FluidState frozenLib$addLoggedFluid(FluidState original, @Local(argsOnly = true) BlockPos pos) {
		return this.frozenLib$hasFluids() && original.isEmpty() ? this.frozenLib$getLoggedFluid(pos) : original;
	}

	@Unique
	@Override
	public FluidState frozenLib$getLoggedFluid(BlockPos pos) {
		return ((LoggedFluidRenderView) this.frozenLib$sectionOf(pos)).frozenLib$getLoggedFluid(pos);
	}

	@Unique
	@Override
	public List<Embed> frozenLib$getParts(BlockPos pos) {
		return ((CellPartRenderView) this.frozenLib$sectionOf(pos)).frozenLib$getParts(pos);
	}

	@Unique
	@Override
	public @Nullable BlockState frozenLib$getEncased(BlockPos pos) {
		return ((CellPartRenderView) this.frozenLib$sectionOf(pos)).frozenLib$getEncased(pos);
	}

	@Unique
	@Override
	public @Nullable EncasedTile frozenLib$getEncasedCell(BlockPos pos) {
		return ((CellPartRenderView) this.frozenLib$sectionOf(pos)).frozenLib$getEncasedCell(pos);
	}

	@Unique
	@Override
	public boolean frozenLib$isFilled(BlockPos pos) {
		return ((CellPartRenderView) this.frozenLib$sectionOf(pos)).frozenLib$isFilled(pos);
	}

	@Unique
	@Override
	public boolean frozenLib$mayCast() {
		if (this.frozenLib$casting == 0) {
			this.frozenLib$casting = 1;
			for (SectionCopy section : ((RenderSectionRegionAccessor) this).frozenLib$getSections()) {
				if (((OverlayCasters.Holder) section).frozenLib$casters().length > 0) {
					this.frozenLib$casting = 2;
					break;
				}
			}
		}
		return this.frozenLib$casting == 2;
	}

	@Unique
	@Override
	public long @Nullable [] frozenLib$sectionCasters(int sectionX, int sectionY, int sectionZ) {
		final SectionCopy section = this.frozenLib$sectionAt(sectionX, sectionY, sectionZ);
		return section == null ? null : ((OverlayCasters.Holder) section).frozenLib$casters();
	}

	@Unique
	@Override
	public long @Nullable [] frozenLib$sectionContents(int sectionX, int sectionY, int sectionZ) {
		final SectionCopy section = this.frozenLib$sectionAt(sectionX, sectionY, sectionZ);
		final SectionContents contents = section == null ? null : ((SectionContents.Holder) section).frozenLib$contents();
		return contents == null || !contents.hasContents() ? null : contents.tiles();
	}

	@Unique
	@Nullable
	private SectionCopy frozenLib$sectionAt(int sectionX, int sectionY, int sectionZ) {
		final int x = sectionX - this.minSectionX;
		final int y = sectionY - this.minSectionY;
		final int z = sectionZ - this.minSectionZ;
		if (x < 0 || y < 0 || z < 0 || x >= RenderSectionRegion.SIZE || y >= RenderSectionRegion.SIZE || z >= RenderSectionRegion.SIZE) return null;
		return ((RenderSectionRegionAccessor) this).frozenLib$getSection(sectionX, sectionY, sectionZ);
	}

	@Unique
	@Override
	public boolean frozenLib$contentsNear(BlockPos pos) {
		if (!this.frozenLib$hasContents()) return false;

		final int sectionX = SectionPos.blockToSectionCoord(pos.getX());
		final int sectionY = SectionPos.blockToSectionCoord(pos.getY());
		final int sectionZ = SectionPos.blockToSectionCoord(pos.getZ());
		final long section = SectionPos.asLong(sectionX, sectionY, sectionZ);
		if (section != this.frozenLib$nearSection) {
			this.frozenLib$nearTiles = CellMeshing.near(this, sectionX, sectionY, sectionZ);
			this.frozenLib$nearSection = section;
		}

		return CellMeshing.near(this.frozenLib$nearTiles, pos);
	}

	@Unique
	@Override
	public long[] frozenLib$reached(BlockPos pos) {
		final int sectionX = SectionPos.blockToSectionCoord(pos.getX());
		final int sectionY = SectionPos.blockToSectionCoord(pos.getY());
		final int sectionZ = SectionPos.blockToSectionCoord(pos.getZ());
		final long section = SectionPos.asLong(sectionX, sectionY, sectionZ);
		if (section != this.frozenLib$reachedSection) {
			this.frozenLib$reachedTiles = Drapes.reached(this, sectionX, sectionY, sectionZ);
			this.frozenLib$reachedSection = section;
		}

		return this.frozenLib$reachedTiles;
	}

	@Unique
	@Override
	public Drapes.Cache frozenLib$castCache() {
		if (this.frozenLib$castCache == null) this.frozenLib$castCache = new Drapes.Cache();
		return this.frozenLib$castCache;
	}

	@Unique
	@Override
	public boolean frozenLib$casts(BlockPos pos) {
		return OverlayCasters.holds(((OverlayCasters.Holder) this.frozenLib$sectionOf(pos)).frozenLib$casters(), pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	private SectionCopy frozenLib$sectionOf(BlockPos pos) {
		return ((RenderSectionRegionAccessor) this).frozenLib$getSection(
			SectionPos.blockToSectionCoord(pos.getX()),
			SectionPos.blockToSectionCoord(pos.getY()),
			SectionPos.blockToSectionCoord(pos.getZ())
		);
	}

	@Unique
	@Override
	public boolean frozenLib$hasContents() {
		if (this.frozenLib$contents == 0) {
			this.frozenLib$contents = 1;
			for (SectionCopy section : ((RenderSectionRegionAccessor) this).frozenLib$getSections()) {
				if (((CellPartRenderView) section).frozenLib$hasContents()) {
					this.frozenLib$contents = 2;
					break;
				}
			}
		}

		return this.frozenLib$contents == 2;
	}

	@Unique
	@Override
	public boolean frozenLib$hasFluids() {
		if (this.frozenLib$fluids == 0) {
			this.frozenLib$fluids = 1;
			for (SectionCopy section : ((RenderSectionRegionAccessor) this).frozenLib$getSections()) {
				if (((CellPartRenderView) section).frozenLib$hasFluids()) {
					this.frozenLib$fluids = 2;
					break;
				}
			}
		}

		return this.frozenLib$fluids == 2;
	}

	@Unique
	@Override
	public void frozenLib$enter(BlockPos pos) {
		if (!this.frozenLib$hasContents()) return;
		this.frozenLib$cell = pos.asLong();
		this.frozenLib$inCell = true;
	}

	@Unique
	@Override
	public void frozenLib$leave() {
		this.frozenLib$inCell = false;
	}

	@Unique
	@Override
	public void frozenLib$setCellDrawer(@Nullable VanillaCellDrawer drawer) {
		this.frozenLib$cellDrawer = drawer;
	}

	@Unique
	@Override
	public @Nullable VanillaCellDrawer frozenLib$cellDrawer() {
		return this.frozenLib$cellDrawer;
	}
}
