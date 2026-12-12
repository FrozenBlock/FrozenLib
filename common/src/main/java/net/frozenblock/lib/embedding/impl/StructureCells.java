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

package net.frozenblock.lib.embedding.impl;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.EmbeddedFluids;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.fluid.EmbeddedFluidsImpl;
import net.frozenblock.lib.embedding.impl.fluid.FluidSides;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class StructureCells {
	public static final String KEY = "frozenlib:cells";
	public static final Codec<List<Cell>> CODEC = Cell.CODEC.listOf();

	public static List<Cell> capture(Level level, BlockPos origin, Vec3i size, List<Block> ignored) {
		if (size.getX() < 1 || size.getY() < 1 || size.getZ() < 1) return List.of();

		final List<Cell> cells = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(size).offset(-1, -1, -1))) {
			final BlockState state = level.getBlockState(pos);
			if (!EmbedRulesImpl.mayHoldContent(state) || ignored.contains(state.getBlock())) continue;

			final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
			final FluidState fluid = EmbeddedFluids.getLogged(level, pos);
			final EncasedTile encased = EmbeddedBlocksImpl.encasedCell(level, pos);
			if (!parts.isEmpty() || !fluid.isEmpty() || encased != null) {
				final FluidState[] sides = DividedFluids.sides(level, pos);
				cells.add(new Cell(
					pos.subtract(origin),
					parts,
					fluid,
					Optional.ofNullable(encased),
					Optional.of(state),
					sides == null ? Optional.empty() : Optional.of(List.of(sides))
				));
			}
		}

		return List.copyOf(cells);
	}

	public static List<Cell> within(List<Cell> cells, Vec3i size) {
		final List<Cell> inside = new ArrayList<>(cells.size());
		for (Cell cell : cells) {
			final BlockPos pos = cell.pos();
			if (pos.getX() >= 0 && pos.getY() >= 0 && pos.getZ() >= 0 && pos.getX() < size.getX() && pos.getY() < size.getY() && pos.getZ() < size.getZ()) inside.add(cell);
		}
		return inside.size() == cells.size() ? cells : List.copyOf(inside);
	}

	public static void place(ServerLevelAccessor level, BlockPos position, StructurePlaceSettings settings, List<Cell> cells) {
		final BoundingBox box = settings.getBoundingBox();
		for (Cell cell : cells) {
			final BlockPos pos = StructureTemplate.calculateRelativePosition(settings, cell.pos()).offset(position);
			if (level.isOutsideBuildHeight(pos) || box != null && !box.isInside(pos)) continue;

			final BlockState primary = level.getBlockState(pos);
			if (cell.block().isPresent() && !primary.is(cell.block().get().getBlock())) continue;

			final ChunkAccess chunk = level.getChunk(pos);
			final List<Embed> parts = transform(cell.parts(), settings);
			if (!parts.isEmpty() && CellPartRules.isHost(primary)) {
				if (level instanceof Level real) {
					EmbeddedBlocksImpl.set(real, pos, parts);
					EmbeddedBlocksImpl.validate(real, pos, primary, false);
				} else {
					CellPartStorage.of(chunk, pos.getY()).frozenLib$setParts(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, parts);
					chunk.markUnsaved();
				}
			}

			cell.encased().ifPresent(encased -> {
				final EncasedTile transformed = new EncasedTile(
					encased.state().mirror(settings.getMirror()).rotate(settings.getRotation()),
					transform(encased.parts(), settings),
					encased.blockEntity(),
					encased.display()
				);
				if (level instanceof Level real) {
					EmbeddedBlocksImpl.storeEncased(real, pos, transformed);
				} else {
					LoggedFluidStorage.of(chunk, pos.getY()).frozenLib$setEncased(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, transformed);
					chunk.markUnsaved();
				}
			});

			final FluidState[] sides = sides(level.getBlockState(pos), cell, settings);
			if (sides != null) {
				EmbeddedFluidsImpl.storeSides(level, pos, sides, Block.UPDATE_ALL);
			} else if (!cell.fluid().isEmpty()) {
				EmbeddedFluidsImpl.setLogged(level, pos, cell.fluid(), Block.UPDATE_ALL);
			}
		}
	}

	/**
	 * @return the placed block's side fluids, turned and mirrored with the template, or null when either block doesn't divide its tile
	 */
	private static FluidState @Nullable [] sides(BlockState placed, Cell cell, StructurePlaceSettings settings) {
		final List<FluidState> fluids = cell.sides().orElse(null);
		final FluidSides.Sides before = cell.block().map(FluidSides::of).orElse(null);
		final FluidSides.Sides after = FluidSides.of(placed);
		if (fluids == null || before == null || after == null || fluids.size() != before.count()) return null;

		final BitSet[] moved = new BitSet[before.count()];
		for (int side = 0; side < moved.length; side++) {
			final BitSet cells = before.cells()[side];
			final BitSet turned = new BitSet(FluidSides.GRID * FluidSides.GRID);
			for (int at = cells.nextSetBit(0); at >= 0; at = cells.nextSetBit(at + 1)) turned.set(turn(at % FluidSides.GRID, at / FluidSides.GRID, settings));
			moved[side] = turned;
		}
		return FluidSides.remap(new FluidSides.Sides(moved, new int[moved.length][4], List.of()), fluids.toArray(FluidState[]::new), after);
	}

	private static int turn(int x, int z, StructurePlaceSettings settings) {
		final int last = FluidSides.GRID - 1;
		final int mirroredX = settings.getMirror() == Mirror.FRONT_BACK ? last - x : x;
		final int mirroredZ = settings.getMirror() == Mirror.LEFT_RIGHT ? last - z : z;
		return switch (settings.getRotation()) {
			case CLOCKWISE_90 -> last - mirroredZ + mirroredX * FluidSides.GRID;
			case CLOCKWISE_180 -> last - mirroredX + (last - mirroredZ) * FluidSides.GRID;
			case COUNTERCLOCKWISE_90 -> mirroredZ + (last - mirroredX) * FluidSides.GRID;
			case NONE -> mirroredX + mirroredZ * FluidSides.GRID;
		};
	}

	private static List<Embed> transform(List<Embed> parts, StructurePlaceSettings settings) {
		if (settings.getMirror() == Mirror.NONE && settings.getRotation() == Rotation.NONE) return parts;

		final List<Embed> transformed = new ArrayList<>(parts.size());
		for (Embed part : parts) {
			transformed.add(new Embed(part.state().mirror(settings.getMirror()).rotate(settings.getRotation()), transform(part.offset(), settings), part.layer()));
		}
		return List.copyOf(transformed);
	}

	private static Vec3 transform(Vec3 offset, StructurePlaceSettings settings) {
		final Vec3 mirrored = switch (settings.getMirror()) {
			case LEFT_RIGHT -> new Vec3(offset.x, offset.y, 0D - offset.z);
			case FRONT_BACK -> new Vec3(0D - offset.x, offset.y, offset.z);
			case NONE -> offset;
		};
		return switch (settings.getRotation()) {
			case CLOCKWISE_90 -> new Vec3(0D - mirrored.z, mirrored.y, mirrored.x);
			case CLOCKWISE_180 -> new Vec3(0D - mirrored.x, mirrored.y, 0D - mirrored.z);
			case COUNTERCLOCKWISE_90 -> new Vec3(mirrored.z, mirrored.y, 0D - mirrored.x);
			case NONE -> mirrored;
		};
	}

	/**
	 * @param block the template's block; contents are only restored if processors leave it in place
	 * @param sides the fluid of each side, when the block divides the tile
	 */
	public record Cell(BlockPos pos, List<Embed> parts, FluidState fluid, Optional<EncasedTile> encased, Optional<BlockState> block, Optional<List<FluidState>> sides) {
		public static final Codec<Cell> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Cell::pos),
			CellPartStorage.LIST_CODEC.optionalFieldOf("parts", List.of()).forGetter(Cell::parts),
			FluidState.CODEC.optionalFieldOf("fluid", LoggedFluidStorage.getEmptyState()).forGetter(Cell::fluid),
			EncasedTile.CODEC.optionalFieldOf("encased").forGetter(Cell::encased),
			BlockState.CODEC.optionalFieldOf("block").forGetter(Cell::block),
			FluidState.CODEC.listOf().optionalFieldOf("sides").forGetter(Cell::sides)
		).apply(instance, Cell::new));

		public Cell {
			parts = List.copyOf(parts);
		}
	}
}
