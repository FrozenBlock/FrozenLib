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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Arrays;
import java.util.List;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.caffeinemc.mods.sodium.client.world.cloned.ChunkRenderContext;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.client.CellMeshing;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.Drapes;
import net.frozenblock.lib.embedding.impl.client.LoggedFluidRenderView;
import net.frozenblock.lib.embedding.impl.client.OverlayCasters;
import net.frozenblock.lib.embedding.impl.client.SectionContents;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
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
@Mixin(LevelSlice.class)
public abstract class LevelSliceMixin implements CellPartRenderView, LoggedFluidRenderView {
	@Shadow
	@Final
	private static int SECTION_ARRAY_SIZE;
	@Shadow
	private int originBlockX;
	@Shadow
	private int originBlockY;
	@Shadow
	private int originBlockZ;
	@Shadow
	private BoundingBox volume;

	@Unique
	private SectionContents @Nullable [] frozenLib$sections;
	@Unique
	private boolean frozenLib$hasContents;
	@Unique
	private boolean frozenLib$hasFluids;
	@Unique
	private OverlayCasters.Holder @Nullable [] frozenLib$clones;
	@Unique
	private byte frozenLib$casting;
	@Unique
	@Nullable private Drapes.Cache frozenLib$castCache;
	@Unique
	private long frozenLib$reachedSection = Long.MAX_VALUE;
	@Unique
	private long frozenLib$nearSection = Long.MAX_VALUE;
	@Unique
	private long[] frozenLib$nearTiles = OverlayCasters.NONE;
	@Unique
	private long[] frozenLib$reachedTiles = OverlayCasters.NONE;
	@Unique
	private boolean frozenLib$inCell;
	@Unique
	private long frozenLib$cell;
	@Unique
	@Nullable private Object frozenLib$shaderRenderer;

	@Inject(method = "copyData", at = @At("HEAD"))
	private void frozenLib$clearContents(ChunkRenderContext context, CallbackInfo info) {
		this.frozenLib$clear();
	}

	@Inject(method = "copySectionData", at = @At("RETURN"))
	private void frozenLib$copyContents(ChunkRenderContext context, int sectionIndex, CallbackInfo info) {
		OverlayCasters.Holder[] clones = this.frozenLib$clones;
		if (clones == null) {
			clones = new OverlayCasters.Holder[SECTION_ARRAY_SIZE];
			this.frozenLib$clones = clones;
		}
		final Object section = context.getSections()[sectionIndex];
		clones[sectionIndex] = section instanceof OverlayCasters.Holder holder ? holder : null;
		final SectionContents contents = section instanceof SectionContents.Holder holder ? holder.frozenLib$contents() : null;
		if (contents == null) {
			if (this.frozenLib$sections != null) this.frozenLib$sections[sectionIndex] = null;
			return;
		}

		SectionContents[] sections = this.frozenLib$sections;
		if (sections == null) {
			sections = new SectionContents[SECTION_ARRAY_SIZE];
			this.frozenLib$sections = sections;
		}
		sections[sectionIndex] = contents;
		if (contents.hasContents()) this.frozenLib$hasContents = true;
		if (contents.hasFluids()) this.frozenLib$hasFluids = true;
	}

	@Inject(method = "reset", at = @At("RETURN"))
	private void frozenLib$resetContents(CallbackInfo info) {
		this.frozenLib$clear();
	}

	@ModifyReturnValue(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private BlockState frozenLib$occludeFilledNeighbor(
		BlockState original,
		@Local(argsOnly = true, ordinal = 0) int x,
		@Local(argsOnly = true, ordinal = 1) int y,
		@Local(argsOnly = true, ordinal = 2) int z
	) {
		return this.frozenLib$inCell ? this.frozenLib$seenFromCell(original, x, y, z) : original;
	}

	@Unique
	private BlockState frozenLib$seenFromCell(BlockState original, int x, int y, int z) {
		if (original.isAir() || original.isSolidRender() || BlockPos.asLong(x, y, z) == this.frozenLib$cell) return original;

		final SectionContents contents = this.frozenLib$section(x, y, z);
		return contents != null && contents.isFilled(x, y, z) ? CellPartRules.occluder() : original;
	}

	@ModifyReturnValue(method = "getFluidState", at = @At("RETURN"))
	private FluidState frozenLib$addLoggedFluid(
		FluidState original,
		@Local(argsOnly = true) BlockPos pos
	) {
		return this.frozenLib$hasFluids && original.isEmpty() ? this.frozenLib$getLoggedFluid(pos) : original;
	}

	@Unique
	@Override
	public FluidState frozenLib$getLoggedFluid(BlockPos pos) {
		final SectionContents contents = this.frozenLib$section(pos.getX(), pos.getY(), pos.getZ());
		return contents == null ? LoggedFluidStorage.getEmptyState() : contents.loggedFluid(pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	@Override
	public FluidState @Nullable [] frozenLib$getFluidSides(BlockPos pos) {
		final SectionContents contents = this.frozenLib$section(pos.getX(), pos.getY(), pos.getZ());
		return contents == null ? null : contents.fluidSides(pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	@Override
	public List<Embed> frozenLib$getParts(BlockPos pos) {
		final SectionContents contents = this.frozenLib$section(pos.getX(), pos.getY(), pos.getZ());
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
		final SectionContents contents = this.frozenLib$section(pos.getX(), pos.getY(), pos.getZ());
		return contents == null ? null : contents.encased(pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	@Override
	public boolean frozenLib$hasContents() {
		return this.frozenLib$hasContents;
	}

	@Unique
	@Override
	public boolean frozenLib$hasFluids() {
		return this.frozenLib$hasFluids;
	}

	@Unique
	@Override
	public boolean frozenLib$isFilled(BlockPos pos) {
		final SectionContents contents = this.frozenLib$section(pos.getX(), pos.getY(), pos.getZ());
		return contents != null && contents.isFilled(pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	@Override
	public void frozenLib$enter(BlockPos pos) {
		if (!this.frozenLib$hasContents) return;
		this.frozenLib$cell = pos.asLong();
		this.frozenLib$inCell = true;
	}

	@Unique
	@Override
	public void frozenLib$leave() {
		this.frozenLib$inCell = false;
	}

	@Unique
	private @Nullable SectionContents frozenLib$section(int x, int y, int z) {
		final SectionContents[] sections = this.frozenLib$sections;
		if (sections == null || !this.volume.isInside(x, y, z)) return null;

		return sections[LevelSlice.getLocalSectionIndex(
			(x - this.originBlockX) >> 4,
			(y - this.originBlockY) >> 4,
			(z - this.originBlockZ) >> 4
		)];
	}

	@Unique
	@Override
	public boolean frozenLib$mayCast() {
		if (this.frozenLib$casting == 0) {
			this.frozenLib$casting = 1;
			final OverlayCasters.Holder[] clones = this.frozenLib$clones;
			if (clones != null) {
				for (OverlayCasters.Holder clone : clones) {
					if (clone != null && clone.frozenLib$casters().length > 0) {
						this.frozenLib$casting = 2;
						break;
					}
				}
			}
		}

		return this.frozenLib$casting == 2;
	}

	@Unique
	@Override
	public long @Nullable [] frozenLib$sectionCasters(int sectionX, int sectionY, int sectionZ) {
		final OverlayCasters.Holder clone = this.frozenLib$cloneAt(sectionX, sectionY, sectionZ);
		return clone == null ? null : clone.frozenLib$casters();
	}

	@Unique
	@Override
	public long @Nullable [] frozenLib$sectionContents(int sectionX, int sectionY, int sectionZ) {
		final OverlayCasters.Holder clone = this.frozenLib$cloneAt(sectionX, sectionY, sectionZ);
		final SectionContents contents = clone instanceof SectionContents.Holder holder ? holder.frozenLib$contents() : null;
		return contents == null || !contents.hasContents() ? null : contents.tiles();
	}

	@Unique
	private @Nullable OverlayCasters.Holder frozenLib$cloneAt(int sectionX, int sectionY, int sectionZ) {
		final OverlayCasters.Holder[] clones = this.frozenLib$clones;
		if (clones == null) return null;

		final int x = sectionX - (this.originBlockX >> 4);
		final int y = sectionY - (this.originBlockY >> 4);
		final int z = sectionZ - (this.originBlockZ >> 4);
		if (x < 0 || y < 0 || z < 0 || x > 2 || y > 2 || z > 2) return null;

		return clones[LevelSlice.getLocalSectionIndex(x, y, z)];
	}

	@Unique
	@Override
	public boolean frozenLib$contentsNear(BlockPos pos) {

		if (!this.frozenLib$hasContents) return false;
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
	public @Nullable Object frozenLib$shaderRenderer() {
		return this.frozenLib$shaderRenderer;
	}

	@Unique
	@Override
	public void frozenLib$setShaderRenderer(@Nullable Object renderer) {
		this.frozenLib$shaderRenderer = renderer;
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
		final OverlayCasters.Holder[] clones = this.frozenLib$clones;
		if (clones == null || !this.volume.isInside(pos.getX(), pos.getY(), pos.getZ())) return false;

		final OverlayCasters.Holder clone = clones[LevelSlice.getLocalSectionIndex(
			(pos.getX() - this.originBlockX) >> 4,
			(pos.getY() - this.originBlockY) >> 4,
			(pos.getZ() - this.originBlockZ) >> 4
		)];

		return clone != null && OverlayCasters.holds(clone.frozenLib$casters(), pos.getX(), pos.getY(), pos.getZ());
	}

	@Unique
	private void frozenLib$clear() {
		if (this.frozenLib$clones != null) Arrays.fill(this.frozenLib$clones, null);
		this.frozenLib$casting = 0;
		this.frozenLib$castCache = null;
		this.frozenLib$reachedSection = Long.MAX_VALUE;
		this.frozenLib$nearSection = Long.MAX_VALUE;
		if (this.frozenLib$sections != null) Arrays.fill(this.frozenLib$sections, null);
		this.frozenLib$hasContents = false;
		this.frozenLib$hasFluids = false;
		this.frozenLib$inCell = false;
	}
}
