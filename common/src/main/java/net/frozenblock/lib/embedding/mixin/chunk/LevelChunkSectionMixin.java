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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMaps;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import java.util.Arrays;
import java.util.List;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartSection;
import net.frozenblock.lib.embedding.impl.ChunkSectionContents;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.fluid.FluidSides;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidRules;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunkSection.class)
public abstract class LevelChunkSectionMixin implements LoggedFluidSection, CellPartSection {
	@Unique
	@Nullable private ChunkSectionContents frozenLib$contents;

	@Shadow
	public abstract BlockState getBlockState(int sectionX, int sectionY, int sectionZ);

	@Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunkSection;)V", at = @At("RETURN"))
	private void frozenLib$copyContents(LevelChunkSection source, CallbackInfo info) {
		final ChunkSectionContents from = ((LevelChunkSectionMixin) (Object) source).frozenLib$contents;
		if (from == null) return;

		final ChunkSectionContents copy = new ChunkSectionContents();
		final PalettedContainer<FluidState> fluids = from.loggedFluids;
		copy.setLoggedFluids(fluids == null ? null : fluids.copy());
		copy.encased = from.encased;
		copy.sides = from.sides;
		copy.parts = from.parts;
		copy.countTickingParts();
		this.frozenLib$contents = copy;
	}

	@ModifyReturnValue(method = "getFluidState", at = @At("RETURN"))
	private FluidState frozenLib$addLoggedFluid(
		FluidState original,
		@Local(argsOnly = true, ordinal = 0) int x,
		@Local(argsOnly = true, ordinal = 1) int y,
		@Local(argsOnly = true, ordinal = 2) int z
	) {
		final ChunkSectionContents contents = this.frozenLib$contents;
		if (contents == null || !original.isEmpty()) return original;

		final PalettedContainer<FluidState> fluids = contents.loggedFluids;
		return fluids == null ? original : fluids.get(x, y, z);
	}

	@ModifyReturnValue(
		method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
		at = @At("RETURN")
	)
	private BlockState frozenLib$dropUnheldLoggedFluid(
		BlockState previous,
		@Local(argsOnly = true, ordinal = 0) int x,
		@Local(argsOnly = true, ordinal = 1) int y,
		@Local(argsOnly = true, ordinal = 2) int z,
		@Local(argsOnly = true) BlockState state
	) {
		final ChunkSectionContents contents = this.frozenLib$contents;
		if (contents != null && previous != state && contents.loggedFluids != null) {
			this.frozenLib$refitLoggedFluid(contents, contents.loggedFluids, x, y, z, previous, state);
		}
		return previous;
	}

	@Unique
	private void frozenLib$refitLoggedFluid(
		ChunkSectionContents contents,
		PalettedContainer<FluidState> fluids,
		int x,
		int y,
		int z,
		BlockState previous,
		BlockState state
	) {
		final FluidState logged = fluids.get(x, y, z);
		if (!logged.isEmpty()) {
			if (LoggedFluidRules.canHold(state, logged)) {
				EmbedRulesImpl.markMayHoldContent(state);
			} else {
				this.frozenLib$setLoggedFluid(x, y, z, LoggedFluidStorage.getEmptyState());
				contents.fluidChanged = true;
			}
		}

		final FluidState[] sides = this.frozenLib$getSides(x, y, z);
		final FluidState held = fluids.get(x, y, z);
		final FluidSides.Sides after = state.getFluidState().isEmpty() ? FluidSides.of(state) : null;
		if (sides == null) {
			if (after != null && !held.isEmpty() && !held.isSource()) {
				final FluidState[] split = new FluidState[after.count()];
				Arrays.fill(split, held);
				this.frozenLib$setSides(x, y, z, split);
				contents.fluidChanged = true;
			}
			return;
		}

		if (after == null || held.isEmpty()) {
			this.frozenLib$setSides(x, y, z, null);
			contents.fluidChanged = true;
			return;
		}

		final FluidSides.Sides before = FluidSides.of(previous);
		if (before != null && after.sameAs(before)) return;

		final FluidState[] remapped = FluidSides.remap(before, sides, after);
		final FluidState strongest = DividedFluids.strongest(remapped);
		this.frozenLib$setSides(x, y, z, strongest.isEmpty() ? null : remapped);
		this.frozenLib$setLoggedFluid(x, y, z, strongest);
		contents.fluidChanged = true;
	}

	@ModifyReturnValue(method = "hasFluid", at = @At("RETURN"))
	private boolean frozenLib$hasLoggedFluid(boolean original) {
		if (original) return true;

		final ChunkSectionContents contents = this.frozenLib$contents;
		return contents != null && contents.loggedFluidCount > 0;
	}

	@Inject(method = "read", at = @At("HEAD"))
	private void frozenLib$clearLoggedFluids(FriendlyByteBuf buffer, CallbackInfo info) {
		this.frozenLib$contents = null;
	}

	@Unique
	private ChunkSectionContents frozenLib$contents() {
		ChunkSectionContents contents = this.frozenLib$contents;
		if (contents == null) {
			contents = new ChunkSectionContents();
			this.frozenLib$contents = contents;
		}
		return contents;
	}

	@Unique
	@Override
	public @Nullable PalettedContainer<FluidState> frozenLib$getLoggedFluids() {
		final ChunkSectionContents contents = this.frozenLib$contents;
		return contents == null ? null : contents.loggedFluids;
	}

	@Unique
	@Override
	public void frozenLib$setLoggedFluids(@Nullable PalettedContainer<FluidState> fluids) {
		final ChunkSectionContents contents = fluids == null ? this.frozenLib$contents : this.frozenLib$contents();
		if (contents == null) return;

		contents.setLoggedFluids(fluids);
		final PalettedContainer<FluidState> counted = contents.loggedFluids;
		if (counted == null) return;

		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					if (!counted.get(x, y, z).isEmpty()) EmbedRulesImpl.markMayHoldContent(this.getBlockState(x, y, z));
				}
			}
		}
	}

	@Unique
	@Override
	public FluidState frozenLib$getLoggedFluid(int x, int y, int z) {
		final ChunkSectionContents contents = this.frozenLib$contents;
		final PalettedContainer<FluidState> fluids = contents == null ? null : contents.loggedFluids;
		return fluids == null ? LoggedFluidStorage.getEmptyState() : fluids.get(x, y, z);
	}

	@Unique
	@Override
	public FluidState frozenLib$setLoggedFluid(int x, int y, int z, FluidState fluid) {
		ChunkSectionContents contents = this.frozenLib$contents;
		PalettedContainer<FluidState> fluids = contents == null ? null : contents.loggedFluids;
		if (fluids == null) {
			if (fluid.isEmpty()) return fluid;
			contents = this.frozenLib$contents();
			fluids = LoggedFluidStorage.createContainer();
			contents.loggedFluids = fluids;
		}

		final FluidState previous = fluids.getAndSet(x, y, z, fluid);
		if (!fluid.isEmpty()) EmbedRulesImpl.markMayHoldContent(this.getBlockState(x, y, z));
		if (!previous.isEmpty()) {
			contents.loggedFluidCount--;
			if (previous.isRandomlyTicking()) contents.tickingLoggedFluidCount--;
		}

		if (!fluid.isEmpty()) {
			contents.loggedFluidCount++;
			if (fluid.isRandomlyTicking()) contents.tickingLoggedFluidCount++;
		}

		if (contents.loggedFluidCount <= 0) {
			contents.loggedFluids = null;
			contents.loggedFluidCount = 0;
			contents.tickingLoggedFluidCount = 0;
		}

		return previous;
	}

	@Unique
	@Override
	public Short2ObjectMap<EncasedTile> frozenLib$getEncased() {
		final ChunkSectionContents contents = this.frozenLib$contents;
		final Short2ObjectMap<EncasedTile> encased = contents == null ? null : contents.encased;
		return encased == null ? Short2ObjectMaps.emptyMap() : encased;
	}

	@Unique
	@Override
	public void frozenLib$setEncased(Short2ObjectMap<EncasedTile> encased) {
		if (encased.isEmpty() && this.frozenLib$contents == null) return;

		this.frozenLib$contents().encased = encased.isEmpty() ? Short2ObjectMaps.emptyMap() : Short2ObjectMaps.unmodifiable(new Short2ObjectOpenHashMap<>(encased));
		for (Short2ObjectMap.Entry<EncasedTile> entry : encased.short2ObjectEntrySet()) this.frozenLib$markHolding(entry.getShortKey());
	}

	@Unique
	@Override
	public @Nullable EncasedTile frozenLib$getEncasedCell(int x, int y, int z) {
		return this.frozenLib$getEncased().get(LoggedFluidStorage.pack(x, y, z));
	}

	@Unique
	@Override
	public void frozenLib$setEncased(int x, int y, int z, @Nullable EncasedTile cell) {
		final short key = LoggedFluidStorage.pack(x, y, z);
		if (cell == null && !this.frozenLib$getEncased().containsKey(key)) return;

		final Short2ObjectMap<EncasedTile> encased = new Short2ObjectOpenHashMap<>(this.frozenLib$getEncased());
		if (cell == null) {
			encased.remove(key);
		} else {
			encased.put(key, cell);
			this.frozenLib$markHolding(key);
		}

		this.frozenLib$contents().encased = encased.isEmpty() ? Short2ObjectMaps.emptyMap() : Short2ObjectMaps.unmodifiable(encased);
	}

	@Unique
	@Override
	public Short2ObjectMap<FluidState[]> frozenLib$getSides() {
		final ChunkSectionContents contents = this.frozenLib$contents;
		final Short2ObjectMap<FluidState[]> sides = contents == null ? null : contents.sides;
		return sides == null ? Short2ObjectMaps.emptyMap() : sides;
	}

	@Unique
	@Override
	public void frozenLib$setSides(Short2ObjectMap<FluidState[]> sides) {
		if (sides.isEmpty() && this.frozenLib$contents == null) return;

		this.frozenLib$contents().sides = sides.isEmpty() ? Short2ObjectMaps.emptyMap() : Short2ObjectMaps.unmodifiable(new Short2ObjectOpenHashMap<>(sides));
		for (Short2ObjectMap.Entry<FluidState[]> entry : sides.short2ObjectEntrySet()) this.frozenLib$markHolding(entry.getShortKey());
	}

	@Unique
	@Override
	public FluidState @Nullable [] frozenLib$getSides(int x, int y, int z) {
		return this.frozenLib$getSides().get(LoggedFluidStorage.pack(x, y, z));
	}

	@Unique
	@Override
	public void frozenLib$setSides(int x, int y, int z, FluidState @Nullable [] sides) {
		final short key = LoggedFluidStorage.pack(x, y, z);
		if (sides == null && !this.frozenLib$getSides().containsKey(key)) return;

		final Short2ObjectMap<FluidState[]> updated = new Short2ObjectOpenHashMap<>(this.frozenLib$getSides());
		if (sides == null) {
			updated.remove(key);
		} else {
			updated.put(key, sides.clone());
			this.frozenLib$markHolding(key);
		}
		this.frozenLib$contents().sides = updated.isEmpty() ? Short2ObjectMaps.emptyMap() : Short2ObjectMaps.unmodifiable(updated);
	}

	@Unique
	@Override
	public Short2ObjectMap<List<Embed>> frozenLib$getParts() {
		final ChunkSectionContents contents = this.frozenLib$contents;
		final Short2ObjectMap<List<Embed>> parts = contents == null ? null : contents.parts;
		return parts == null ? Short2ObjectMaps.emptyMap() : parts;
	}

	@Unique
	@Override
	public void frozenLib$setParts(Short2ObjectMap<List<Embed>> parts) {
		if (parts.isEmpty() && this.frozenLib$contents == null) return;

		final ChunkSectionContents contents = this.frozenLib$contents();
		contents.parts = parts.isEmpty() ? Short2ObjectMaps.emptyMap() : Short2ObjectMaps.unmodifiable(new Short2ObjectOpenHashMap<>(parts));
		for (Short2ObjectMap.Entry<List<Embed>> entry : parts.short2ObjectEntrySet()) this.frozenLib$markHolding(entry.getShortKey());
		contents.countTickingParts();
	}

	@Unique
	@Override
	public @Nullable ChunkSectionContents frozenLib$heldContents() {
		return this.frozenLib$contents;
	}

	@Unique
	@Override
	public List<Embed> frozenLib$getParts(int x, int y, int z) {
		final List<Embed> parts = this.frozenLib$getParts().get(LoggedFluidStorage.pack(x, y, z));
		return parts == null ? List.of() : parts;
	}

	@Unique
	@Override
	public List<Embed> frozenLib$setParts(int x, int y, int z, List<Embed> parts) {
		final short key = LoggedFluidStorage.pack(x, y, z);
		final List<Embed> previous = this.frozenLib$getParts().get(key);
		if (parts.isEmpty() && previous == null) return List.of();

		final Short2ObjectMap<List<Embed>> updated = new Short2ObjectOpenHashMap<>(this.frozenLib$getParts());
		if (parts.isEmpty()) {
			updated.remove(key);
		} else {
			updated.put(key, List.copyOf(parts));
			this.frozenLib$markHolding(key);
		}

		final ChunkSectionContents contents = this.frozenLib$contents();
		contents.parts = updated.isEmpty() ? Short2ObjectMaps.emptyMap() : Short2ObjectMaps.unmodifiable(updated);
		if (ChunkSectionContents.ticks(previous)) contents.tickingParts--;
		if (ChunkSectionContents.ticks(parts)) contents.tickingParts++;

		return previous == null ? List.of() : previous;
	}

	@Unique
	private void frozenLib$markHolding(short key) {
		EmbedRulesImpl.markMayHoldContent(this.getBlockState(SectionPos.sectionRelativeX(key), SectionPos.sectionRelativeY(key), SectionPos.sectionRelativeZ(key)));
	}
}
