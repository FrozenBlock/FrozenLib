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

package net.frozenblock.lib.embedding.impl.fluid;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.*;
import net.frozenblock.lib.embedding.mixin.fluid.LiquidBlockAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class LoggedFluidReactions {
	private static final EmbedThreadLocal<Hardening> HARDENING = EmbedThreadLocal.create();

	public static boolean wouldReact(LevelReader level, BlockPos pos, FluidState fluid) {
		return level instanceof Level world && harden(world, pos, fluid, true);
	}

	public static boolean react(ServerLevel level, BlockPos pos, FluidState fluid) {
		return harden(level, pos, fluid, false);
	}

	private static boolean harden(Level level, BlockPos pos, FluidState fluid, boolean simulate) {
		final BlockState legacy = fluid.createLegacyBlock();
		if (!(legacy.getBlock() instanceof LiquidBlock liquid)) return false;

		final Hardening hardening = new Hardening(simulate);
		// FIXME: how is it "outer"? should this be renamed to previous?
		final Hardening outer = HARDENING.get();
		HARDENING.set(hardening);
		try {
			((LiquidBlockAccessor) liquid).frozenLib$shouldSpreadLiquid(level, pos, legacy);
		} finally {
			HARDENING.set(outer);
		}

		return hardening.applied;
	}

	@Nullable
	public static Boolean hardenInto(Level level, BlockPos pos, BlockState result) {
		final Hardening hardening = HARDENING.get();
		if (hardening == null) return null;

		if (!mayConvert(level, pos, level.getBlockState(pos), level.getFluidState(pos).getType())) {
			hardening.applied = false;
		} else if (hardening.simulate) {
			hardening.applied = EncasingImpl.allows(level, pos);
		} else {
			hardening.applied = level instanceof ServerLevel server && EncasingImpl.apply(server, pos, result);
		}

		return hardening.applied;
	}

	public static boolean hardeningSkipsFizz() {
		final Hardening hardening = HARDENING.get();
		return hardening != null && (hardening.simulate || !hardening.applied);
	}

	// TODO: add support for neoforge's custom fluid types & their properties
	public static boolean quenches(LevelReader level, BlockPos pos) {
		final FluidState held = level.getFluidState(pos);
		return held.is(FluidTags.WATER) && mayConvert(level, pos, level.getBlockState(pos), held.getType());
	}

	public static boolean quenchesHeld(BlockGetter level, BlockPos pos, BlockState state, Fluid falling) {
		if (!(level instanceof LevelReader reader) || !falling.builtInRegistryHolder().is(FluidTags.LAVA)) return false;
		final FluidState held = EmbeddedFluidsImpl.hasLoggedFluid(reader, pos) ? reader.getFluidState(pos) : state.getFluidState();
		return held.is(FluidTags.WATER) && mayConvert(reader, pos, state, held.getType());
	}

	public static boolean mayConvert(LevelReader level, BlockPos pos, BlockState host, Fluid fluid) {
		if (host.getBlock() instanceof LiquidBlock || host.isSolidRender()) return false;
		return EmbedRulesImpl.converts(host, fluid, !EmbeddedFluidsImpl.hasLoggedFluid(level, pos));
	}

	public static boolean freezesBy(ServerLevel level, BlockPos pos) {
		final FluidState held = level.getFluidState(pos);
		if (!held.is(Fluids.WATER) || !held.isSource()) return false;
		return freezesHeldWater(level, pos, level.getBlockState(pos));
	}

	public static boolean quench(LevelAccessor level, BlockPos pos, BlockState stone) {
		return level instanceof ServerLevel server && EncasingImpl.apply(server, pos, stone);
	}

	public static boolean encase(ServerLevel level, BlockPos pos, BlockState casing) {
		return EncasingImpl.apply(level, pos, casing);
	}

	public static @Nullable Restored restore(Level level, LevelChunk chunk, BlockPos pos, BlockState state, boolean removing) {
		if (!EmbedRulesImpl.mayHoldContent(chunk.getBlockState(pos))) return null;

		final EncasedTile encased = LoggedFluidStorage.of(chunk, pos.getY()).frozenLib$getEncasedCell(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		if (encased == null) {
			if (!state.isAir()) return null;

			if (removing) return new Restored(EmbeddedBlocksImpl.promote(level, chunk, pos, state), false, null);
			if (CellReplaceContext.isActive()) return null;

			final BlockState cleared = EmbeddedBlocksImpl.clearedTo(level, chunk, pos, state);
			return cleared == state ? null : new Restored(cleared, false, null);
		}

		if (chunk.getBlockState(pos) == state) return null;

		if (state.isAir() && removing) return released(level, pos, encased, Block.updateFromNeighbourShapes(encased.state(), level, pos), false);

		if (isWaterSource(state) && !CellReplaceContext.isActive()) {
			final BlockState restored = Block.updateFromNeighbourShapes(encased.state(), level, pos);
			if (restored.hasProperty(BlockStateProperties.WATERLOGGED)) {
				return released(level, pos, encased, restored.setValue(BlockStateProperties.WATERLOGGED, true), false);
			}

			return released(level, pos, encased, restored, restored.getFluidState().isEmpty() && LoggedFluidRules.canLog(restored, Fluids.WATER.getSource()));
		}

		final EmbedTypes.CasingReplaced response = casingReplaced(state);
		if (response == EmbedTypes.CasingReplaced.TRANSFER) {
			EmbedRulesImpl.markMayHoldContent(state);
			return null;
		}

		EmbeddedBlocksImpl.releaseEncased(level, pos);
		if (response == EmbedTypes.CasingReplaced.DROP) EmbeddedBlocksImpl.drop(level, pos, encased);
		return null;
	}

	private static EmbedTypes.CasingReplaced casingReplaced(BlockState replacement) {
		if (CellReplaceContext.isActive()) return EmbedTypes.CasingReplaced.DISCARD;
		return replacement.isSolidRender() ? EmbedTypes.CasingReplaced.TRANSFER : EmbedTypes.CasingReplaced.DROP;
	}

	private static Restored released(Level level, BlockPos pos, EncasedTile encased, BlockState state, boolean loggedWater) {
		EmbeddedBlocksImpl.releaseEncased(level, pos);
		return new Restored(state, loggedWater, encased);
	}

	/**
	 * Restores a tile's held water, then its encased block's data and embeds, once its block is back.
	 */
	public static void finishRestore(Level level, BlockPos pos, Restored restored, @Block.UpdateFlags int flags) {
		if (restored.loggedWater()) EmbeddedFluidsImpl.setLogged(level, pos, Fluids.WATER.getSource(), flags);
		if (restored.encased() != null) finishRestore(level, pos, restored.encased());
	}

	public static void finishRestore(Level level, BlockPos pos, EncasedTile encased) {
		if (encased.blockEntity().isPresent() && level.getBlockEntity(pos) instanceof BlockEntity entity) {
			entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), encased.blockEntity().get().copy()));
			entity.setChanged();
		}

		final BlockState state = level.getBlockState(pos);
		if (!encased.parts().isEmpty()) {
			EmbeddedBlocksImpl.set(level, pos, encased.parts());
			EmbeddedBlocksImpl.validate(level, pos, state, true);
		}

		if (!state.canSurvive(level, pos)) level.destroyBlock(pos, true);
	}

	public static boolean freezesHeldWater(LevelReader level, BlockPos pos, BlockState state) {
		return mayConvert(level, pos, state, Fluids.WATER) && EncasingImpl.allows(level, pos);
	}

	public static boolean freeze(ServerLevel level, BlockPos pos) {
		return freeze(level, pos, Blocks.ICE.defaultBlockState());
	}

	public static boolean freeze(ServerLevel level, BlockPos pos, BlockState ice) {
		final BlockState state = level.getBlockState(pos);
		if (!level.getFluidState(pos).is(Fluids.WATER) || !freezesHeldWater(level, pos, state)) return false;
		return EncasingImpl.apply(level, pos, ice);
	}

	public static boolean freezeInWorldgen(WorldGenLevel level, BlockPos pos, BlockState casing, @Block.UpdateFlags int flags) {
		final BlockState primary = level.getBlockState(pos);
		final ChunkAccess chunk = level.getChunk(pos);
		final LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
		final int x = pos.getX() & 15;
		final int y = pos.getY() & 15;
		final int z = pos.getZ() & 15;

		final List<Embed> kept = new ArrayList<>();
		for (Embed part : EmbeddedBlocksImpl.get(level, pos)) {
			if (!EmbedRulesImpl.breaksWhenEncased(part.state())) kept.add(part);
		}
		final BlockEntity entity = level.getBlockEntity(pos);
		final Optional<CompoundTag> snapshot = entity == null ? Optional.empty() : Optional.of(entity.saveWithFullMetadata(level.registryAccess()));

		final List<Embed> parts = CellPartStorage.of(section).frozenLib$setParts(x, y, z, List.of());
		final FluidState fluid = LoggedFluidStorage.of(section).frozenLib$setLoggedFluid(x, y, z, LoggedFluidStorage.getEmptyState());
		if (!level.setBlock(pos, casing, flags)) {
			CellPartStorage.of(section).frozenLib$setParts(x, y, z, parts);
			LoggedFluidStorage.of(section).frozenLib$setLoggedFluid(x, y, z, fluid);
			return false;
		}

		LoggedFluidStorage.of(section).frozenLib$setEncased(x, y, z, new EncasedTile(CellPartRules.dry(primary), List.copyOf(kept), snapshot, Optional.empty()));
		chunk.markUnsaved();
		return true;
	}

	public static boolean wetRestored(Level level, BlockPos pos) {
		final BlockState state = level.getBlockState(pos);
		if (state.isAir()) return false;

		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.WATERLOGGED, true));
		} else if (state.getFluidState().isEmpty()) {
			EmbeddedFluidsImpl.setLogged(level, pos, Fluids.WATER.getSource(), Block.UPDATE_ALL);
		}

		return true;
	}

	// TODO: support neo fluids
	public static void hardenNeighbors(Level level, BlockPos pos, FluidState fluid) {
		if (!fluid.is(FluidTags.WATER)) return;

		final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			final BlockState state = level.getBlockState(neighbor.setWithOffset(pos, direction));
			if (state.getBlock() instanceof LiquidBlock && state.getFluidState().is(FluidTags.LAVA)) level.neighborChanged(neighbor.immutable(), state.getBlock(), null);
		}
	}

	private static boolean isWaterSource(BlockState state) {
		return state.getBlock() instanceof LiquidBlock && state.getFluidState().is(Fluids.WATER);
	}

	public record Restored(BlockState state, boolean loggedWater, @Nullable EncasedTile encased) {}

	private static final class Hardening {
		private final boolean simulate;
		private boolean applied;

		private Hardening(boolean simulate) {
			this.simulate = simulate;
		}
	}
}
