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

package net.frozenblock.lib.embedding.impl.snow;

import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class LayerSnowfall {
	private static final int MAX_LAYERS = SnowLayerBlock.MAX_HEIGHT;

	public static boolean takesSnow(LevelReader level, BlockPos pos, BlockState host) {
		if (host.isAir() || host.is(Blocks.SNOW) || !level.getFluidState(pos).isEmpty()) return false;
		if (snowLayer(level, pos) != null) return true;
		return CellPartRules.canLayerInto(host, Blocks.SNOW.defaultBlockState()) && !hasLayer(EmbeddedBlocksImpl.get(level, pos));
	}

	public static boolean restsBelow(LevelReader level, BlockPos pos) {
		if (!level.getBlockState(pos).isAir() || level.isOutsideBuildHeight(pos.below())) return false;

		final BlockPos below = pos.below();
		if (!level.getFluidState(below).isEmpty()) return false;

		final BlockState host = level.getBlockState(below);
		if (takesSnow(level, below, host) && Blocks.SNOW.defaultBlockState().canSurvive(level, below)) return true;

		if (StepSurfaces.stepped(host)) return CellPartRules.canRestOn(host, Blocks.SNOW.defaultBlockState());

		final Embed top = CellPartRules.top(host, EmbeddedBlocksImpl.get(level, below));
		if (top.state().is(Blocks.SNOW) && top.offset().y > 0D) return true;

		return CellPartRules.carries(top.state(), Blocks.SNOW.defaultBlockState()) && CellPartRules.canRestOn(top.state(), Blocks.SNOW.defaultBlockState());
	}

	public static boolean vanillaPlaces(LevelReader level, BlockPos pos) {
		final BlockState state = level.getBlockState(pos);
		return (state.isAir() || state.is(Blocks.SNOW)) && Blocks.SNOW.defaultBlockState().canSurvive(level, pos);
	}

	public static boolean fall(Level level, BlockPos pos, BlockState snow, int accumulation) {
		final BlockPos target = lowerHalf(level, level.getBlockState(pos).isAir() ? pos.below() : pos);
		if (!target.equals(pos) && StepSurfaces.stepped(level.getBlockState(target))) {
			final int layers = Math.min(accumulation, MAX_LAYERS);
			final boolean around = EmbeddedBlocksImpl.landAround(level, target, snow, layers);
			if (!EmbeddedBlocksImpl.landOnSteps(level, target, snow, layers) && !around) return false;

			refreshSnowy(level, target.below());
			return true;
		}
		final Embed existing = target.equals(pos) ? snowLayer(level, target) : CellPartRules.top(level.getBlockState(target), EmbeddedBlocksImpl.get(level, target));
		if (existing != null && existing.state().is(snow.getBlock()) && existing.state().getValue(SnowLayerBlock.LAYERS) >= Math.min(accumulation, MAX_LAYERS)) return false;
		if (!EmbeddedBlocksImpl.land(level, target, snow)) return false;

		refreshSnowy(level, target.below());
		return true;
	}

	public static BlockPos lowerHalf(BlockGetter level, BlockPos pos) {
		final BlockState state = level.getBlockState(pos);
		if (!state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.UPPER) return pos;

		final BlockPos below = pos.below();
		return level.getBlockState(below).is(state.getBlock()) ? below : pos;
	}

	public static boolean fallInWorldgen(WorldGenLevel level, BlockPos pos, BlockState snow) {
		final BlockPos aimed = level.getBlockState(pos).isAir() ? pos.below() : pos;
		final BlockPos target = lowerHalf(level, aimed);
		final BlockState host = level.getBlockState(target);
		final List<Embed> parts = EmbeddedBlocksImpl.get(level, target);
		if (!target.equals(pos) && StepSurfaces.stepped(host)) return stepsInWorldgen(level, target, host, parts, snow);

		final Embed layer;
		if (target.equals(pos) || !target.equals(aimed) || canLayerAround(level, target, host, parts, snow)) {
			if (!CellPartRules.canLayerInto(host, snow) || hasLayer(parts)) return false;
			layer = new Embed(snow);
		} else {
			final Embed top = CellPartRules.top(host, parts);
			if (!CellPartRules.carries(top.state(), snow) || !CellPartRules.canRestOn(top.state(), snow)) return false;

			layer = Embed.raised(snow, top.offset().y + CellPartRules.surface(top.state()));
		}

		if (!CellPartRules.withinCell(layer) || !CellPartRules.fits(level, target, host, parts, layer)) return false;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.add(layer);
		final ChunkAccess chunk = level.getChunk(target);
		final LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(target.getY()));
		CellPartStorage.of(section).frozenLib$setParts(target.getX() & 15, target.getY() & 15, target.getZ() & 15, List.copyOf(updated));
		chunk.markUnsaved();
		return true;
	}

	private static boolean stepsInWorldgen(WorldGenLevel level, BlockPos pos, BlockState host, List<Embed> parts, BlockState snow) {
		final List<Embed> updated = new ArrayList<>(parts);

		if (canLayerAround(level, pos, host, parts, snow)) {
			final Embed around = new Embed(snow);
			if (CellPartRules.fits(level, pos, host, updated, around)) updated.add(around);
		}

		if (CellPartRules.canRestOn(host, snow)) {
			for (StepSurfaces.Step step : StepSurfaces.layers(host)) {
				final Embed piece = Embed.raised(snow, step.height());
				if (CellPartRules.withinCell(host, piece) && CellPartRules.fits(level, pos, host, updated, piece)) updated.add(piece);
			}
		}

		if (updated.size() == parts.size()) return false;

		final ChunkAccess chunk = level.getChunk(pos);
		final LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
		CellPartStorage.of(section).frozenLib$setParts(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, List.copyOf(updated));
		chunk.markUnsaved();

		return true;
	}

	private static boolean canLayerAround(LevelReader level, BlockPos pos, BlockState host, List<Embed> parts, BlockState snow) {
		return CellPartRules.canLayerInto(host, snow) && !hasLayer(parts) && level.getFluidState(pos).isEmpty() && snow.canSurvive(level, pos);
	}

	public static boolean hasSnowOnFloor(BlockGetter level, BlockPos pos) {
		for (Embed part : EmbeddedBlocksImpl.get(level, pos)) {
			if (part.state().is(BlockTags.SNOW) && CellPartRules.isLayer(part)) return true;
		}
		return false;
	}

	private static boolean hasLayer(List<Embed> parts) {
		for (Embed part : parts) if (CellPartRules.isLayer(part)) return true;
		return false;
	}

	private static @Nullable Embed snowLayer(BlockGetter level, BlockPos pos) {
		for (Embed part : EmbeddedBlocksImpl.get(level, pos)) {
			if (CellPartRules.isLayer(part) && part.state().is(Blocks.SNOW)) return part;
		}
		return null;
	}

	private static void refreshSnowy(Level level, BlockPos pos) {
		if (level.isOutsideBuildHeight(pos)) return;
		final BlockState state = level.getBlockState(pos);
		final BlockState updated = Block.updateFromNeighbourShapes(state, level, pos);
		if (updated != state) level.setBlock(pos, updated, Block.UPDATE_ALL);
	}
}
