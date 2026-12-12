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

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.CellSpace;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.LoggedChunkHolder;
import net.frozenblock.lib.embedding.mixin.chunk.ServerChunkCacheAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class EmbeddedFluidsImpl {

	public static boolean setLogged(LevelAccessor level, BlockPos pos, FluidState fluid, @Block.UpdateFlags int flags) {
		return set(level, pos, fluid, flags, false);
	}

	public static boolean hold(LevelAccessor level, BlockPos pos, FluidState fluid, @Block.UpdateFlags int flags) {
		return set(level, pos, fluid, flags, true);
	}

	private static boolean set(LevelAccessor level, BlockPos pos, FluidState fluid, @Block.UpdateFlags int flags, boolean transit) {
		if (level.isOutsideBuildHeight(pos)) return false;

		final Boolean ticking = DividedFluids.setTicking(level, pos, fluid, flags);
		if (ticking != null) return ticking;

		final ChunkAccess chunk = level.getChunk(pos);
		final LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
		final BlockState state = section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		if (!fluid.isEmpty() && !(transit ? LoggedFluidRules.canHold(state, fluid) : LoggedFluidRules.canLog(state, fluid))) return false;
		if (!transit && !fluid.isEmpty() && EmbeddedBlocksImpl.refusesFluid(level, pos, state, fluid)) return false;

		final FluidSides.Sides sides = state.getFluidState().isEmpty() && !fluid.isSource() ? FluidSides.of(state) : null;
		if (sides != null) return DividedFluids.fill(level, pos, sides, fluid, flags);

		if (!transit && !fluid.isEmpty() && state.getBlock() instanceof LiquidBlockContainer container
			&& container.canPlaceLiquid(null, level, pos, state, fluid)) {
			return container.placeLiquid(level, pos, state, fluid);
		}

		return store(level, chunk, section, pos, state, fluid, flags);
	}

	public static boolean flow(ServerLevel level, BlockPos pos, FluidState fluid, @Block.UpdateFlags int flags) {
		final boolean refused = !fluid.isEmpty() && !LoggedFluidRules.canHold(level.getBlockState(pos), fluid);
		return setLogged(level, pos, refused ? LoggedFluidStorage.getEmptyState() : fluid, flags);
	}

	private static boolean store(
		LevelAccessor level,
		ChunkAccess chunk,
		LevelChunkSection section,
		BlockPos pos,
		BlockState state,
		FluidState fluid,
		@Block.UpdateFlags int flags
	) {
		final LoggedFluidSection logged = LoggedFluidStorage.of(section);
		final int x = pos.getX() & 15;
		final int y = pos.getY() & 15;
		final int z = pos.getZ() & 15;
		final boolean hadSides = logged.frozenLib$getSides(x, y, z) != null;
		logged.frozenLib$setSides(x, y, z, null);
		final FluidState previous = logged.frozenLib$setLoggedFluid(x, y, z, fluid);
		if (previous == fluid && !hadSides) return false;

		if (previous.isEmpty() && !fluid.isEmpty() && level instanceof ServerLevel serverLevel) EmbeddedBlocksImpl.wash(serverLevel, pos, fluid);

		chunk.markUnsaved();
		if (level instanceof Level realLevel) {
			onChanged(realLevel, pos, state, previous, fluid, flags);
		} else if (!fluid.isEmpty()) {
			level.scheduleTick(pos, fluid.getType(), fluid.getType().getTickDelay(level));
		}

		return true;
	}

	public static boolean storeSides(LevelAccessor level, BlockPos pos, FluidState[] sides, @Block.UpdateFlags int flags) {
		if (level.isOutsideBuildHeight(pos)) return false;

		final ChunkAccess chunk = level.getChunk(pos);
		final LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
		final LoggedFluidSection logged = LoggedFluidStorage.of(section);
		final int x = pos.getX() & 15;
		final int y = pos.getY() & 15;
		final int z = pos.getZ() & 15;
		final FluidState strongest = DividedFluids.strongest(sides);
		logged.frozenLib$setSides(x, y, z, strongest.isEmpty() ? null : sides);
		final FluidState previous = logged.frozenLib$setLoggedFluid(x, y, z, strongest);
		if (previous.isEmpty() && !strongest.isEmpty() && level instanceof ServerLevel serverLevel) EmbeddedBlocksImpl.wash(serverLevel, pos, strongest);

		chunk.markUnsaved();
		if (level instanceof Level realLevel) {
			onChanged(realLevel, pos, section.getBlockState(x, y, z), previous, strongest, flags);
		} else if (!strongest.isEmpty()) {
			level.scheduleTick(pos, strongest.getType(), strongest.getType().getTickDelay(level));
			scheduleOtherSides(level, level, pos, strongest.getType(), sides);
		}
		return true;
	}

	public static void scheduleOtherSides(ScheduledTickAccess ticks, LevelReader level, BlockPos pos, Fluid scheduled, @Nullable FluidState[] sides) {
		if (sides == null) return;

		for (FluidState side : sides) {
			if (!side.isEmpty() && side.getType() != scheduled) ticks.scheduleTick(pos, side.getType(), side.getType().getTickDelay(level));
		}
	}

	/**
	 * @return the embedded fluid a scheduled tick of {@code type} is for; on a divided tile, the first side holding it
	 */
	public static FluidState tickedFluid(Level level, BlockPos pos, Fluid type) {
		final FluidState logged = level.getFluidState(pos);
		if (logged.isEmpty() || logged.getType() == type) return logged;

		final FluidState[] sides = DividedFluids.sides(level, pos);
		if (sides == null) return logged;

		for (FluidState side : sides) if (side.getType() == type) return side;

		return logged;
	}

	public static boolean holdsOtherFluid(BlockGetter level, BlockPos pos, Fluid fluid) {
		final FluidState held = level.getFluidState(pos);
		return !held.isEmpty() && !held.is(fluid);
	}

	public static void keepFluid(LevelAccessor level, BlockPos pos, FluidState fluid, @Block.UpdateFlags int flags) {
		if (!fluid.isEmpty() && LoggedFluidRules.canLog(level.getBlockState(pos), fluid)) setLogged(level, pos, fluid, flags);
	}

	public static FluidState cellFluid(BlockGetter level, BlockPos pos, FluidState own) {
		return own.isEmpty() ? level.getFluidState(pos) : own;
	}

	/**
	 * @param from the asking tile; a divided tile shows only the sides that reach it
	 */
	public static FluidState cellFluid(BlockGetter level, BlockPos pos, FluidState own, BlockPos from) {
		return own.isEmpty() ? DividedFluids.facing(level, pos, level.getFluidState(pos), from) : own;
	}

	// FIXME: what does "cellFluid" mean?
	public static FluidState cellFluid(BlockGetter level, BlockPos pos, BlockState state, FluidState own, BlockPos from) {
		if (!own.isEmpty() || !EmbedRulesImpl.mayHoldContent(state)) return own;
		return DividedFluids.facing(level, pos, level.getFluidState(pos), from);
	}

	public static boolean loggedFluidsNear(ServerLevel level, BlockPos pos, int reach) {
		final int minSectionY = SectionPos.blockToSectionCoord(pos.getY() - 1);
		final int maxSectionY = SectionPos.blockToSectionCoord(pos.getY() + 1);
		final int minChunkX = SectionPos.blockToSectionCoord(pos.getX() - reach);
		final int maxChunkX = SectionPos.blockToSectionCoord(pos.getX() + reach);
		final int minChunkZ = SectionPos.blockToSectionCoord(pos.getZ() - reach);
		final int maxChunkZ = SectionPos.blockToSectionCoord(pos.getZ() + reach);
		final ServerChunkCache chunks = level.getChunkSource();
		for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
			for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
				final ChunkAccess chunk = chunks.getChunkNow(chunkX, chunkZ);
				if (chunk == null) continue;

				final LevelChunkSection[] sections = chunk.getSections();
				for (int sectionY = minSectionY; sectionY <= maxSectionY; sectionY++) {
					final int index = chunk.getSectionIndexFromSectionY(sectionY);
					if (index >= 0 && index < sections.length && LoggedFluidStorage.of(sections[index]).frozenLib$getLoggedFluids() != null) return true;
				}
			}
		}

		return false;
	}

	public static boolean hasLoggedFluid(LevelReader level, BlockPos pos) {
		if (level.isOutsideBuildHeight(pos)) return false;

		final ChunkAccess chunk = level.getChunk(pos);
		return !LoggedFluidStorage.of(chunk, pos.getY()).frozenLib$getLoggedFluid(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15).isEmpty();
	}

	public static boolean spreadInto(LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState fluid) {
		if (state.getFluidState().isEmpty()) {
			final FluidState held = DividedFluids.facing(level, pos, level.getFluidState(pos), pos.relative(direction.getOpposite()));
			if (!held.isEmpty() && !held.is(fluid.getType())) return true;
		}

		if (EmbeddedBlocksImpl.refusesFluid(level, pos, state, fluid) || CellSpace.reachingRefuses(level, pos, fluid)) return true;
		if (!LoggedFluidRules.canLog(state, fluid)) return false;

		final FluidSides.Sides sides = FluidSides.of(state);
		if (sides != null) {
			DividedFluids.spreadInto(level, pos, sides, direction, fluid);
			return true;
		}

		if (state.getBlock() instanceof LiquidBlockContainer container && container.canPlaceLiquid(null, level, pos, state, fluid)) return false;

		return setLogged(level, pos, fluid, Block.UPDATE_ALL);
	}

	public static int tickDelay(LevelReader level, BlockPos pos, FluidState fluid) {
		return LoggedFluidReactions.wouldReact(level, pos, fluid) ? 1 : fluid.getType().getTickDelay(level);
	}

	private static void onChanged(Level level, BlockPos pos, BlockState state, FluidState previous, FluidState fluid, @Block.UpdateFlags int flags) {
		if (LoggedFluidStorage.emission(previous) != LoggedFluidStorage.emission(fluid)) level.getLightEngine().checkBlock(pos);

		if (level instanceof ServerLevel serverLevel) {
			if ((flags & Block.UPDATE_CLIENTS) != 0) markChanged(serverLevel, pos);
			serverLevel.getPathTypeCache().invalidate(pos);
			scheduleFluidTicks(serverLevel, pos);
			LoggedFluidReactions.hardenNeighbors(serverLevel, pos, fluid);
		} else if (level.isClientSide()) {
			level.sendBlockUpdated(pos, state, state, flags);
		}
	}

	public static void resync(Level level, BlockPos pos) {
		if (level instanceof ServerLevel serverLevel) markChanged(serverLevel, pos);
	}

	private static void markChanged(ServerLevel level, BlockPos pos) {
		final ServerChunkCache cache = level.getChunkSource();
		final ServerChunkCacheAccessor accessor = (ServerChunkCacheAccessor) cache;
		final ChunkHolder holder = accessor.frozenLib$getVisibleChunkIfPresent(
			ChunkPos.pack(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))
		);
		if (holder != null && ((LoggedChunkHolder) holder).frozenLib$loggedFluidChanged(pos)) accessor.frozenLib$getChunkHoldersToBroadcast().add(holder);
	}

	private static void scheduleFluidTicks(ServerLevel level, BlockPos pos) {
		final BlockPos.MutableBlockPos mutable = pos.mutable();
		scheduleFluidTick(level, mutable);
		for (Direction direction : Direction.values()) scheduleFluidTick(level, mutable.setWithOffset(pos, direction));
	}

	private static void scheduleFluidTick(ServerLevel level, BlockPos pos) {
		final FluidState fluid = level.getFluidState(pos);
		if (fluid.isEmpty()) return;

		final BlockPos at = pos.immutable();
		level.scheduleTick(at, fluid.getType(), tickDelay(level, at, fluid));
		if (!fluid.isSource()) scheduleOtherSides(level, level, at, fluid.getType(), DividedFluids.sides(level, at));
	}
}
