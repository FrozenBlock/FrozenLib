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

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.ToIntFunction;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.api.waterlike.WaterLikeBlock;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.BlockShapeCompilerHelper;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.frozenblock.lib.block.impl.shape.feature.LoadedBlockShapeFeatures;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.embedding.impl.event.EmbedPlaceEvent;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.frozenblock.lib.embedding.impl.network.CellPartEventPacket;
import net.frozenblock.lib.embedding.impl.snow.LayerSnowfall;
import net.frozenblock.lib.embedding.impl.view.SupportView;
import net.frozenblock.lib.embedding.mixin.redstone.BlockBehaviourAccessor;
import net.frozenblock.lib.embedding.mixin.BlockItemAccessor;
import net.frozenblock.lib.embedding.mixin.fluid.FlowingFluidAccessor;
import net.frozenblock.lib.embedding.mixin.chunk.ServerChunkCacheAccessor;
import net.frozenblock.lib.embedding.mixin.StandingAndWallBlockItemAccessor;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.redstone.Redstone;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class EmbeddedBlocksImpl {
	private static final int ALL_FACES = (1 << 6) - 1;
	private static final VoxelShape[] FACE_SLABS = faceSlabs();
	private static final VoxelShape[] SHOWN_FACES = shownFaces();
	private static final double COLLISION_EPSILON = 1.0E-7D;
	private static final Map<Long, MixedDrops> MIXED_DROPS = new HashMap<>();
	private static final EmbedThreadLocal<boolean[]> DROPPING_MARKER = EmbedThreadLocal.withInitial(() -> new boolean[1]);
	private static final EmbedThreadLocal<UndroppedMarkers> UNDROPPED_MARKERS = EmbedThreadLocal.withInitial(UndroppedMarkers::new);
	private static final double TIE = 1.0E-6;
	private static final double FOOTPRINT_INSET = 1.0E-7;
	private static final double FEET_SLACK = 1.0E-4;
	public static final double SUPPORT_DEPTH = 1.0E-5;
	public static final double EFFECT_DEPTH = 0.2;
	public static final double MOVEMENT_DEPTH = 0.500001;
	public static final double ITEM_DEPTH = 0.999999;
	private static final double EDGE = 1.0E-4;
	private static final double FACE = 1.0E-3;
	private static final VoxelShape CENTER_SUPPORT = Block.column(2.0, 0.0, 10.0);
	private static final VoxelShape RIGID_SUPPORT = Shapes.join(Shapes.block(), Block.column(12.0, 0.0, 16.0), BooleanOp.ONLY_FIRST);
	private static boolean updating;

	public static List<Embed> get(BlockGetter level, BlockPos pos) {
		final ChunkAccess chunk = chunk(level, pos);
		return chunk == null ? List.of() : get(chunk, pos);
	}

	public static List<Embed> get(ChunkAccess chunk, BlockPos pos) {
		final int index = chunk.getSectionIndex(pos.getY());
		if (index < 0 || index >= chunk.getSectionsCount()) return List.of();
		return CellPartStorage.of(chunk.getSection(index)).frozenLib$getParts(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	public static BlockState rawState(BlockGetter level, BlockPos pos) {
		final ChunkAccess chunk = chunk(level, pos);
		return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
	}

	public static boolean sectionHasParts(BlockGetter level, BlockPos pos) {
		final ChunkAccess chunk = chunk(level, pos);
		if (chunk == null) return false;

		final int index = chunk.getSectionIndex(pos.getY());
		return index >= 0 && index < chunk.getSectionsCount() && !CellPartStorage.of(chunk.getSection(index)).frozenLib$getParts().isEmpty();
	}

	public static @Nullable BlockState encased(BlockGetter level, BlockPos pos) {
		final ChunkAccess chunk = chunk(level, pos);
		if (chunk == null) return null;

		final int index = chunk.getSectionIndex(pos.getY());
		if (index < 0 || index >= chunk.getSectionsCount()) return null;
		return LoggedFluidStorage.of(chunk.getSection(index)).frozenLib$getEncased(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	public static @Nullable LevelChunkSection section(BlockGetter level, BlockPos pos) {
		final ChunkAccess chunk = chunk(level, pos);
		if (chunk == null) return null;
		final int index = chunk.getSectionIndex(pos.getY());
		return index < 0 || index >= chunk.getSectionsCount() ? null : chunk.getSection(index);
	}

	public static @Nullable ChunkAccess chunk(BlockGetter level, BlockPos pos) {
		if (level instanceof ChunkAccess chunk) return chunk;
		if (level.isOutsideBuildHeight(pos)) return null;
		return loadedChunk(level, SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
	}

	public static @Nullable ChunkAccess loadedChunk(BlockGetter level, int chunkX, int chunkZ) {
		if (level instanceof Level world) return world.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
		if (level instanceof ChunkAccess chunk) return chunk.getPos().x() == chunkX && chunk.getPos().z() == chunkZ ? chunk : null;
		if (level instanceof WorldGenRegion region) return region.hasChunk(chunkX, chunkZ) ? region.getChunk(chunkX, chunkZ) : null;
		if (level instanceof LevelReader reader) return reader.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
		if (level instanceof CollisionGetter collisions && collisions.getChunkForCollisions(chunkX, chunkZ) instanceof ChunkAccess chunk) return chunk;
		return null;
	}

	public static boolean fillsCell(BlockGetter level, BlockPos pos, BlockState primary) {
		final List<Embed> parts = get(level, pos);
		if (parts.isEmpty()) return false;
		return Block.isShapeFullBlock(withParts(primary.getCollisionShape(level, pos), parts, part -> part.collisionShape(level, pos, CollisionContext.empty())));
	}

	public static boolean set(Level level, BlockPos pos, List<Embed> parts) {
		return set(level, pos, parts, Block.UPDATE_ALL);
	}

	private static boolean set(Level level, BlockPos pos, List<Embed> parts, boolean updateNeighbors) {
		return set(level, pos, parts, Block.UPDATE_ALL, updateNeighbors);
	}

	private static boolean set(Level level, BlockPos pos, List<Embed> parts, @Block.UpdateFlags int flags) {
		return set(level, pos, parts, flags, (flags & Block.UPDATE_NEIGHBORS) != 0);
	}

	private static boolean set(Level level, BlockPos pos, List<Embed> parts, @Block.UpdateFlags int flags, boolean updateNeighbors) {
		if (level.isOutsideBuildHeight(pos)) return false;

		checkHoldable(parts);

		final LevelChunk chunk = level.getChunkAt(pos);
		final List<Embed> previous = CellPartStorage.of(chunk, pos.getY()).frozenLib$setParts(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, parts);
		if (previous.equals(parts)) return false;

		chunk.markUnsaved();
		EmbedBlockEntities.update(level, pos, parts, flags);
		onChanged(level, pos, true);
		if (level instanceof ServerLevel serverLevel) {
			CellPartContext.suspend(() -> {
				effects(serverLevel, pos, previous, parts, flags);
				if (updateNeighbors) {
					updateNeighbors(level, pos, flags);
					updateOutputs(level, pos, parts);
					if ((flags & Block.UPDATE_KNOWN_SHAPE) == 0 && hasFiller(previous) != hasFiller(parts)) refitHost(serverLevel, pos, flags);
				}
			});
		}

		if (parts.isEmpty() && EmptyTile.is(chunk.getBlockState(pos))) CellPartContext.suspend(() -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));

		return true;
	}

	private static void checkHoldable(List<Embed> parts) {
		if (parts.size() > CellPartStorage.MAX_PARTS) throw new IllegalArgumentException("A tile holds at most " + CellPartStorage.MAX_PARTS + " embeds, not " + parts.size());
		for (Embed part : parts) {
			if (!CellPartStorage.valid(part)) throw new IllegalArgumentException("Embed " + part + " can't be in a tile");
		}
	}

	private static void effects(ServerLevel level, BlockPos pos, List<Embed> previous, List<Embed> parts, @Block.UpdateFlags int flags) {
		final boolean moved = (flags & Block.UPDATE_MOVE_BY_PISTON) != 0;
		final boolean notify = (flags & Block.UPDATE_NEIGHBORS) != 0 || moved;
		final List<Embed> placed = new ArrayList<>(parts);
		final List<BlockState> replaced = new ArrayList<>(parts.size());
		for (int i = 0; i < parts.size(); i++) replaced.add(Blocks.AIR.defaultBlockState());

		final List<Embed> removed = new ArrayList<>();
		for (Embed old : previous) {
			final int same = placed.indexOf(old);
			if (same >= 0) {
				placed.set(same, null);
				continue;
			}

			final int changed = sameOffset(placed, replaced, old.offset());
			if (changed < 0) {
				removed.add(old);
				continue;
			}

			replaced.set(changed, old.state());
			if (notify && !placed.get(changed).state().is(old.state().getBlock())) old.state().affectNeighborsAfterRemoval(level, pos, moved);
		}

		if (notify) {
			for (Embed old : removed) old.state().affectNeighborsAfterRemoval(level, pos, moved);
		}

		if ((flags & Block.UPDATE_KNOWN_SHAPE) == 0) {
			final int shapeFlags = flags & ~(Block.UPDATE_NEIGHBORS | Block.UPDATE_SUPPRESS_DROPS);
			for (Embed old : previous) {
				if (!parts.contains(old)) {
					CellPartContext.run(level, pos, old, () -> old.state().updateIndirectNeighbourShapes(level, pos, shapeFlags, Block.UPDATE_LIMIT - 1));
				}
			}

			for (Embed part : parts) {
				if (!previous.contains(part) && get(level, pos).contains(part)) {
					CellPartContext.run(level, pos, part, () -> part.state().updateIndirectNeighbourShapes(level, pos, shapeFlags, Block.UPDATE_LIMIT - 1));
				}
			}
		}
		if ((flags & Block.UPDATE_SKIP_ON_PLACE) != 0) return;

		for (int i = 0; i < placed.size(); i++) {
			final Embed part = placed.get(i);
			if (part == null || !get(level, pos).contains(part)) continue;

			final BlockState old = replaced.get(i);
			CellPartContext.run(level, pos, part, () -> part.state().onPlace(level, pos, old, moved));
		}
	}

	private static int sameOffset(List<Embed> parts, List<BlockState> replaced, Vec3 offset) {
		for (int i = 0; i < parts.size(); i++) {
			final Embed part = parts.get(i);
			if (part != null && replaced.get(i).isAir() && part.offset().equals(offset)) return i;
		}

		return -1;
	}

	private static void updateOutputs(Level level, BlockPos pos, List<Embed> parts) {
		for (Embed part : parts) {
			if (!part.state().hasAnalogOutputSignal()) continue;
			level.updateNeighbourForOutputSignal(pos, part.state().getBlock());
			return;
		}
	}

	private static void updateNeighbors(Level level, BlockPos pos, @Block.UpdateFlags int flags) {
		final BlockState primary = primary(level, pos);
		level.updateNeighborsAt(pos, primary.getBlock());
		if ((flags & Block.UPDATE_KNOWN_SHAPE) == 0) primary.updateNeighbourShapes(level, pos, flags & ~(Block.UPDATE_NEIGHBORS | Block.UPDATE_SUPPRESS_DROPS));
	}

	private static BlockState primary(Level level, BlockPos pos) {
		return level.getChunkAt(pos).getBlockState(pos);
	}

	private static CollisionContext aiming(BlockPlaceContext context) {
		return context.getPlayer() == null ? CollisionContext.empty() : CollisionContext.of(context.getPlayer());
	}

	private static boolean hasFiller(List<Embed> parts) {
		for (Embed part : parts) if (CellPartRules.isFillerPart(part)) return true;
		return false;
	}

	/**
	 * A filler coming or going changes which faces beside the tile its block can join or rest on.
	 */
	private static void refitHost(ServerLevel level, BlockPos pos, @Block.UpdateFlags int flags) {
		final BlockState host = primary(level, pos);
		if (host.isAir() || EmptyTile.is(host)) return;

		final BlockState fitted = Block.updateFromNeighbourShapes(host, level, pos);
		if (fitted != host) Block.updateOrDestroy(host, fitted, level, pos, flags, Block.UPDATE_LIMIT - 1);
		final BlockState now = primary(level, pos);
		if (now.is(host.getBlock())) level.neighborChanged(pos, now.getBlock(), null);
	}

	public static boolean setInContext(Level level, CellPartContext.Frame frame, BlockState state, @Block.UpdateFlags int flags) {
		final Embed part = frame.part();
		if (part == null) return false;

		final BlockPos pos = frame.pos();
		final List<Embed> parts = get(level, pos);
		final int index = parts.indexOf(part);
		if (index < 0) return false;

		final List<Embed> updated = new ArrayList<>(parts);
		final List<Embed> fallen;
		if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
			updated.remove(index);
			fallen = breaking(level, pos, restingOn(primary(level, pos), updated, part));
			updated.removeAll(fallen);
			frame.removed(state);
		} else {
			final Embed changed = part.withState(state);
			if (!stillFits(level, pos, without(parts, index), changed)) return false;
			updated.set(index, changed);
			frame.changed(changed);
			fallen = List.of();
		}

		final boolean removed = state.isAir() || state.getBlock() instanceof LiquidBlock;
		return CellPartContext.suspended(() -> {
			if (!set(level, pos, List.copyOf(updated), flags)) return false;

			if (!level.isClientSide()) {
				final boolean drops = (flags & Block.UPDATE_SUPPRESS_DROPS) == 0;
				if (drops) for (Embed lost : fallen) destroy(level, pos, lost);
				if (removed || !restingOn(primary(level, pos), updated, updated.get(index)).isEmpty()) validate(level, pos, primary(level, pos), drops);
			}

			return true;
		});
	}

	private static boolean stillFits(Level level, BlockPos pos, List<Embed> others, Embed changed) {
		final BlockState primary = primary(level, pos);
		if (CellPartRules.isAttached(changed) && CellPartRules.clashes(level, pos, primary, changed)) return false;
		if (!CellPartRules.isResting(changed) && !CellPartRules.fits(level, pos, CellPartRules.dry(primary), others, changed)) return false;

		return CellSpace.roomFor(level, pos, changed);
	}

	public static void tickPart(ServerLevel level, BlockPos pos, Block block) {
		for (Embed part : get(level, pos)) {
			if (!part.state().is(block) || !get(level, pos).contains(part)) continue;
			if (block instanceof FallingBlock && CellPartRules.isResting(part)) continue;

			CellPartContext.run(level, pos, part, () -> part.state().tick(level, pos, level.getRandom()));
		}
	}

	/**
	 * Random ticks the embeds and logged fluids in a chunk, picking tiles as vanilla does.
	 *
	 * @return the seed after the draws
	 */
	public static int randomTickContents(ServerLevel level, LevelChunk chunk, int draws, int seed) {
		final LevelChunkSection[] sections = chunk.getSections();
		final ChunkPos pos = chunk.getPos();
		for (int index = 0; index < sections.length; index++) {
			final LevelChunkSection section = sections[index];
			final ChunkSectionContents contents = ((CellPartSection) section).frozenLib$heldContents();
			if (contents == null || contents.tickingParts <= 0 && contents.tickingLoggedFluidCount <= 0) continue;

			final int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			seed = randomTickSection(level, section, contents, pos.getMinBlockX(), minY, pos.getMinBlockZ(), draws, seed);
		}
		return seed;
	}

	public static int randomTickSection(
		ServerLevel level,
		LevelChunkSection section,
		ChunkSectionContents contents,
		int minX,
		int minY,
		int minZ,
		int draws,
		int seed
	) {
		for (int draw = 0; draw < draws; draw++) {
			seed = seed * 3 + 1013904223;
			final int bits = seed >> 2;
			randomTickTile(level, section, contents, bits & 15, bits >> 16 & 15, bits >> 8 & 15, minX, minY, minZ);
		}
		return seed;
	}

	public static void randomTick(ServerLevel level, BlockPos pos) {
		final LevelChunkSection section = level.getChunkAt(pos).getSection(level.getSectionIndex(pos.getY()));
		final ChunkSectionContents contents = ((CellPartSection) section).frozenLib$heldContents();
		if (contents == null) return;

		randomTickTile(level, section, contents, pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, pos.getX() & ~15, pos.getY() & ~15, pos.getZ() & ~15);
	}

	private static void randomTickTile(
		ServerLevel level,
		LevelChunkSection section,
		ChunkSectionContents contents,
		int x,
		int y,
		int z,
		int minX,
		int minY,
		int minZ
	) {
		BlockPos pos = null;
		final Short2ObjectMap<List<Embed>> parts = contents.tickingParts > 0 ? contents.parts : null;
		final List<Embed> held = parts == null ? null : parts.get(LoggedFluidStorage.pack(x, y, z));
		if (ChunkSectionContents.ticks(held)) {
			final BlockPos at = new BlockPos(minX + x, minY + y, minZ + z);
			pos = at;
			for (Embed part : held) {
				if (!part.state().isRandomlyTicking() || !get(level, at).contains(part)) continue;

				CellPartContext.run(level, at, part, () -> part.state().randomTick(level, at, level.getRandom()));
			}
		}
		if (contents.tickingLoggedFluidCount <= 0) return;

		final PalettedContainer<FluidState> fluids = contents.loggedFluids;
		if (fluids == null) return;

		final FluidState fluid = fluids.get(x, y, z);
		if (!fluid.isRandomlyTicking() || !section.getBlockState(x, y, z).getFluidState().isEmpty()) return;

		fluid.randomTick(level, pos == null ? new BlockPos(minX + x, minY + y, minZ + z) : pos, level.getRandom());
	}

	public static void neighbourChanged(ServerLevel level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
		if (CellPartContext.owner(level, pos) != null) return;

		for (Embed part : get(level, pos)) {
			if (!get(level, pos).contains(part)) continue;

			CellPartContext.run(level, pos, part, () -> part.state().handleNeighborChanged(level, pos, block, orientation, movedByPiston));
		}
	}

	public static boolean hasAnalogPart(Level level, BlockPos pos, BlockState primary) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return false;
		for (Embed part : get(level, pos)) if (part.state().hasAnalogOutputSignal()) return true;
		return false;
	}

	public static int analogOutput(Level level, BlockPos pos, BlockState primary, Direction direction) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return 0;

		int strongest = 0;
		for (Embed part : get(level, pos)) {
			final BlockState state = part.state();
			if (state.hasAnalogOutputSignal()) strongest = Math.max(strongest, CellPartContext.call(level, pos, part, () -> state.getAnalogOutputSignal(level, pos, direction)));
		}

		return strongest;
	}

	public static boolean projectileHitPart(Level level, BlockHitResult hit, BlockState primary, Projectile projectile) {
		final BlockPos pos = hit.getBlockPos();
		final Embed part = usedPart(level, pos, primary, hit.getLocation(), CollisionContext.of(projectile));
		if (part == null) return false;

		CellPartContext.run(level, pos, part, () -> part.state().onProjectileHit(level, part.state(), hit, projectile));
		return true;
	}

	public static boolean mayHoldContentAround(Level level, BlockPos pos) {
		return EmbedRulesImpl.mayHoldContent(level.getBlockState(pos)) || EmbedRulesImpl.mayHoldContent(level.getBlockState(pos.below()));
	}

	public static void dowse(Level level, BlockPos pos) {
		if (level.isOutsideBuildHeight(pos) || !EmbedRulesImpl.mayHoldContent(level.getBlockState(pos))) return;

		for (Embed part : get(level, pos)) {
			if (!AbstractCandleBlock.isLit(part.state()) || !get(level, pos).contains(part)) continue;

			CellPartContext.run(level, pos, part, () -> AbstractCandleBlock.extinguish(null, part.state(), level, pos));
		}
	}

	public static int getSignal(BlockGetter level, BlockPos pos, Direction direction, int signal, boolean direct) {
		int strongest = signal;
		for (Embed part : get(level, pos)) {
			final BlockState state = part.state();
			if (!state.isSignalSource()) continue;

			final BlockBehaviourAccessor block = (BlockBehaviourAccessor) state.getBlock();
			final int partSignal = level instanceof Level world
				? CellPartContext.call(world, pos, part, () -> direct
					? block.frozenLib$getDirectSignal(state, level, pos, direction)
					: block.frozenLib$getSignal(state, level, pos, direction))
				: direct
					? block.frozenLib$getDirectSignal(state, level, pos, direction)
					: block.frozenLib$getSignal(state, level, pos, direction);
			strongest = Math.max(strongest, partSignal);
			if (strongest >= Redstone.SIGNAL_MAX) break;
		}

		return strongest;
	}

	public static @Nullable Embed peer(BlockGetter level, BlockPos pos, BlockState primary, double height) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return null;
		for (Embed part : get(level, pos)) {
			if (part.isCentered() && Math.abs(part.offset().y - height) < TIE) return part;
		}
		return null;
	}

	public static boolean setPeer(Level level, BlockPos pos, Embed peer, BlockState state, @Block.UpdateFlags int flags) {
		final List<Embed> parts = get(level, pos);
		final int index = parts.indexOf(peer);
		if (index < 0) return false;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.set(index, peer.withState(state));
		return CellPartContext.suspended(() -> set(level, pos, List.copyOf(updated), flags));
	}

	public static @Nullable Embed usedPart(BlockGetter level, BlockPos pos, BlockState primary, Vec3 location, CollisionContext aiming) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return null;

		final List<Embed> parts = get(level, pos);
		final int target = target(level, pos, primary, parts, location, aiming);
		return target < 0 ? null : parts.get(target);
	}

	public static @Nullable Embed asPart(Level level, BlockPos pos, BlockState state) {
		if (primary(level, pos) == state) return null;
		for (Embed part : get(level, pos)) {
			if (part.state() == state) return part;
		}
		return null;
	}

	public static VoxelShape insideShape(BlockGetter level, BlockPos pos, BlockState primary, VoxelShape shape, Entity entity) {
		if (shape == Shapes.block() || !EmbedRulesImpl.mayHoldContent(primary)) return shape;

		VoxelShape inside = shape;
		for (Embed part : get(level, pos)) {
			inside = Shapes.or(inside, StepSurfaces.cut(level, pos, part, part.state().getEntityInsideCollisionShape(level, pos, entity).move(part.offset())));
		}
		return inside;
	}

	public static @Nullable Embed burning(BlockGetter level, BlockPos pos, BlockState primary, ToIntFunction<BlockState> burnOdds) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return null;

		Embed burning = null;
		int odds = burnOdds.applyAsInt(primary);
		for (Embed part : get(level, pos)) {
			final int partOdds = burnOdds.applyAsInt(part.state());
			if (partOdds > odds) {
				odds = partOdds;
				burning = part;
			}
		}
		return burning;
	}

	public static boolean burn(Level level, BlockPos pos, Embed part) {
		if (!get(level, pos).contains(part)) return false;
		return remove(level, pos, part);
	}

	public static int igniteOdds(BlockGetter level, BlockPos pos, int odds, ToIntFunction<BlockState> igniteOdds) {
		int highest = odds;
		final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			neighbor.setWithOffset(pos, direction);
			if (!EmbedRulesImpl.mayHoldContent(level.getBlockState(neighbor))) continue;
			for (Embed part : get(level, neighbor)) highest = Math.max(highest, igniteOdds.applyAsInt(part.state()));
		}
		return highest;
	}

	public static @Nullable EncasedTile encasedCell(BlockGetter level, BlockPos pos) {
		if (level.isOutsideBuildHeight(pos)) return null;

		final ChunkAccess chunk = chunk(level, pos);
		return chunk == null ? null : LoggedFluidStorage.of(chunk, pos.getY()).frozenLib$getEncasedCell(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	public static BlockState throughCasing(BlockGetter level, BlockPos pos, BlockState state) {
		if (!EmbedRulesImpl.mayHoldContent(state)) return state;

		final EncasedTile encased = encasedCell(level, pos);
		return encased == null ? state : encased.state();
	}

	public static @Nullable EncasedTile releaseEncased(Level level, BlockPos pos) {
		if (level.isOutsideBuildHeight(pos)) return null;

		final LevelChunk chunk = level.getChunkAt(pos);
		final LoggedFluidSection section = LoggedFluidStorage.of(chunk, pos.getY());
		final EncasedTile encased = section.frozenLib$getEncasedCell(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		if (encased == null) return null;

		section.frozenLib$setEncased(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, null);
		chunk.markUnsaved();
		onChanged(level, pos, LoggedFluidStorage.encasedEmission(encased.state()) > 0);
		return encased;
	}

	public static void storeEncased(Level level, BlockPos pos, EncasedTile encased) {
		final LevelChunk chunk = level.getChunkAt(pos);
		LoggedFluidStorage.of(chunk, pos.getY()).frozenLib$setEncased(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, encased);
		chunk.markUnsaved();
		onChanged(level, pos, LoggedFluidStorage.encasedEmission(encased.state()) > 0);
	}

	public static Contents take(Level level, BlockPos pos) {
		final List<Embed> parts = get(level, pos);
		final EncasedTile encased = releaseEncased(level, pos);
		if (!parts.isEmpty()) set(level, pos, List.of(), false);
		return new Contents(parts, encased);
	}

	public static void triggerContents(ServerLevel level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> onHit) {
		final List<Embed> parts = get(level, pos);
		for (Embed part : parts) {
			if (!get(level, pos).contains(part)) continue;

			CellPartContext.run(level, pos, part, () -> part.state().onExplosionHit(level, pos, explosion, onHit));
		}
	}

	public static void explodeContents(ServerLevel level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> onHit) {
		final Contents contents = take(level, pos);
		final EncasedTile encased = contents.encased();
		if (encased != null) {
			final BlockEntity entity = encased.createBlockEntity(level, pos);
			explode(level, pos, explosion, onHit, encased.state(), entity);
			if (entity != null) entity.preRemoveSideEffects(pos, encased.state());
			for (Embed part : encased.parts()) explode(level, pos, explosion, onHit, part.state(), null);
		}
		for (Embed part : contents.parts()) {
			if (!CellPartRules.isMixMarker(part)) continue;
			addMixedDrop(level, pos);
			final boolean[] dropping = DROPPING_MARKER.get();
			dropping[0] = true;
			try {
				explode(level, pos, explosion, onHit, part.state(), null);
			} finally {
				dropping[0] = false;
			}
		}

		for (Embed part : contents.parts()) {
			if (!CellPartRules.isMixMarker(part)) explode(level, pos, explosion, onHit, part.state(), EmbedBlockEntities.forDrops(level, pos, part));
		}
	}

	private static boolean explode(
		ServerLevel level,
		BlockPos pos,
		Explosion explosion,
		BiConsumer<ItemStack, BlockPos> onHit,
		BlockState state,
		@Nullable BlockEntity entity
	) {
		if (!state.getBlock().dropFromExplosion(explosion)) return false;

		final LootParams.Builder params = new LootParams.Builder(level)
			.withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
			.withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
			.withOptionalParameter(LootContextParams.BLOCK_ENTITY, entity)
			.withOptionalParameter(LootContextParams.THIS_ENTITY, explosion.getDirectSourceEntity());
		if (explosion.getBlockInteraction() == Explosion.BlockInteraction.DESTROY_WITH_DECAY) params.withParameter(LootContextParams.EXPLOSION_RADIUS, explosion.radius());
		state.spawnAfterBreak(level, pos, ItemStack.EMPTY, explosion.getIndirectSourceEntity() instanceof Player, explosion.getDirectSourceEntity());
		state.getDrops(params).forEach(stack -> onHit.accept(stack, pos));

		return true;
	}

	public static boolean isImmovable(Level level, BlockPos pos) {
		for (Embed part : get(level, pos)) {
			final EmbedTypes.PistonAction action = CellPartRules.pistonAction(part.state(), false);
			if (action == EmbedTypes.PistonAction.IMMOVEABLE || part.state().hasBlockEntity() && CellPartRules.isCarried(action)) return true;
		}

		final BlockState encased = encased(level, pos);
		return encased != null && CellPartRules.pistonAction(encased, true) == EmbedTypes.PistonAction.IMMOVEABLE;
	}

	public static Contents takeMoving(Level level, BlockPos pos) {
		final Contents contents = take(level, pos);
		final List<Embed> carried = new ArrayList<>(contents.parts().size());
		for (Embed part : contents.parts()) {
			if (destroyedMarker(part)) destroy(level, pos, part);
		}
		for (Embed part : contents.parts()) {
			if (!destroyedMarker(part) && move(level, pos, part)) carried.add(part);
		}

		final EncasedTile encased = contents.encased();
		if (encased == null) return new Contents(List.copyOf(carried), null);

		final EmbedTypes.PistonAction action = CellPartRules.pistonAction(encased.state(), true);
		if (action == EmbedTypes.PistonAction.POPPED) destroy(level, pos, encased);

		return new Contents(List.copyOf(carried), CellPartRules.isCarried(action) ? encased : null);
	}

	private static boolean destroyedMarker(Embed part) {
		return CellPartRules.isMixMarker(part) && CellPartRules.pistonAction(part.state(), false) == EmbedTypes.PistonAction.POPPED;
	}

	private static boolean move(Level level, BlockPos pos, Embed part) {
		final EmbedTypes.PistonAction action = CellPartRules.pistonAction(part.state(), false);
		if (action == EmbedTypes.PistonAction.POPPED) destroy(level, pos, part);
		return CellPartRules.isCarried(action);
	}

	public static Contents peekMoving(Level level, BlockPos pos) {
		final List<Embed> carried = new ArrayList<>();
		for (Embed part : get(level, pos)) {
			if (CellPartRules.isCarried(CellPartRules.pistonAction(part.state(), false))) carried.add(part);
		}
		final EncasedTile encased = encasedCell(level, pos);

		return new Contents(List.copyOf(carried), encased != null && CellPartRules.isCarried(CellPartRules.pistonAction(encased.state(), true)) ? encased : null);
	}

	public static void dropMoving(Level level, BlockPos pos) {
		final Contents contents = take(level, pos);
		final EncasedTile encased = contents.encased();
		if (encased != null) destroy(level, pos, encased);
		for (Embed part : contents.parts()) if (CellPartRules.isMixMarker(part)) destroy(level, pos, part);
		for (Embed part : contents.parts()) if (!CellPartRules.isMixMarker(part)) destroy(level, pos, part);
	}

	public static void placeMoved(Level level, BlockPos pos, Contents contents) {
		final BlockState primary = level.getBlockState(pos);
		if (primary.isAir()) {
			drop(level, pos, contents);
			return;
		}

		if (contents.encased() != null) storeEncased(level, pos, contents.encased());
		if (contents.parts().isEmpty()) return;

		set(level, pos, contents.parts(), false);
		validate(level, pos, primary, true);
		updateNeighbors(level, pos, Block.UPDATE_ALL);
		if (level instanceof ServerLevel server && hasFiller(get(level, pos))) refitHost(server, pos, Block.UPDATE_ALL);
	}

	private static void drop(Level level, BlockPos pos, Contents contents) {
		if (contents.encased() != null) drop(level, pos, contents.encased());
		for (Embed part : contents.parts()) drop(level, pos, part);
	}

	public static void drop(Level level, BlockPos pos, EncasedTile encased) {
		if (level instanceof ServerLevel serverLevel) encased.drop(serverLevel, pos);
	}

	private static void destroy(Level level, BlockPos pos, EncasedTile encased) {
		level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, pos, Block.getId(encased.state()));
		drop(level, pos, encased);
	}

	public static BlockState surface(Level level, BlockPos pos, BlockState primary) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return primary;

		final List<Embed> parts = get(level, pos);
		final EncasedTile encased = encasedCell(level, pos);
		if (parts.isEmpty() && encased == null) return primary;
		final BlockState surface = surface(level, pos, primary, parts, encased);
		return surface == null ? primary : surface;
	}

	private static @Nullable BlockState surface(Level level, BlockPos pos, BlockState primary, List<Embed> parts, @Nullable EncasedTile encased) {
		BlockState surface = null;
		double top = Double.NEGATIVE_INFINITY;
		final double primaryTop = top(primary.getCollisionShape(level, pos));
		if (primaryTop > top) {
			top = primaryTop;
			surface = primary;
		}
		if (encased != null) {
			final double encasedTop = top(encased.state().getCollisionShape(level, pos));
			if (exposed(encased.state(), encasedTop, top)) {
				top = encasedTop;
				surface = encased.state();
			}
			for (Embed part : encased.parts()) {
				final double partTop = top(part.collisionShape(level, pos, CollisionContext.empty()));
				if (exposed(part.state(), partTop, top)) {
					top = partTop;
					surface = part.state();
				}
			}
		}

		for (Embed part : parts) {
			final double partTop = top(part.collisionShape(level, pos, CollisionContext.empty()));
			if (partTop > top) {
				top = partTop;
				surface = part.state();
			}
		}

		return surface;
	}

	public static BlockState footing(Level level, BlockPos pos, BlockState primary, Entity entity, double depth) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return primary;

		final List<Embed> parts = get(level, pos);
		final EncasedTile encased = encasedCell(level, pos);
		final Footing footing = footing(level, pos, primary, entity, depth, parts, encased);
		if (footing == null || footing.state == null) return primary;
		if (footing.state != primary || encased == null || depth <= SUPPORT_DEPTH) return footing.state;

		final Footing support = footing(level, pos, primary, entity, SUPPORT_DEPTH, parts, encased);
		return support == null || support.state == null ? primary : support.state;
	}

	public static boolean holdsAbove(Level level, BlockPos pos, Entity entity, double depth) {
		final BlockState primary = primary(level, pos);
		if (!EmbedRulesImpl.mayHoldContent(primary)) return false;

		final Footing footing = footing(level, pos, primary, entity, depth, get(level, pos), encasedCell(level, pos));
		return footing != null && footing.state != null && footing.spans && footing.top > 1D + TIE;
	}

	public static @Nullable BlockState covering(Level level, BlockPos pos, Entity entity) {
		final BlockState primary = primary(level, pos);
		if (!EmbedRulesImpl.mayHoldContent(primary)) return null;

		final List<Embed> parts = get(level, pos);
		final Footing effect = footing(level, pos, primary, entity, EFFECT_DEPTH, parts, encasedCell(level, pos));
		if (effect == null || effect.state == null) return null;

		for (Embed part : parts) {
			if (part.state() == effect.state || !coversSteps(part.state())) continue;

			for (AABB box : part.shape(level, pos, CollisionContext.empty()).toAabbs()) {
				if (effect.under(box) && Math.abs(box.minY - effect.top) <= TIE) return part.state();
			}
		}

		return null;
	}

	public static BlockState stepCovering(Level level, BlockPos pos, BlockState primary) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return primary;
		for (Embed part : get(level, pos)) {
			if (part.offset().equals(Vec3.ZERO) && coversSteps(part.state())) return part.state();
		}
		return primary;
	}

	private static boolean coversSteps(BlockState state) {
		return state.is(BlockTags.INSIDE_STEP_SOUND_BLOCKS) || state.is(BlockTags.COMBINATION_STEP_SOUND_BLOCKS);
	}

	private static @Nullable Footing footing(
		Level level,
		BlockPos pos,
		BlockState primary,
		Entity entity,
		double depth,
		List<Embed> parts,
		@Nullable EncasedTile encased
	) {
		if (parts.isEmpty() && encased == null) return null;

		final Footing footing = new Footing(pos, entity, depth);
		footing.consider(primary, primary.getCollisionShape(level, pos), false);
		if (encased != null) {
			footing.consider(encased.state(), encased.state().getCollisionShape(level, pos), EmbedRulesImpl.rendersOver(encased.state()));
			for (Embed part : encased.parts()) {
				footing.consider(part.state(), part.collisionShape(level, pos, CollisionContext.empty()), EmbedRulesImpl.rendersOver(part.state()));
			}
		}

		for (Embed part : parts) footing.consider(part.state(), part.collisionShape(level, pos, CollisionContext.empty()), true);

		return footing;
	}

	public static @Nullable BlockPos climbable(Level level, Entity entity) {
		final BlockPos center = entity.blockPosition();
		if (!partsAtHeight(level, center.getX() - 1, center.getZ() - 1, center.getX() + 1, center.getZ() + 1, center.getY())) return null;

		final Vec3 at = entity.position();
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				pos.set(center.getX() + dx, center.getY(), center.getZ() + dz);
				for (Embed part : get(level, pos)) {
					if (!part.state().is(BlockTags.CLIMBABLE)) continue;

					if (new AABB(pos).move(part.offset()).contains(at)) return pos.immutable();
				}
			}
		}

		return null;
	}

	private static boolean partsAtHeight(Level level, int minX, int minZ, int maxX, int maxZ, int y) {
		if (level.isOutsideBuildHeight(y)) return false;

		for (int chunkX = SectionPos.blockToSectionCoord(minX); chunkX <= SectionPos.blockToSectionCoord(maxX); chunkX++) {
			for (int chunkZ = SectionPos.blockToSectionCoord(minZ); chunkZ <= SectionPos.blockToSectionCoord(maxZ); chunkZ++) {
				final ChunkAccess chunk = level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
				if (chunk != null && !CellPartStorage.of(chunk.getSection(chunk.getSectionIndex(y))).frozenLib$getParts().isEmpty()) return true;
			}
		}

		return false;
	}

	private static boolean exposed(BlockState member, double memberTop, double top) {
		if (memberTop == Double.NEGATIVE_INFINITY) return false;
		return EmbedRulesImpl.rendersOver(member) ? memberTop >= top - TIE : memberTop > top + TIE;
	}

	private static double top(VoxelShape shape) {
		return shape.isEmpty() ? Double.NEGATIVE_INFINITY : shape.max(Direction.Axis.Y);
	}

	public static VoxelShape withMembers(ChunkAccess chunk, BlockGetter level, BlockPos pos, VoxelShape shape, CollisionContext context) {
		final int index = chunk.getSectionIndex(pos.getY());
		if (index < 0 || index >= chunk.getSectionsCount()) return shape;
		return withMembers(chunk.getSection(index), level, pos, shape, context);
	}

	public static VoxelShape withMembers(LevelChunkSection section, BlockGetter level, BlockPos pos, VoxelShape shape, CollisionContext context) {
		final int x = pos.getX() & 15;
		final int y = pos.getY() & 15;
		final int z = pos.getZ() & 15;
		final List<Embed> parts = CellPartStorage.of(section).frozenLib$getParts(x, y, z);
		final VoxelShape combined = parts.isEmpty() ? shape : withParts(shape, parts, part -> part.collisionShape(level, pos, context));
		final EncasedTile encased = LoggedFluidStorage.of(section).frozenLib$getEncasedCell(x, y, z);
		if (encased == null) return combined;

		return withParts(
			OrientedShape.or(
				combined,
				encased.state().getCollisionShape(level, pos, context)
			),
			encased.parts(),
			part -> part.collisionShape(level, pos, context)
		);
	}

	public static VoxelShape withMembers(BlockGetter level, BlockPos pos, VoxelShape shape, CollisionContext context) {
		final ChunkAccess chunk = chunk(level, pos);
		return chunk == null ? shape : withMembers(chunk, level, pos, shape, context);
	}

	public static boolean hasLargeMember(ChunkAccess chunk, BlockPos pos) {
		final int index = chunk.getSectionIndex(pos.getY());
		if (index < 0 || index >= chunk.getSectionsCount()) return false;
		return hasLargeMember(chunk.getSection(index), pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	/**
	 * Collects the collisions of embeds and encased blocks in tiles the box meets.
	 *
	 * @param into receives the shapes, or null to only test
	 * @return whether any meets the box
	 */
	public static boolean collideMembers(Level level, @Nullable Entity entity, AABB box, @Nullable List<VoxelShape> into) {
		final int minX = Mth.floor(box.minX - COLLISION_EPSILON);
		final int minY = Mth.floor(box.minY - COLLISION_EPSILON);
		final int minZ = Mth.floor(box.minZ - COLLISION_EPSILON);
		final int maxX = Mth.floor(box.maxX + COLLISION_EPSILON);
		final int maxY = Mth.floor(box.maxY + COLLISION_EPSILON);
		final int maxZ = Mth.floor(box.maxZ + COLLISION_EPSILON);

		final CollisionContext context = entity == null ? CollisionContext.empty() : CollisionContext.of(entity);
		final VoxelShape boxShape = Shapes.create(box);
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean found = false;
		for (int chunkX = (minX - 1) >> 4; chunkX <= (maxX + 1) >> 4; chunkX++) {
			for (int chunkZ = (minZ - 1) >> 4; chunkZ <= (maxZ + 1) >> 4; chunkZ++) {
				if (!(level.getChunkForCollisions(chunkX, chunkZ) instanceof ChunkAccess chunk)) continue;

				for (int sectionY = (minY - 1) >> 4; sectionY <= (maxY + 1) >> 4; sectionY++) {
					final int index = chunk.getSectionIndexFromSectionY(sectionY);
					if (index < 0 || index >= chunk.getSectionsCount() || !hasContents(chunk, index)) continue;

					final LevelChunkSection section = chunk.getSection(index);
					final int fromX = Math.max(minX - 1, chunkX << 4);
					final int toX = Math.min(maxX + 1, (chunkX << 4) + 15);
					final int fromY = Math.max(minY - 1, sectionY << 4);
					final int toY = Math.min(maxY + 1, (sectionY << 4) + 15);
					final int fromZ = Math.max(minZ - 1, chunkZ << 4);
					final int toZ = Math.min(maxZ + 1, (chunkZ << 4) + 15);
					for (int y = fromY; y <= toY; y++) {
						for (int z = fromZ; z <= toZ; z++) {
							for (int x = fromX; x <= toX; x++) {
								final boolean edge = x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ;
								if (edge && !hasLargeMember(section, x & 15, y & 15, z & 15)) continue;

								final VoxelShape members = withMembers(section, level, pos.set(x, y, z), Shapes.empty(), context);
								if (members.isEmpty()) continue;

								final VoxelShape moved = members.move(x, y, z);
								if (!Shapes.joinIsNotEmpty(moved, boxShape, BooleanOp.AND)) continue;

								if (into == null) return true;

								into.add(moved);
								found = true;
							}
						}
					}
				}
			}
		}

		return found;
	}

	public static boolean removeTargeted(CellPartTarget target, Level level, BlockPos pos, BooleanSupplier original) {
		final Embed part = target.frozenLib$getTarget(pos);
		if (!target.frozenLib$preventsDrops() || !breaksMixHost(level, pos, part)) return removeTargeted(target, level, pos, part, original);

		final UndroppedMarkers undropped = UNDROPPED_MARKERS.get();
		final Level outerLevel = undropped.level;
		final long outerPos = undropped.pos;
		undropped.level = level;
		undropped.pos = pos.asLong();
		try {
			return removeTargeted(target, level, pos, part, original);
		} finally {
			undropped.level = outerLevel;
			undropped.pos = outerPos;
		}
	}

	private static boolean removeTargeted(CellPartTarget target, Level level, BlockPos pos, @Nullable Embed part, BooleanSupplier original) {
		if (part == null) return original.getAsBoolean();

		target.frozenLib$setTarget(pos, null);
		return remove(level, pos, part);
	}

	private static boolean breaksMixHost(Level level, BlockPos pos, @Nullable Embed part) {
		final List<Embed> parts = get(level, pos);
		if (!MixedSlots.hasMarkers(parts)) return false;
		final BlockState primary = level.getBlockState(pos);
		return part == null ? EmbedRulesImpl.mix(primary).isPresent() : part.equals(MixedSlots.hostPart(primary, parts));
	}

	public static void clearReplaced(ChunkAccess chunk, BlockPos pos) {
		final int index = chunk.getSectionIndex(pos.getY());
		if (!hasContents(chunk, index)) return;

		final LevelChunkSection section = chunk.getSection(index);
		final int x = pos.getX() & 15;
		final int y = pos.getY() & 15;
		final int z = pos.getZ() & 15;
		CellPartStorage.of(section).frozenLib$setParts(x, y, z, List.of());
		LoggedFluidStorage.of(section).frozenLib$setEncased(x, y, z, null);
	}

	public static boolean hasContents(ChunkAccess chunk, int sectionIndex) {
		final LevelChunkSection[] sections = chunk.getSections();
		if (sectionIndex < 0 || sectionIndex >= sections.length) return false;

		final LevelChunkSection section = sections[sectionIndex];
		return !CellPartStorage.of(section).frozenLib$getParts().isEmpty() || !LoggedFluidStorage.of(section).frozenLib$getEncased().isEmpty();
	}

	public static boolean hasLargeMember(LevelChunkSection section, int x, int y, int z) {
		if (anyLarge(CellPartStorage.of(section).frozenLib$getParts(x, y, z))) return true;

		final EncasedTile encased = LoggedFluidStorage.of(section).frozenLib$getEncasedCell(x, y, z);
		return encased != null && (encased.state().hasLargeCollisionShape() || anyLarge(encased.parts()));
	}

	private static boolean anyLarge(List<Embed> parts) {
		for (Embed part : parts) {
			if (part.state().hasLargeCollisionShape() || !part.offset().equals(Vec3.ZERO)) return true;
		}

		return false;
	}

	public static BlockState pathState(BlockGetter level, BlockPos pos, BlockState state) {
		if (!EmbedRulesImpl.mayHoldContent(state) || state.hasLargeCollisionShape()) return state;

		final EncasedTile encased = encasedCell(level, pos);
		if (encased != null && encased.state().hasLargeCollisionShape()) return encased.state();
		for (Embed part : get(level, pos)) if (part.state().hasLargeCollisionShape()) return part.state();

		return state;
	}

	public static boolean supports(BlockGetter level, BlockPos pos, BlockState primary, Direction direction, SupportType type) {
		if (!(level instanceof Level world) || !EmbedRulesImpl.mayHoldContent(primary)) return false;
		if (world instanceof ServerLevel serverLevel && !serverLevel.getServer().isSameThread()) return false;

		final List<Embed> parts = get(world, pos);
		if (parts.isEmpty()) return false;

		VoxelShape support = primary.getBlockSupportShape(level, pos);
		for (Embed part : parts) {
			if (CellPartRules.isHanging(part) || CellPartRules.isMixMarker(part)) continue;

			final VoxelShape shape = part.state().getBlockSupportShape(level, pos);
			support = Shapes.or(
				support,
				part.offset().equals(Vec3.ZERO)
					? shape
					: Shapes.join(StepSurfaces.cut(primary, part, shape.move(part.offset())), Shapes.block(), BooleanOp.AND)
			);
		}

		return switch (type) {
			case FULL -> Block.isFaceFull(support, direction);
			case CENTER -> !Shapes.joinIsNotEmpty(support.getFaceShape(direction), CENTER_SUPPORT, BooleanOp.ONLY_SECOND);
			case RIGID -> !Shapes.joinIsNotEmpty(support.getFaceShape(direction), RIGID_SUPPORT, BooleanOp.ONLY_SECOND);
		};
	}

	public static void onChanged(Level level, BlockPos pos, boolean light) {
		if (light) level.getLightEngine().checkBlock(pos);

		if (level instanceof ServerLevel serverLevel) {
			serverLevel.getPathTypeCache().invalidate(pos);
			markChanged(serverLevel, pos);
		} else if (level.isClientSide()) {
			final BlockState state = level.getBlockState(pos);
			level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
		}
	}

	private static void markChanged(ServerLevel level, BlockPos pos) {
		final ServerChunkCacheAccessor accessor = (ServerChunkCacheAccessor) level.getChunkSource();
		final ChunkHolder holder = accessor.frozenLib$getVisibleChunkIfPresent(
			ChunkPos.pack(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))
		);
		if (holder != null && ((LoggedChunkHolder) holder).frozenLib$contentsChanged(pos)) accessor.frozenLib$getChunkHoldersToBroadcast().add(holder);
	}

	public static boolean onContents(BlockGetter level, BlockPos pos, Vec3 location) {
		final List<Embed> parts = get(level, pos);
		if (parts.isEmpty()) return false;

		final Vec3 local = location.subtract(pos.getX(), pos.getY(), pos.getZ());
		for (Embed part : parts) {
			if (CellPartRules.isMixMarker(part)) continue;
			for (AABB box : part.shape(level, pos, CollisionContext.empty()).toAabbs()) {
				if (box.inflate(1.0E-4).contains(local)) return true;
			}
		}

		return false;
	}

	/**
	 * @param aiming the context of what aims, so held-item shapes such as scaffolding's match the ray that hit them
	 */
	public static int target(BlockGetter level, BlockPos pos, BlockState primary, List<Embed> parts, Vec3 location, CollisionContext aiming) {
		if (parts.isEmpty()) return -1;

		final Vec3 local = location.subtract(pos.getX(), pos.getY(), pos.getZ());
		int target = -1;
		double closest = OrientedShape.distanceSqr(BlockShapeOverrideHelper.getBase(primary, level, pos, aiming, primary.getShape(level, pos, aiming)), local);
		int filler = -1;
		double fillerDistance = Double.MAX_VALUE;
		for (int i = 0; i < parts.size(); i++) {
			final Embed part = parts.get(i);
			if (CellPartRules.isMixMarker(part)) continue;

			final VoxelShape selection = BlockShapeOverrideHelper.getBaseCell(part.state(), level, pos, aiming, part.state().getShape(level, pos, aiming));
			final double distance = OrientedShape.distanceSqr(StepSurfaces.cut(level, pos, part, selection.move(part.offset())), local);
			if (CellPartRules.isFillerPart(part)) {
				if (distance < fillerDistance) {
					filler = i;
					fillerDistance = distance;
				}
				continue;
			}

			if (distance <= closest + TIE) {
				target = i;
				closest = distance;
			}
		}

		return filler >= 0 && fillerDistance + TIE < closest ? filler : target;
	}

	public static FluidState getFillerFluid(BlockGetter level, BlockPos pos) {
		if (!LoadedBlockShapeFeatures.hasFluidFillers() || !sectionHasParts(level, pos)) return LoggedFluidStorage.getEmptyState();

		for (Embed part : get(level, pos)) {
			if (!CellPartRules.isFillerPart(part)) continue;

			final FluidState fluid = part.state().getFluidState();
			if (!fluid.isEmpty()) return fluid;
		}

		return LoggedFluidStorage.getEmptyState();
	}

	public static BlockState waterLikeState(BlockGetter level, BlockPos pos, BlockState host) {
		if (host.getBlock() instanceof WaterLikeBlock || !EmbedRulesImpl.mayHoldContent(host)) return host;
		final BlockState filler = getFillerPartState(level, pos);
		return filler != null && filler.getBlock() instanceof WaterLikeBlock ? filler : host;
	}

	public static @Nullable BlockState getFillerPartState(BlockGetter level, BlockPos pos) {
		for (Embed part : get(level, pos)) {
			if (CellPartRules.isFillerPart(part)) return part.state();
		}
		return null;
	}

	public static VoxelShape withParts(VoxelShape shape, List<Embed> parts, PartShape partShape) {
		VoxelShape combined = shape;
		for (Embed part : parts) {
			if (!CellPartRules.isMixMarker(part)) combined = OrientedShape.or(combined, partShape.get(part));
		}
		return combined;
	}

	public static @Nullable InteractionResult place(BlockItem item, BlockPlaceContext context) {
		if (!item.getBlock().isEnabled(context.getLevel().enabledFeatures())) return null;

		final InteractionResult mixed = mix(item, context);
		if (mixed != null) return mixed;

		if (EmptyTile.is(context.getLevel().getBlockState(context.getClickedPos()))) return fitsEmptyTile(item, context) ? null : InteractionResult.FAIL;

		final InteractionResult filled = placeIntoFiller(item, context);
		if (filled != null) return filled;

		final InteractionResult result = placeInCell(item, context);
		if (result == null) {
			final BlockPlaceContext beyond = beyondTile(context);
			if (beyond != null) return item.place(beyond);
		}

		return result == null && enclosed(context) ? InteractionResult.FAIL : result;
	}

	public static boolean placesIntoFiller(BlockPlaceContext context, BlockState targetState) {
		if (!isFillerState(targetState) || !(context.getItemInHand().getItem() instanceof BlockItem item)) return false;
		return CellPartRules.canShareIn(CellPartRules.dry(item.getBlock().defaultBlockState()), targetState);
	}

	public static boolean isFillerState(BlockState state) {
		return state.frozenLib$hasFillerShape();
	}

	/**
	 * @return whether a filler at the tile has a face on that side, which it lacks toward a filler it merges with
	 */
	public static boolean fillerFaceShown(BlockGetter level, BlockPos pos, BlockState filler, Direction directionToNeighbour) {
		if (level instanceof ServerLevel server && !server.getServer().isSameThread()) return true;

		final BlockPos neighbourPos = pos.relative(directionToNeighbour);
		final BlockState neighbourState = loadedState(level, neighbourPos);
		if (neighbourState == null) return true;
		if (isFillerState(neighbourState)) return !filler.skipRendering(neighbourState, directionToNeighbour);
		if (!EmbedRulesImpl.mayHoldContent(neighbourState)) return true;

		final BlockState around = getFillerPartState(level, neighbourPos);
		return around == null || !filler.skipRendering(around, directionToNeighbour);
	}

	public static VoxelShape shownFillerSupport(BlockGetter level, BlockPos pos, BlockState filler, VoxelShape support) {
		int shown = 0;
		for (Direction side : Direction.values()) {
			if (fillerFaceShown(level, pos, filler, side)) shown |= 1 << side.ordinal();
		}
		if (shown == ALL_FACES) return support;
		if (support == Shapes.block()) return SHOWN_FACES[shown];

		VoxelShape kept = Shapes.empty();
		for (Direction side : Direction.values()) {
			if ((shown & 1 << side.ordinal()) != 0) kept = Shapes.or(kept, Shapes.join(support, FACE_SLABS[side.ordinal()], BooleanOp.AND));
		}

		return kept;
	}

	private static VoxelShape[] faceSlabs() {
		final double depth = 1D / 16D;
		final VoxelShape[] slabs = new VoxelShape[Direction.values().length];
		for (Direction side : Direction.values()) {
			slabs[side.ordinal()] = switch (side) {
				case DOWN -> Shapes.box(0D, 0D, 0D, 1D, depth, 1D);
				case UP -> Shapes.box(0D, 1D - depth, 0D, 1D, 1D, 1D);
				case NORTH -> Shapes.box(0D, 0D, 0D, 1D, 1D, depth);
				case SOUTH -> Shapes.box(0D, 0D, 1D - depth, 1D, 1D, 1D);
				case WEST -> Shapes.box(0D, 0D, 0D, depth, 1D, 1D);
				case EAST -> Shapes.box(1D - depth, 0D, 0D, 1D, 1D, 1D);
			};
		}
		return slabs;
	}

	private static VoxelShape[] shownFaces() {
		final VoxelShape[] shapes = new VoxelShape[ALL_FACES + 1];
		for (int shown = 0; shown <= ALL_FACES; shown++) {
			VoxelShape shape = Shapes.empty();
			for (Direction side : Direction.values()) {
				if ((shown & 1 << side.ordinal()) != 0) shape = Shapes.or(shape, FACE_SLABS[side.ordinal()]);
			}
			shapes[shown] = shape.optimize();
		}
		return shapes;
	}

	private static @Nullable BlockState loadedState(BlockGetter level, BlockPos pos) {
		if (level.isOutsideBuildHeight(pos)) return null;

		final ChunkAccess chunk = loadedChunk(level, SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
		if (chunk != null) return chunk.getBlockState(pos);
		return level instanceof LevelReader || level instanceof ChunkAccess ? null : level.getBlockState(pos);
	}

	private static @Nullable InteractionResult placeIntoFiller(BlockItem item, BlockPlaceContext context) {
		if (context.replacingClickedOnBlock()) return null;

		final Level level = context.getLevel();
		final BlockPos pos = context.getClickedPos();
		final BlockState filler = level.getBlockState(pos);
		if (!isFillerState(filler) || !get(level, pos).isEmpty()) return null;

		final BlockState placed = withItemState(context, ((BlockItemAccessor) item).frozenLib$getPlacementState(context));
		if (placed == null) return null;

		final BlockState host = CellPartRules.dry(placed);
		final Embed part = new Embed(filler);
		if (!CellPartRules.canShareIn(host, filler) || !CellPartRules.fits(level, pos, host, List.of(), part)) return null;

		return finish(context, pos, part, List.of(part), host);
	}

	/**
	 * @return the tile the clicked surface lies in when it is part of an embed reaching out of the clicked tile, otherwise null
	 */
	public static @Nullable BlockPos beyondClicked(Level level, BlockPos clicked, Direction face, Vec3 location) {
		final BlockPos surface = BlockPos.containing(location.x - face.getStepX() * EDGE, location.y - face.getStepY() * EDGE, location.z - face.getStepZ() * EDGE);
		return surface.equals(clicked) || get(level, clicked).isEmpty() ? null : surface;
	}

	private static @Nullable BlockPlaceContext beyondTile(BlockPlaceContext context) {
		if (context instanceof BeyondPlaceContext) return null;

		final Level level = context.getLevel();
		final Direction face = context.getClickedFace();
		final BlockPos clicked = context.replacingClickedOnBlock() ? context.getClickedPos() : context.getClickedPos().relative(face.getOpposite());
		final BlockPos surface = beyondClicked(level, clicked, face, context.getClickLocation());
		if (surface == null) return null;

		final List<Embed> parts = get(level, clicked);
		final int target = target(level, clicked, level.getBlockState(clicked), parts, context.getClickLocation(), aiming(context));
		if (target < 0) return null;

		final Embed part = parts.get(target);
		final boolean replaced = CellPartContext.call(level, clicked, part, () -> part.state().canBeReplaced(new CellPlaceContext(context, surface)));
		return new BeyondPlaceContext(context, replaced ? surface : surface.relative(face));
	}

	private static boolean fitsEmptyTile(BlockItem item, BlockPlaceContext context) {
		final Level level = context.getLevel();
		final BlockPos pos = context.getClickedPos();
		final BlockState placed = withItemState(context, ((BlockItemAccessor) item).frozenLib$getPlacementState(context));
		if (placed == null || EmptyTile.is(placed) || !placed.canSurvive(level, pos)) return false;

		final List<Embed> parts = get(level, pos);
		final List<Embed> lost = new ArrayList<>();
		return settle(level, pos, placed, parts, level.getFluidState(pos), lost, false).equals(parts) && lost.isEmpty();
	}

	private static boolean enclosed(BlockPlaceContext context) {
		if (context.replacingClickedOnBlock()) return false;

		final Direction face = context.getClickedFace();
		final BlockPos pos = context.getClickedPos().relative(face.getOpposite());
		final Vec3 location = context.getClickLocation();
		if (!isInside(pos, face, location)) return false;

		final Level level = context.getLevel();
		final BlockState primary = level.getBlockState(pos);
		if (!EmbedRulesImpl.mayHoldContent(primary)) return false;

		final List<Embed> parts = get(level, pos);
		if (parts.isEmpty()) return false;

		final Direction.Axis axis = face.getAxis();
		final Vec3 from = location.relative(face, EDGE);
		final Vec3 to = location.with(axis, pos.get(axis) + (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1D : 0D));
		if (primary.getCollisionShape(level, pos).clip(from, to, pos) != null) return true;

		for (Embed part : parts) {
			if (part.collisionShape(level, pos, CollisionContext.empty()).clip(from, to, pos) != null) return true;
		}
		return false;
	}

	public static boolean membersReplaceable(Level level, BlockPos pos, BlockPlaceContext context) {
		if (CellPartContext.inCell(level, pos)) return true;

		for (Embed part : get(level, pos)) {
			if (CellPartRules.isMixMarker(part)) continue;
			if (!CellPartContext.call(level, pos, part, () -> part.state().canBeReplaced(context))) return false;
		}

		return true;
	}

	public static boolean partsNear(Level level, BlockPos pos) {
		final int y = pos.getY();
		if (level.isOutsideBuildHeight(y)) return false;

		final int chunkX = SectionPos.blockToSectionCoord(pos.getX());
		final int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
		return partsAround(level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false), y) || partsAcrossEdges(level, pos, chunkX, chunkZ, y);
	}

	public static boolean linesNeedContext(Level level, BlockPos pos, BlockState state) {
		final int y = pos.getY();
		if (level.isOutsideBuildHeight(y)) return false;

		final int chunkX = SectionPos.blockToSectionCoord(pos.getX());
		final int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
		final ChunkAccess own = level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
		if (own == null) return partsAcrossEdges(level, pos, chunkX, chunkZ, y) || sharesCell(level, pos, state);
		if (partsAround(own, y)) return true;

		final BlockState primary = own.getBlockState(pos);
		return !primary.isAir() && !CellPartRules.kin(primary, state) || partsAcrossEdges(level, pos, chunkX, chunkZ, y);
	}

	private static boolean partsAcrossEdges(Level level, BlockPos pos, int chunkX, int chunkZ, int y) {
		final int x = pos.getX() & 15;
		final int z = pos.getZ() & 15;
		return x == 15 && partsAround(level.getChunk(chunkX + 1, chunkZ, ChunkStatus.FULL, false), y)
			|| x == 0 && partsAround(level.getChunk(chunkX - 1, chunkZ, ChunkStatus.FULL, false), y)
			|| z == 15 && partsAround(level.getChunk(chunkX, chunkZ + 1, ChunkStatus.FULL, false), y)
			|| z == 0 && partsAround(level.getChunk(chunkX, chunkZ - 1, ChunkStatus.FULL, false), y);
	}

	private static boolean partsAround(@Nullable ChunkAccess chunk, int y) {
		if (chunk == null) return false;

		final int from = Math.max(chunk.getSectionIndex(y - 1), 0);
		final int to = Math.min(chunk.getSectionIndex(y + 1), chunk.getSectionsCount() - 1);
		for (int index = from; index <= to; index++) {
			if (!CellPartStorage.of(chunk.getSection(index)).frozenLib$getParts().isEmpty()) return true;
		}

		return false;
	}

	public static boolean sharesCell(Level level, BlockPos pos, BlockState state) {
		if (level.isOutsideBuildHeight(pos)) return false;

		final BlockState primary = primary(level, pos);
		return !primary.isAir() && !CellPartRules.kin(primary, state) || !get(level, pos).isEmpty();
	}

	public static boolean survivesOnContents(LevelReader level, BlockPos pos, BlockState state) {
		if (!(level instanceof Level world) || SupportView.isActive()) return false;

		final BlockPos below = pos.below();
		if (world.isOutsideBuildHeight(below)) return false;

		final BlockState primary = primary(world, below);
		if (!EmbedRulesImpl.mayHoldContent(primary) || get(world, below).isEmpty() || !supports(world, below, primary, Direction.UP, SupportType.FULL)) return false;
		return SupportView.check(world, below, () -> state.canSurvive(level, pos));
	}

	private static @Nullable InteractionResult placeInCell(BlockItem item, BlockPlaceContext context) {
		if (!CellPartRules.isPartCandidate(item.getBlock()) && !CellPartRules.isPartCandidate(wallForm(item))) return null;

		final BlockState placing = item.getBlock().defaultBlockState();
		final boolean stackable = CellPartRules.isStackable(placing);

		final Level level = context.getLevel();
		final Direction face = context.getClickedFace();
		final BlockPos hitPos = context.replacingClickedOnBlock() ? context.getClickedPos() : context.getClickedPos().relative(face.getOpposite());
		final BlockState hitState = level.getBlockState(hitPos);
		final List<Embed> hitParts = get(level, hitPos);
		final int target = target(level, hitPos, hitState, hitParts, context.getClickLocation(), aiming(context));

		final boolean inside = isInside(hitPos, face, context.getClickLocation());
		final boolean layered = placing.hasProperty(BlockStateProperties.LAYERS);
		if (stackable && layered && face == Direction.UP && StepSurfaces.stepped(hitState)
			&& (target < 0 || CellPartRules.isRestingLayer(hitParts.get(target)) && hitParts.get(target).state().is(placing.getBlock()))) {
			final InteractionResult covered = coverStepsByHand(context, hitPos, hitState, hitParts, placing, target);
			if (covered != null) return covered;
		}

		final int standing = face == Direction.UP && inside ? standingOnClicked(context, hitPos, hitState, hitParts, target) : -1;
		if (standing >= 0) {
			final InteractionResult mixed = mixPart(context, item, hitPos, hitState, hitParts, standing);
			if (mixed != null) return mixed;
			if (hitParts.get(standing).state().is(placing.getBlock())) {
				final InteractionResult grown = growPart(context, item, hitPos, hitParts, standing);
				if (grown != null) return grown;
			}
		}

		if (target >= 0) {
			final InteractionResult mixed = mixPart(context, item, hitPos, hitState, hitParts, target);
			if (mixed != null) return mixed;
		}

		if (target >= 0 && hitParts.get(target).state().is(placing.getBlock())) {
			final InteractionResult grown = growPart(context, item, hitPos, hitParts, target);
			if (grown != null) return grown;
		} else if (target < 0 && stackable && layered && hitState.is(placing.getBlock())) {
			return null;
		}

		if (!stackable && inside && target < 0 && CellPartRules.isStackable(hitState)) {
			final int buried = partOf(hitParts, placing.getBlock());
			if (buried >= 0) {
				final InteractionResult mixed = mixPart(context, item, hitPos, hitState, hitParts, buried);
				if (mixed != null) return mixed;
				final InteractionResult grown = growPart(context, item, hitPos, hitParts, buried);
				if (grown != null) return grown;
			}
		}

		if (face == Direction.UP && target < 0 && StepSurfaces.stepped(hitState)) {
			final InteractionResult result = restOnStep(context, item, hitPos, hitState, hitParts);
			if (result != null) return result;
		}

		if (face == Direction.UP && inside && CellPartRules.isTop(hitParts, target)) {
			final InteractionResult result = restOnTop(context, item, hitPos, hitState, hitParts);
			if (result != null) return result;
		}

		if (face == Direction.DOWN && inside && target < 0 && CellPartRules.canHangFrom(hitState)) {
			final InteractionResult result = hangUnder(context, item, hitPos, hitState, hitParts);
			if (result != null) return result;
		}

		if (stackable) {
			if (!context.replacingClickedOnBlock()) {
				final BlockPos clicked = LayerSnowfall.lowerHalf(level, hitPos);
				if (CellPartRules.canLayerInto(level.getBlockState(clicked), placing)) {
					final InteractionResult result = layerInto(context, item, clicked);
					if (result != null) return result;
				}
			}

			final BlockPos placed = LayerSnowfall.lowerHalf(level, context.getClickedPos());
			if (CellPartRules.canLayerInto(level.getBlockState(placed), placing)) {
				final InteractionResult result = layerInto(context, item, placed);
				if (result != null) return result;
				if (get(level, placed).stream().anyMatch(part -> CellPartRules.isLayer(part) && part.state().is(placing.getBlock()))) return InteractionResult.FAIL;
			}
			return null;
		}

		if (target < 0 && inside && face.getAxis().isHorizontal() && CellPartRules.canAttachTo(hitState)) {
			final InteractionResult result = attach(context, item, hitPos, hitState, face);
			if (result != null) return result;
		}

		if (inside && !context.replacingClickedOnBlock()) {
			final InteractionResult result = share(new CellPlaceContext(context, hitPos), item, hitPos);
			if (result != null) return result;
		}

		return context.canPlace() ? null : share(context, item, context.getClickedPos());
	}

	private static int partOf(List<Embed> parts, Block block) {
		for (int i = 0; i < parts.size(); i++) {
			if (!CellPartRules.isMixMarker(parts.get(i)) && parts.get(i).state().is(block)) return i;
		}
		return -1;
	}

	private static int standingOnClicked(BlockPlaceContext context, BlockPos pos, BlockState primary, List<Embed> parts, int target) {
		final Vec3 location = context.getClickLocation();
		final double top;
		if (target >= 0) {
			final Embed clicked = parts.get(target);
			if (!CellPartRules.isResting(clicked) && !clicked.offset().equals(Vec3.ZERO)) return -1;
			top = clicked.offset().y + CellPartRules.surface(clicked.state());
		} else if (StepSurfaces.stepped(primary)) {
			final StepSurfaces.Step step = StepSurfaces.nearest(primary, location.x - pos.getX(), location.z - pos.getZ());
			if (step == null) return -1;
			top = step.height();
		} else {
			top = CellPartRules.surface(primary);
		}

		if (Math.abs(location.y - pos.getY() - top) > FACE) return -1;
		for (int i = 0; i < parts.size(); i++) {
			final Embed part = parts.get(i);
			if (i != target && CellPartRules.isResting(part) && Math.abs(part.offset().y - top) <= FACE) return i;
		}

		return -1;
	}

	private static boolean isInside(BlockPos pos, Direction face, Vec3 location) {
		final double local = face.getAxis().choose(location.x - pos.getX(), location.y - pos.getY(), location.z - pos.getZ());
		return local > EDGE && local < 1D - EDGE;
	}

	public static boolean land(Level level, BlockPos pos, BlockState layer) {
		if (!CellPartRules.isStackable(layer) || !level.getFluidState(pos).isEmpty()) return false;

		final BlockState primary = level.getBlockState(pos);
		final List<Embed> parts = get(level, pos);
		final Embed top = CellPartRules.top(primary, parts);
		final List<Embed> updated = new ArrayList<>(parts);
		boolean landed = false;
		for (int i = 0; i < parts.size() && !landed; i++) {
			final Embed part = parts.get(i);
			if (!CellPartRules.isLayer(part) && !part.equals(top)) continue;

			if (!part.state().is(layer.getBlock())) {
				if (CellPartRules.isLayer(part)) return false;
				continue;
			}

			final BlockState grown = CellPartRules.stack(part.state(), layer);
			if (grown == null
				|| !CellPartRules.withinCell(part.withState(grown))
				|| !CellPartRules.fits(level, pos, primary, without(parts, i), part.withState(grown))
			) {
				return false;
			}
			if (!CellSpace.roomFor(level, pos, part.withState(grown))) return false;

			updated.set(i, part.withState(grown));
			landed = true;
		}
		if (!landed) {
			final Embed part;
			if (parts.stream().noneMatch(CellPartRules::isLayer) && CellPartRules.canLayerInto(primary, layer) && layer.canSurvive(level, pos)) {
				part = new Embed(layer);
			} else if (CellPartRules.carries(top.state(), layer) && CellPartRules.canRestOn(top.state(), layer)) {
				part = Embed.raised(layer, top.offset().y + CellPartRules.surface(top.state()));
			} else {
				return false;
			}

			if (!CellPartRules.withinCell(part) || !CellPartRules.fits(level, pos, primary, parts, part) || !CellSpace.roomFor(level, pos, part)) return false;

			updated.add(part);
		}

		set(level, pos, List.copyOf(updated));
		return true;
	}

	private static @Nullable InteractionResult growPart(BlockPlaceContext context, BlockItem item, BlockPos pos, List<Embed> parts, int index) {
		final Level level = context.getLevel();
		final Embed part = parts.get(index);
		final BlockPlaceContext placing = new CellPlaceContext(context, pos, CellPartRules.isStackable(part.state()) ? Direction.UP : context.getClickedFace());
		final BlockState grown = withItemState(
			context,
			CellPartContext.call(level, pos, part, () -> part.state().canBeReplaced(placing) ? item.getBlock().getStateForPlacement(placing) : null)
		);
		if (grown == null || grown == part.state() || !grown.is(part.state().getBlock())) return null;

		final Embed changed = part.withState(grown);
		if (part.layer() && !CellPartRules.withinCell(level.getBlockState(pos), changed)) return null;
		if (!CellPartRules.carried(level.getBlockState(pos), parts, changed)) return null;
		if (!CellPartRules.fits(level, pos, level.getBlockState(pos), without(parts, index), changed) || !CellSpace.roomFor(level, pos, changed)) return null;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.set(index, changed);
		return finish(context, pos, changed, List.copyOf(updated), null);
	}

	private static @Nullable InteractionResult mixPart(BlockPlaceContext context, BlockItem item, BlockPos pos, BlockState primary, List<Embed> parts, int index) {
		if (context.isSecondaryUseActive() || MixedSlots.hostPart(primary, parts) != parts.get(index)) return null;

		final Embed part = parts.get(index);
		final BlockState placing = item.getBlock().defaultBlockState();
		final Optional<ResolvedEmbedRules.Mix> mix = EmbedRulesImpl.mix(part.state());
		final Optional<ResolvedEmbedRules.Mix> placingMix = EmbedRulesImpl.mix(placing);
		if (mix.isEmpty() || placingMix.isEmpty()) return null;

		if (part.state().is(placing.getBlock()) ? !MixedSlots.hasMarkers(parts) : !EmbedRulesImpl.mixes(part.state(), placing)) return null;

		final IntegerProperty count = mix.get().count();
		if (part.state().getValue(count) >= count.getPossibleValues().getLast()) return null;

		final Level level = context.getLevel();
		final Embed changed = part.withState(part.state().setValue(count, part.state().getValue(count) + 1));
		if (!CellPartRules.carried(primary, parts, changed)) return null;
		if (!CellPartRules.fits(level, pos, primary, without(parts, index), changed) || !CellSpace.roomFor(level, pos, changed)) return null;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.set(index, changed);
		updated.add(new Embed(MixedSlots.marker(placing, placingMix.get().count()), Vec3.ZERO, false));
		return finish(context, pos, changed, List.copyOf(updated), null);
	}

	private static @Nullable InteractionResult layerInto(BlockPlaceContext context, BlockItem item, BlockPos pos) {
		final Level level = context.getLevel();
		final BlockState primary = level.getBlockState(pos);
		final BlockState layer = withItemState(context, item.getBlock().getStateForPlacement(context));
		if (layer == null || !CellPartRules.canLayerInto(primary, layer)) return null;
		if (!level.getFluidState(pos).isEmpty() || !layer.canSurvive(level, pos)) return null;

		final List<Embed> parts = get(level, pos);
		for (int i = 0; i < parts.size(); i++) {
			if (CellPartRules.isLayer(parts.get(i)) && parts.get(i).state().is(layer.getBlock())) return growPart(context, item, pos, parts, i);
		}

		final Embed added = new Embed(layer);
		if (parts.stream().anyMatch(CellPartRules::isLayer) || !CellPartRules.fits(level, pos, primary, parts, added)) return null;
		if (!CellSpace.roomFor(level, pos, added)) return null;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.add(added);
		return finish(context, pos, added, List.copyOf(updated), null);
	}

	private static @Nullable InteractionResult restOnTop(BlockPlaceContext context, BlockItem item, BlockPos pos, BlockState primary, List<Embed> parts) {
		final Level level = context.getLevel();
		if (!level.getFluidState(pos).isEmpty()) return null;

		final Embed top = CellPartRules.top(primary, parts);
		if (!CellPartRules.hasTop(top.state())) return null;

		if (top.state().is(item.getBlock()) && top.state().hasProperty(BlockStateProperties.LAYERS)) return null;

		final BlockPlaceContext placing = new CellPlaceContext(context, pos);
		if (CellPartRules.canRestOn(top.state(), item.getBlock().defaultBlockState())) {
			final double height = top.offset().y + CellPartRules.surface(top.state());
			final BlockState placed = withItemState(
				context,
				CellPartContext.callProvisional(level, pos, Embed.raised(item.getBlock().defaultBlockState(), height), () -> item.getBlock().getStateForPlacement(placing))
			);
			if (placed == null || !CellPartRules.canRestOn(top.state(), placed) || !CellPartRules.carries(top.state(), placed)) return null;

			final Embed part = Embed.raised(placed, height);
			if ((CellPartRules.isStackable(placed) && !CellPartRules.withinCell(part)) || !CellPartRules.fits(level, pos, primary, parts, part)) return null;
			if (!CellSpace.roomFor(level, pos, part)) return null;

			final List<Embed> updated = new ArrayList<>(parts);
			updated.add(part);
			return finish(context, pos, part, List.copyOf(updated), null);
		}

		if (!CellPartRules.hasSurface(top.state())) return null;

		final BlockState placed = withItemState(context, item.getBlock().getStateForPlacement(placing));
		if (placed == null || !parts.isEmpty() || !CellPartRules.canLayerInto(placed, primary) || !placed.canSurvive(level, pos)) return null;

		return finish(context, pos, new Embed(placed), List.of(new Embed(primary)), placed);
	}

	private static @Nullable InteractionResult hangUnder(BlockPlaceContext context, BlockItem item, BlockPos pos, BlockState primary, List<Embed> parts) {
		final Level level = context.getLevel();
		if (!level.getFluidState(pos).isEmpty()) return null;

		final double depth = 1D - CellPartRules.underside(primary);
		final BlockPlaceContext placing = new CellPlaceContext(context, pos);
		final BlockState placed = withItemState(
			context,
			CellPartContext.callProvisional(level, pos, Embed.lowered(item.getBlock().defaultBlockState(), depth), () -> item.getBlock().getStateForPlacement(placing))
		);
		if (placed == null || !CellPartRules.canHangUnder(primary, placed)) return null;

		final Embed part = Embed.lowered(placed, depth);
		if (!CellPartContext.callProvisional(level, pos, part, () -> placed.canSurvive(level, pos))) return null;
		if (!CellPartRules.fits(level, pos, primary, parts, part) || !CellSpace.roomFor(level, pos, part)) return null;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.add(part);
		return finish(context, pos, part, List.copyOf(updated), null);
	}

	private static @Nullable InteractionResult coverStepsByHand(
		BlockPlaceContext context,
		BlockPos pos,
		BlockState primary,
		List<Embed> parts,
		BlockState layer,
		int target
	) {
		final Level level = context.getLevel();
		if (!level.getFluidState(pos).isEmpty() || !CellPartRules.canRestOn(primary, layer)) return null;

		final StepSurfaces.Step clicked;
		if (target < 0) {
			final Vec3 location = context.getClickLocation();
			final double height = location.y - pos.getY();
			final StepSurfaces.Step under = StepSurfaces.nearest(primary, location.x - pos.getX(), location.z - pos.getZ());
			if (under == null || height < under.height() - EDGE || height > 1D + EDGE) return null;

			clicked = StepSurfaces.nearestLayer(primary, location.x - pos.getX(), location.z - pos.getZ());
		} else {
			clicked = StepSurfaces.layerAt(primary, parts.get(target).offset().y);
		}

		if (StepSurfaces.coversTile(primary)) {
			if (clicked == null) return null;

			StepCover cover = coverSteps(level, pos, primary, parts, layer, SnowLayerBlock.MAX_HEIGHT, clicked);
			StepSurfaces.Step full = clicked;
			while (cover == null && stepTop(parts, full, layer) >= StepSurfaces.ceiling(primary, full.height()) - EDGE) {
				final StepSurfaces.Step next = StepSurfaces.layerAt(primary, StepSurfaces.ceiling(primary, full.height()));
				if (next == null) break;

				cover = coverSteps(level, pos, primary, parts, layer, SnowLayerBlock.MAX_HEIGHT, next);
				full = next;
			}

			if (cover == null) return null;
			return finish(context, pos, added(parts, cover.parts(), layer), cover.parts(), null, above(level, pos, layer, cover));
		}

		StepCover cover = coverSteps(level, pos, primary, parts, layer, SnowLayerBlock.MAX_HEIGHT, null);
		if (cover == null) return null;

		final Player player = context.getPlayer();
		final ItemStack stack = context.getItemInHand();
		int used = layersAdded(parts, cover, layer);
		if (used > 1 && !(player != null && player.hasInfiniteMaterials()) && stack.getCount() < used) {
			if (clicked == null) return null;

			cover = coverSteps(level, pos, primary, parts, layer, SnowLayerBlock.MAX_HEIGHT, clicked);
			if (cover == null) return null;

			used = layersAdded(parts, cover, layer);
		}

		final InteractionResult result = finish(context, pos, added(parts, cover.parts(), layer), cover.parts(), null, above(level, pos, layer, cover));
		if (result != null && result.consumesAction() && used > 1) stack.consume(used - 1, player);
		return result;
	}

	private static @Nullable Runnable above(Level level, BlockPos pos, BlockState layer, StepCover cover) {
		return cover.above() <= 0
			? null
			: () -> level.setBlock(pos.above(), layer.setValue(BlockStateProperties.LAYERS, cover.above()), Block.UPDATE_ALL);
	}

	private static int layersAdded(List<Embed> before, StepCover cover, BlockState layer) {
		return restingLayers(cover.parts(), layer) + cover.above() - restingLayers(before, layer);
	}

	private static int restingLayers(List<Embed> parts, BlockState layer) {
		int layers = 0;
		for (Embed part : parts) {
			if (CellPartRules.isRestingLayer(part) && part.state().is(layer.getBlock())) layers += part.state().getValue(BlockStateProperties.LAYERS);
		}
		return layers;
	}

	private static Embed added(List<Embed> before, List<Embed> after, BlockState fallback) {
		for (Embed part : after) if (!before.contains(part)) return part;
		return new Embed(fallback);
	}

	private static @Nullable InteractionResult restOnStep(BlockPlaceContext context, BlockItem item, BlockPos pos, BlockState primary, List<Embed> parts) {
		final Level level = context.getLevel();
		if (!level.getFluidState(pos).isEmpty()) return null;

		final Vec3 location = context.getClickLocation();
		final double height = location.y - pos.getY();
		final double x = location.x - pos.getX();
		final double z = location.z - pos.getZ();
		final StepSurfaces.Step under = StepSurfaces.nearest(primary, x, z);
		if (under == null || height < under.height() - EDGE || height > 1D + EDGE) return null;

		final StepSurfaces.Step step = CellPartRules.isStackable(item.getBlock().defaultBlockState()) ? StepSurfaces.nearestLayer(primary, x, z) : under;
		if (step == null) return null;
		if (!CellPartRules.canRestOn(primary, item.getBlock().defaultBlockState())) return null;

		final BlockPlaceContext placing = new CellPlaceContext(context, pos);
		final BlockState placed = withItemState(
			context,
			CellPartContext.callProvisional(level, pos, Embed.raised(item.getBlock().defaultBlockState(), step.height()), () -> item.getBlock().getStateForPlacement(placing))
		);
		if (placed == null || !CellPartRules.canRestOn(primary, placed)) return null;

		final Embed part = Embed.raised(placed, step.height());
		if (part.layer() && !CellPartRules.withinCell(primary, part)) return null;
		if (!part.layer() && !CellPartRules.carries(step, placed)) return null;
		if (!CellPartRules.fits(level, pos, primary, parts, part) || !CellSpace.roomFor(level, pos, part)) return null;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.add(part);
		return finish(context, pos, part, List.copyOf(updated), null);
	}

	public static boolean landAround(Level level, BlockPos pos, BlockState layer, int maxLayers) {
		if (!level.getFluidState(pos).isEmpty()) return false;

		final BlockState primary = level.getBlockState(pos);
		final List<Embed> parts = get(level, pos);
		for (int i = 0; i < parts.size(); i++) {
			final Embed part = parts.get(i);
			if (!CellPartRules.isLayer(part)) continue;
			if (!part.state().is(layer.getBlock())) return false;
			final BlockState grown = CellPartRules.stack(part.state(), layer);
			if (grown == null || grown.getValue(BlockStateProperties.LAYERS) > maxLayers) return false;

			final Embed bigger = part.withState(grown);
			if (!CellPartRules.withinCell(bigger) || !CellPartRules.fits(level, pos, primary, without(parts, i), bigger) || !CellSpace.roomFor(level, pos, bigger)) return false;

			final List<Embed> updated = new ArrayList<>(parts);
			updated.set(i, bigger);
			set(level, pos, List.copyOf(updated));
			return true;
		}

		if (!CellPartRules.canLayerInto(primary, layer) || !layer.canSurvive(level, pos)) return false;

		final Embed around = new Embed(layer);
		if (!CellPartRules.fits(level, pos, primary, parts, around) || !CellSpace.roomFor(level, pos, around)) return false;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.add(around);
		set(level, pos, List.copyOf(updated));
		return true;
	}

	public static boolean landOnSteps(Level level, BlockPos pos, BlockState layer, int maxLayers) {
		final BlockState primary = level.getBlockState(pos);
		if (!StepSurfaces.stepped(primary) || !level.getFluidState(pos).isEmpty() || !CellPartRules.canRestOn(primary, layer)) return false;

		final StepCover cover = coverSteps(level, pos, primary, get(level, pos), layer, maxLayers, null);
		if (cover == null) return false;
		applyCover(level, pos, layer, cover);
		return true;
	}

	/**
	 * @param only the one step to grow, or null to grow every step and bring lower steps up to the highest snow
	 */
	private static @Nullable StepCover coverSteps(
		Level level,
		BlockPos pos,
		BlockState primary,
		List<Embed> parts,
		BlockState layer,
		int maxLayers,
		@Nullable StepSurfaces.Step only
	) {
		final List<StepSurfaces.Step> steps = StepSurfaces.layers(primary);
		if (steps.isEmpty() || !layer.hasProperty(BlockStateProperties.LAYERS)) return null;

		final List<Embed> updated = new ArrayList<>(parts);
		final int[] before = new int[steps.size()];
		for (int i = 0; i < steps.size(); i++) before[i] = stepLayers(updated, steps.get(i), layer);
		final int limit = Math.min(maxLayers, SnowLayerBlock.MAX_HEIGHT);
		boolean changed = false;
		for (StepSurfaces.Step step : steps) {
			if (only == null || step == only) changed |= growStep(level, pos, primary, updated, step, layer, limit, Double.MAX_VALUE);
		}

		final boolean flattens = StepSurfaces.coversTile(primary);
		final double highestStep = steps.getLast().height();
		if (flattens && only == null) {
			double top = 0D;
			for (StepSurfaces.Step step : steps) top = Math.max(top, stepTop(updated, step, layer));
			for (int i = 0; i < steps.size(); i++) {
				final StepSurfaces.Step step = steps.get(i);
				if (step.height() < highestStep - EDGE && before[i] > 0 && stepTop(updated, step, layer) < top - EDGE) {
					changed |= growStep(level, pos, primary, updated, step, layer, limit, top);
				}
			}
		}
		if (!changed) return null;

		int above = 0;
		if (flattens && Math.abs(highestStep - 1D) <= EDGE && level.getBlockState(pos.above()).isAir()) {
			boolean flush = true;
			for (StepSurfaces.Step step : steps) {
				final double top = stepTop(updated, step, layer);
				if (step.height() < highestStep - EDGE && top < highestStep - EDGE) flush = false;
				above = Math.max(above, (int) Math.round((top - highestStep) * 8D));
			}
			if (flush && above > 0) {
				for (int i = updated.size() - 1; i >= 0; i--) {
					final Embed part = updated.get(i);
					if (!CellPartRules.isRestingLayer(part) || !part.state().is(layer.getBlock())) continue;

					final int flushLayers = (int) Math.round((highestStep - part.offset().y) * 8D);
					if (flushLayers <= 0) {
						updated.remove(i);
					} else {
						updated.set(i, part.withState(part.state().setValue(BlockStateProperties.LAYERS, flushLayers)));
					}
				}
			} else {
				above = 0;
			}
		}
		return new StepCover(List.copyOf(updated), Math.min(above, SnowLayerBlock.MAX_HEIGHT));
	}

	private static void applyCover(Level level, BlockPos pos, BlockState layer, StepCover cover) {
		set(level, pos, cover.parts());
		if (cover.above() > 0) level.setBlock(pos.above(), layer.setValue(BlockStateProperties.LAYERS, cover.above()), Block.UPDATE_ALL);
	}

	private static int stepIndex(List<Embed> parts, StepSurfaces.Step step) {
		for (int i = 0; i < parts.size(); i++) {
			if (CellPartRules.isResting(parts.get(i)) && Math.abs(parts.get(i).offset().y - step.height()) <= EDGE) return i;
		}
		return -1;
	}

	private static int stepLayers(List<Embed> parts, StepSurfaces.Step step, BlockState layer) {
		final int index = stepIndex(parts, step);
		if (index < 0) return 0;

		final BlockState state = parts.get(index).state();
		return state.is(layer.getBlock()) ? state.getValue(BlockStateProperties.LAYERS) : 0;
	}

	private static double stepTop(List<Embed> parts, StepSurfaces.Step step, BlockState layer) {
		return step.height() + stepLayers(parts, step, layer) / 8D;
	}

	private static boolean growStep(
		Level level,
		BlockPos pos,
		BlockState primary,
		List<Embed> parts,
		StepSurfaces.Step step,
		BlockState layer,
		int limit,
		double ceiling
	) {
		final int index = stepIndex(parts, step);
		final Embed existing = index < 0 ? null : parts.get(index);
		if (existing != null && !existing.state().is(layer.getBlock())) return false;

		final int layers = existing == null ? 0 : existing.state().getValue(BlockStateProperties.LAYERS);
		if (layers >= limit || step.height() + (layers + 1) / 8D > ceiling + EDGE) return false;

		final Embed grown = existing == null
			? Embed.raised(layer.setValue(BlockStateProperties.LAYERS, 1), step.height())
			: existing.withState(existing.state().setValue(BlockStateProperties.LAYERS, layers + 1));
		final List<Embed> others = index < 0 ? parts : without(parts, index);
		if (!CellPartRules.withinCell(primary, grown) || !CellPartRules.fits(level, pos, primary, others, grown) || !CellSpace.roomFor(level, pos, grown)) return false;

		if (index < 0) {
			parts.add(grown);
		} else {
			parts.set(index, grown);
		}

		return true;
	}

	/**
	 * @return a layer left at a height with no layer step, moved to the step that now holds that area; null when there is none
	 */
	private static @Nullable Embed rehomed(BlockState primary, Embed part) {
		final double height = part.offset().y;
		StepSurfaces.Step home = null;
		for (StepSurfaces.Step step : StepSurfaces.layers(primary)) {
			for (StepSurfaces.Footing footing : step.footings()) {
				if (Math.abs(footing.height() - height) <= EDGE) home = step;
			}
		}
		if (home == null) {
			for (StepSurfaces.Step step : StepSurfaces.layers(primary)) {
				if (step.height() < height - EDGE && step.height() >= height - 0.125D - EDGE && (home == null || step.height() > home.height())) home = step;
			}
		}

		return home == null ? null : part.withOffset(new Vec3(0D, home.height(), 0D));
	}

	private static List<Embed> without(List<Embed> parts, int index) {
		final List<Embed> others = new ArrayList<>(parts);
		others.remove(index);
		return others;
	}

	private static Block wallForm(BlockItem item) {
		return item instanceof StandingAndWallBlockItem wallItem ? ((StandingAndWallBlockItemAccessor) wallItem).frozenLib$getWallBlock() : item.getBlock();
	}

	private static @Nullable InteractionResult attach(BlockPlaceContext context, BlockItem item, BlockPos pos, BlockState host, Direction face) {
		final Level level = context.getLevel();
		if (!level.getFluidState(pos).isEmpty()) return null;

		final BlockState vanilla = withItemState(context, SupportView.view(level, pos, () -> ((BlockItemAccessor) item).frozenLib$getPlacementState(context)));
		if (vanilla == null || !vanilla.hasProperty(BlockStateProperties.HORIZONTAL_FACING) || vanilla.getValue(BlockStateProperties.HORIZONTAL_FACING) != face) return null;

		final BlockState wall = CellPartRules.dry(vanilla);

		final Vec3 location = context.getClickLocation();
		final double clicked = face.getAxis().choose(location.x - pos.getX(), location.y - pos.getY(), location.z - pos.getZ());
		final double contact = face(host.getShape(level, pos), face.getAxis(), clicked);
		final double back = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0D : 1D;
		final Vec3 offset = Vec3.ZERO.with(face.getAxis(), contact - back);
		final Embed part = new Embed(wall, offset);
		if (!CellPartRules.canAttachOn(host, part.state())) return null;

		final List<Embed> parts = get(level, pos);
		if (!CellPartRules.fits(level, pos, host, parts, part) || !CellSpace.roomFor(level, pos, part)) return null;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.add(part);
		return finish(context, pos, part, List.copyOf(updated), null);
	}

	private static double face(VoxelShape host, Direction.Axis axis, double clicked) {
		double closest = clicked;
		double distance = Double.MAX_VALUE;
		for (double coordinate : host.getCoords(axis)) {
			if (Math.abs(coordinate - clicked) < distance) {
				distance = Math.abs(coordinate - clicked);
				closest = coordinate;
			}
		}
		return closest;
	}

	private static @Nullable InteractionResult share(BlockPlaceContext context, BlockItem item, BlockPos pos) {
		final Level level = context.getLevel();
		final BlockState primary = level.getBlockState(pos);
		if (!CellPartRules.isHost(primary) || !level.getFluidState(pos).isEmpty()) return null;

		final BlockState placed = withItemState(context, ((BlockItemAccessor) item).frozenLib$getPlacementState(context));
		if (placed == null) return null;

		final List<Embed> parts = get(level, pos);
		Embed part = new Embed(CellPartRules.dry(placed));
		if (!CellPartRules.canShareIn(primary, part.state()) || !CellPartRules.fits(level, pos, primary, parts, part)) {
			final BlockState other = CellPartRules.otherHalf(part.state());
			if (other == null) return null;
			part = part.withState(other);
			if (!CellPartRules.canShareIn(primary, part.state()) || !CellPartRules.fits(level, pos, primary, parts, part)) return null;
		}
		if (!part.state().canSurvive(level, pos)) return null;
		if (!CellSpace.roomFor(level, pos, part)) return null;

		final List<Embed> updated = new ArrayList<>(parts);
		updated.add(part);
		return finish(context, pos, part, List.copyOf(updated), null);
	}

	private static @Nullable BlockState withItemState(BlockPlaceContext context, @Nullable BlockState state) {
		if (state == null) return null;
		final BlockItemStateProperties properties = context.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
		return properties.isEmpty() ? state : properties.apply(state);
	}

	private static @Nullable InteractionResult finish(BlockPlaceContext context, BlockPos pos, Embed placed, List<Embed> parts, @Nullable BlockState primary) {
		return finish(context, pos, placed, parts, primary, null);
	}

	private static @Nullable InteractionResult finish(
		BlockPlaceContext context,
		BlockPos pos,
		Embed placed,
		List<Embed> parts,
		@Nullable BlockState primary,
		@Nullable Runnable after
	) {
		final Level level = context.getLevel();
		final Player player = context.getPlayer();
		if (!unobstructed(level, pos, parts, primary, CollisionContext.placementContext(player))) return null;

		return EmbedPlaceEvent.place(level, pos, player, context.getClickedFace(), () -> {
			final InteractionResult result = placeInto(context, pos, placed, parts, primary);
			if (after != null) after.run();
			return result;
		});
	}

	private static InteractionResult placeInto(BlockPlaceContext context, BlockPos pos, Embed placed, List<Embed> parts, @Nullable BlockState primary) {
		final Level level = context.getLevel();
		final Player player = context.getPlayer();
		final ItemStack stack = context.getItemInHand();
		set(level, pos, parts);
		final BlockState state;
		if (primary != null) {
			state = placePrimary(context, pos, primary);
		} else {
			state = placed.state();
			CellPartContext.run(level, pos, placed, () -> {
				if (state.hasBlockEntity() && stack.getItem() instanceof BlockItem) {
					BlockItem.updateCustomBlockEntityTag(level, player, pos, stack);
					BlockItemAccessor.frozenLib$updateBlockEntityComponents(level, pos, stack);
				}
				placedBy(level, pos, state, player, stack);
			});
		}

		final BlockSoundSet sound = state.getSounds(level);
		final Holder<SoundEvent> placeSound = stack.getItem() instanceof BlockItem item ? ((BlockItemAccessor) item).frozenLib$getPlaceSound(sound) : sound.placeSound().orElse(null);
		if (placeSound != null) level.playSound(player, pos, placeSound, SoundSource.BLOCKS, (sound.volume() + 1F) / 2F, sound.pitch() * 0.8F);
		if (!level.isClientSide()) level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player, state));
		stack.consume(1, player);
		return InteractionResult.SUCCESS;
	}

	/**
	 * Places the tile's new block the way {@link BlockItem#place} does once it has the state.
	 *
	 * @return the block now in the tile
	 */
	private static BlockState placePrimary(BlockPlaceContext context, BlockPos pos, BlockState primary) {
		final Level level = context.getLevel();
		final Player player = context.getPlayer();
		final ItemStack stack = context.getItemInHand();
		if (!(stack.getItem() instanceof BlockItem item)) {
			level.setBlock(pos, primary, Block.UPDATE_ALL_IMMEDIATE);
			placedBy(level, pos, primary, player, stack);
			return level.getBlockState(pos);
		}

		final BlockItemAccessor invoker = (BlockItemAccessor) item;
		invoker.frozenLib$placeBlock(pos.equals(context.getClickedPos()) ? context : new CellPlaceContext(context, pos), primary);
		final BlockState placed = level.getBlockState(pos);
		if (!placed.is(primary.getBlock())) return placed;

		final BlockState state = BlockItemAccessor.frozenLib$updateBlockStateFromTag(pos, level, stack, placed);
		BlockItem.updateCustomBlockEntityTag(level, player, pos, stack);
		BlockItemAccessor.frozenLib$updateBlockEntityComponents(level, pos, stack);
		placedBy(level, pos, state, player, stack);
		return state;
	}

	private static boolean unobstructed(Level level, BlockPos pos, List<Embed> parts, @Nullable BlockState primary, CollisionContext context) {
		final BlockState current = level.getBlockState(pos);
		if (primary != null && primary != current && !level.isUnobstructed(primary, pos, context)) return false;

		final List<Embed> before = get(level, pos);
		for (Embed part : parts) {
			if (before.contains(part) || CellPartRules.isMixMarker(part) || part.state() == current && part.offset().equals(Vec3.ZERO)) continue;

			final VoxelShape shape = part.collisionShape(level, pos, context);
			if (!shape.isEmpty() && !level.isUnobstructed(null, shape.move(pos))) return false;
		}

		return true;
	}

	private static void placedBy(Level level, BlockPos pos, BlockState state, @Nullable Player player, ItemStack stack) {
		state.getBlock().setPlacedBy(level, pos, state, player, stack);
		if (player instanceof ServerPlayer serverPlayer) CriteriaTriggers.PLACED_BLOCK.trigger(serverPlayer, pos, stack);
	}

	public static Promotion promotion(Level level, BlockPos pos, List<Embed> parts) {
		int promoted = -1;
		int order = -1;
		for (int i = 0; i < parts.size(); i++) {
			final int promotion = CellPartRules.promotion(parts.get(i));
			if (promotion > order && parts.get(i).state().canSurvive(level, pos)) {
				promoted = i;
				order = promotion;
			}
		}
		final BlockState primary = promoted >= 0 ? parts.get(promoted).state() : anyFloating(level, pos, parts) ? EmptyTile.state() : null;
		if (primary == null) return new Promotion(null, null, List.of(), parts);

		final List<Embed> dropped = new ArrayList<>();
		final List<Embed> kept = settle(level, pos, primary, promoted >= 0 ? without(parts, promoted) : parts, level.getFluidState(pos), dropped, false);
		if (kept.isEmpty() && EmptyTile.is(primary)) return new Promotion(null, null, List.of(), parts);
		return new Promotion(primary, promoted >= 0 ? parts.get(promoted) : null, kept, List.copyOf(dropped));
	}

	private static boolean anyFloating(Level level, BlockPos pos, List<Embed> parts) {
		for (Embed part : parts) {
			if (floats(level, pos, part)) return true;
		}
		return false;
	}

	private static boolean floats(Level level, BlockPos pos, Embed part) {
		return !part.offset().equals(Vec3.ZERO) && !part.layer() && standsAlone(level, pos, part.state());
	}

	/**
	 * @return whether the block keeps its place when its support goes, per its family's {@code when_unsupported} or else vanilla
	 */
	public static boolean standsAlone(Level level, BlockPos pos, BlockState state) {
		final Optional<Boolean> keeps = EmbedRulesImpl.keepsWhenUnsupported(state);
		return keeps.isPresent() ? keeps.get() : SupportView.alone(level, pos, () -> state.canSurvive(level, pos));
	}

	public static BlockState promote(Level level, LevelChunk chunk, BlockPos pos, BlockState state) {
		final List<Embed> parts = get(chunk, pos);
		if (parts.isEmpty()) return state;

		final Promotion promotion = EmptyTile.is(chunk.getBlockState(pos)) ? new Promotion(null, null, List.of(), parts) : promotion(level, pos, parts);
		for (Embed part : promotion.dropped()) destroy(level, pos, part);
		if (promotion.promoted() != null) EmbedBlockEntities.promoting(level, pos, promotion.promoted());
		set(level, pos, promotion.kept(), false);
		return promotion.primary() == null ? state : promotion.primary();
	}

	/**
	 * @return the empty tile when removing the block leaves free-standing parts, otherwise {@code state}
	 */
	public static BlockState clearedTo(Level level, LevelChunk chunk, BlockPos pos, BlockState state) {
		if (EmptyTile.is(chunk.getBlockState(pos))) return state;

		final List<Embed> parts = get(chunk, pos);
		if (parts.isEmpty() || !anyFloating(level, pos, parts)) return state;
		return settle(level, pos, EmptyTile.state(), parts, level.getFluidState(pos), new ArrayList<>(), false).isEmpty() ? state : EmptyTile.state();
	}

	public static void validate(Level level, BlockPos pos, BlockState primary, boolean drops) {
		validate(level, pos, primary, get(level, pos), drops);
	}

	public static void validate(Level level, BlockPos pos, BlockState primary, List<Embed> parts, boolean drops) {
		if (parts.isEmpty()) return;

		final List<Embed> lost = new ArrayList<>();
		final List<Embed> kept = settle(level, pos, primary, parts, level.getFluidState(pos), lost, true);
		if (kept.equals(parts)) return;

		if (drops) {
			for (Embed part : lost) destroy(level, pos, part);
		}
		set(level, pos, kept, false);
	}

	private static List<Embed> settle(Level level, BlockPos pos, BlockState primary, List<Embed> parts, FluidState fluid, List<Embed> lost, boolean follow) {
		if (primary.isAir()) {
			// FIXME: what on earth is the point of this,,
			for (Embed part : parts) if (!CellPartRules.isMixMarker(part)) lost.add(part);
			for (Embed part : parts) if (CellPartRules.isMixMarker(part)) lost.add(part);
			return List.of();
		}

		final Embed[] settled = new Embed[parts.size()];
		final List<Integer> resting = new ArrayList<>();
		final List<Integer> markers = new ArrayList<>();
		for (int i = 0; i < parts.size(); i++) {
			final Embed part = parts.get(i);
			if (CellPartRules.isMixMarker(part)) {
				markers.add(i);
				continue;
			} else if (CellPartRules.isResting(part)) {
				resting.add(i);
				continue;
			}

			settled[i] = keep(level, pos, primary, part, fluid);
			if (settled[i] == null) lost.add(part);
		}

		if (StepSurfaces.stepped(primary)) {
			for (int index : resting) {
				final Embed original = parts.get(index);
				Embed part = original;
				if (part.layer() && StepSurfaces.layerAt(primary, part.offset().y) == null) {
					final Embed rehomed = rehomed(primary, part);
					if (rehomed != null && CellPartRules.fits(level, pos, primary, without(parts, index), rehomed) && CellSpace.roomFor(level, pos, rehomed)) part = rehomed;
				}
				part = CellPartRules.withinOpenTop(primary, part);

				final boolean wet = !fluid.isEmpty() && CellPartRules.enter(level, pos, part, fluid) != EmbedTypes.PartResponse.KEEP;
				final boolean floats = floats(level, pos, part);
				if (wet || floats && !besideBlock(level, pos, primary, part) || !floats && !CellPartRules.carried(primary, parts, part) || part.layer() && !CellPartRules.withinCell(primary, part)) {
					lost.add(original);
				} else {
					settled[index] = part;
				}
			}

			resting.clear();
		}

		resting.sort(Comparator.comparingDouble(index -> parts.get(index).offset().y));
		Embed support = new Embed(primary);
		for (int index : resting) {
			final Embed part = parts.get(index);
			final boolean wet = !fluid.isEmpty() && CellPartRules.enter(level, pos, part, fluid) != EmbedTypes.PartResponse.KEEP;
			if (!wet && floats(level, pos, part)) {
				if (besideBlock(level, pos, primary, part)) {
					settled[index] = part;
					support = part;
				} else {
					lost.add(part);
					support = null;
				}
				continue;
			}

			if (support == null || wet || !CellPartRules.carries(support.state(), part.state())) {
				lost.add(part);
				support = null;
				continue;
			}

			final double height = support.offset().y + CellPartRules.surface(support.state());
			if (!follow && Math.abs(height - part.offset().y) > EDGE && !(part.state().getBlock() instanceof FallingBlock)) {
				lost.add(part);
				support = null;
				continue;
			}

			final Embed moved = part.withOffset(new Vec3(0D, height, 0D));
			if (part.layer() && !CellPartRules.withinCell(moved) || !moved.equals(part) && !CellSpace.roomFor(level, pos, moved)) {
				lost.add(part);
				support = null;
				continue;
			}

			settled[index] = moved;
			support = moved;
		}

		final BlockState host = mixHost(primary, settled);
		for (int index : markers) {
			final Embed marker = parts.get(index);
			if (host != null && EmbedRulesImpl.holdsMarker(host, marker.state())) {
				settled[index] = marker;
			} else {
				lost.add(marker);
			}
		}

		final List<Embed> kept = new ArrayList<>(parts.size());
		for (Embed part : settled) {
			if (part != null) kept.add(part);
		}
		return List.copyOf(kept);
	}

	private static @Nullable BlockState mixHost(BlockState primary, Embed[] settled) {
		if (EmbedRulesImpl.mix(primary).isPresent()) return primary;

		for (Embed part : settled) {
			if (part != null && !CellPartRules.isMixMarker(part) && EmbedRulesImpl.mix(part.state()).isPresent()) return part.state();
		}

		return null;
	}

	private static boolean besideBlock(Level level, BlockPos pos, BlockState primary, Embed part) {
		return CellPartRules.fits(level, pos, CellPartRules.dry(primary), List.of(), part);
	}

	private static @Nullable Embed keep(Level level, BlockPos pos, BlockState primary, Embed part, FluidState fluid) {
		if (!fluid.isEmpty() && CellPartRules.enter(level, pos, part, fluid) != EmbedTypes.PartResponse.KEEP) return null;

		if (floats(level, pos, part)) return besideBlock(level, pos, primary, part) ? part : null;
		if (CellPartRules.isLayer(part)) return CellPartRules.layerFits(primary, part.state()) ? part : null;
		if (CellPartRules.isAttached(part)) {
			if (!EmbedRulesImpl.holdsContent(primary) || !CellPartRules.isPost(primary)) return null;
			return CellPartRules.clashes(level, pos, primary, part) ? null : part;
		}

		if (CellPartRules.isHanging(part)) return CellPartRules.hangsUnder(primary, part) ? part : null;

		final BlockState host = CellPartRules.dry(primary);
		return EmbedRulesImpl.holdsContent(host) && CellPartRules.fits(level, pos, host, List.of(), part) ? part : null;
	}

	public static boolean refusesFluid(BlockGetter level, BlockPos pos, BlockState primary, FluidState fluid) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return false;
		if (fillsCell(level, pos, primary)) return true;

		for (Embed part : get(level, pos)) {
			if (CellPartRules.enter(level, pos, part, fluid) == EmbedTypes.PartResponse.BLOCK) return true;
		}

		return false;
	}

	public static void wash(Level level, BlockPos pos, FluidState fluid) {
		final List<Embed> parts = get(level, pos);
		if (parts.isEmpty()) return;

		final List<Embed> kept = new ArrayList<>(parts.size());
		for (Embed part : parts) {
			switch (CellPartRules.enter(level, pos, part, fluid)) {
				case KEEP, BLOCK -> kept.add(part);
				case DESTROY -> washOut(level, pos, part, fluid);
			}
		}
		if (kept.size() != parts.size()) set(level, pos, List.copyOf(kept));
	}

	private static void washOut(Level level, BlockPos pos, Embed part, FluidState fluid) {
		if (fluid.getType() instanceof FlowingFluid flowing) {
			CellPartContext.run(level, pos, part, () -> ((FlowingFluidAccessor) flowing).frozenLib$beforeDestroyingBlock(level, pos, part.state()));
		}
		destroy(level, pos, part);
		level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(part.state()));
	}

	public static boolean blocksLink(BlockGetter level, BlockPos pos, Direction side) {
		for (Embed part : get(level, pos)) {
			if (!CellPartRules.isAttached(part) || !part.state().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) continue;
			if (part.state().getValue(BlockStateProperties.HORIZONTAL_FACING) == side && CellPartRules.hostChange(part) == EmbedTypes.PartResponse.BLOCK) return true;
		}
		return false;
	}

	public static BlockState refuseLinks(BlockGetter level, BlockPos pos, BlockState state) {
		BlockState refused = state;
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			refused = refuseLink(level, refused, direction, pos.relative(direction), level.getBlockState(pos.relative(direction)));
		}
		return refused;
	}

	private static BlockState refuseLink(BlockGetter level, BlockState state, Direction direction, BlockPos neighborPos, BlockState neighbor) {
		if (!EmbedRulesImpl.mayHoldContent(neighbor) || !CellPartRules.connects(state, direction) || !blocksLink(level, neighborPos, direction.getOpposite())) return state;
		final BlockState disconnected = CellPartRules.disconnect(state, direction);
		return disconnected == null ? state : disconnected;
	}

	public static BlockState updateShapes(
		LevelReader reader,
		ScheduledTickAccess ticks,
		BlockPos pos,
		BlockState primary,
		BlockState updated,
		Direction direction,
		BlockPos neighborPos,
		BlockState neighborState,
		RandomSource random,
		@Nullable LevelChunkSection section
	) {
		if (updating || !(reader instanceof ServerLevel level)) return updated;

		BlockState result = refuseLink(level, updated, direction, neighborPos, neighborState);
		if (section == null || !EmbedRulesImpl.mayHoldContent(primary)) return result;

		final List<Embed> parts = CellPartStorage.of(section).frozenLib$getParts(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		if (parts.isEmpty()) return result;

		final boolean hostChanged = result != primary && !result.isAir();
		final List<Embed> kept = new ArrayList<>(parts.size());
		updating = true;
		try {
			for (Embed part : parts) {
				Embed candidate = part;
				if (!CellPartRules.isAttached(part)
					&& !(CellPartRules.isResting(part)
					&& direction == Direction.DOWN)
					&& !(CellPartRules.isHanging(part)
					&& direction == Direction.UP)
				) {
					final BlockState state = CellPartContext.call(
						level,
						pos,
						part,
						() -> part.state().updateShape(level, ticks, pos, direction, neighborPos, neighborState, random)
					);
					if (state.isAir()) {
						destroy(level, pos, part);
						continue;
					}

					if (state != part.state()) candidate = part.withState(state);
				}

				if (!CellSpace.clearToward(level, pos, candidate, direction)) {
					destroy(level, pos, candidate);
					continue;
				}

				if (CellSpace.reaches(CellSpace.body(level, pos, candidate), direction)) {
					final FluidState reached = level.getFluidState(neighborPos);
					if (!reached.isEmpty() && CellPartRules.enter(level, pos, candidate, reached) == EmbedTypes.PartResponse.DESTROY) {
						washOut(level, pos, candidate, reached);
						continue;
					}
				}

				final boolean clashes = CellPartRules.isAttached(candidate)
					? hostChanged && CellPartRules.clashes(level, pos, result, candidate)
					: (hostChanged || candidate != part) && !CellPartRules.isResting(candidate) && !CellPartRules.fits(level, pos, result, kept, candidate);
				if (!clashes) {
					kept.add(candidate);
					continue;
				}

				final BlockState disconnected = CellPartRules.hostChange(candidate) == EmbedTypes.PartResponse.BLOCK ? CellPartRules.disconnect(result, direction) : null;
				if (disconnected != null && hostChanged && !CellPartRules.clashes(level, pos, disconnected, candidate)) {
					result = disconnected;
					kept.add(candidate);
				} else {
					destroy(level, pos, candidate);
				}
			}
		} finally {
			updating = false;
		}

		if (!kept.equals(parts)) set(level, pos, List.copyOf(kept));
		return result;
	}

	public static boolean remove(Level level, BlockPos pos, Embed part) {
		final List<Embed> remaining = new ArrayList<>(get(level, pos));
		if (!remaining.remove(part)) return false;

		final List<Embed> fallen = breaking(level, pos, restingOn(primary(level, pos), remaining, part));
		remaining.removeAll(fallen);
		if (!set(level, pos, List.copyOf(remaining))) return false;

		if (!level.isClientSide()) {
			validate(level, pos, primary(level, pos), true);
			for (Embed lost : fallen) destroy(level, pos, lost);
		}

		return true;
	}

	private static List<Embed> breaking(Level level, BlockPos pos, List<Embed> resting) {
		if (resting.isEmpty()) return resting;

		final List<Embed> breaking = new ArrayList<>(resting.size());
		for (Embed part : resting) {
			if (!standsAlone(level, pos, part.state())) breaking.add(part);
		}

		return breaking;
	}

	private static List<Embed> restingOn(BlockState primary, List<Embed> parts, Embed support) {
		if (!CellPartRules.isResting(support) && !CellPartRules.isLayer(support)) return List.of();

		final boolean stepped = StepSurfaces.stepped(primary);
		final List<Embed> fallen = new ArrayList<>();
		for (Embed part : parts) {
			if (!CellPartRules.isResting(part) || part.offset().y <= support.offset().y || part.state().getBlock() instanceof FallingBlock) continue;
			if (stepped && StepSurfaces.at(primary, part.offset().y) != null) continue;

			fallen.add(part);
		}

		return fallen;
	}

	public static void destroy(Level level, BlockPos pos, BlockState state) {
		CellPartContext.suspend(() -> level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, pos, Block.getId(state)));
		drop(level, pos, state);
	}

	public static boolean joinsMix(Level level, BlockPos pos, BlockState host, BlockPlaceContext context) {
		if (context.isSecondaryUseActive() || !(context.getItemInHand().getItem() instanceof BlockItem item)) return false;

		final BlockState placing = item.getBlock().defaultBlockState();
		if (EmbedRulesImpl.mix(placing).isEmpty()) return false;

		final List<Embed> parts = get(level, pos);
		if (host.is(placing.getBlock()) ? !MixedSlots.hasMarkers(parts) : !EmbedRulesImpl.mixes(host, placing)) return false;

		final IntegerProperty count = EmbedRulesImpl.mix(host).orElseThrow().count();
		if (host.getValue(count) >= count.getPossibleValues().getLast()) return false;
		for (Embed part : parts) if (!CellPartRules.isMixMarker(part)) return false;

		return true;
	}

	private static @Nullable InteractionResult mix(BlockItem item, BlockPlaceContext context) {
		final Level level = context.getLevel();
		final BlockPos pos = context.getClickedPos();
		final BlockState host = level.getBlockState(pos);
		if (!joinsMix(level, pos, host, context)) return context.replacingClickedOnBlock() ? null : joinBeside(item, context, pos, host);

		final IntegerProperty count = EmbedRulesImpl.mix(host).orElseThrow().count();
		final BlockState placing = item.getBlock().defaultBlockState();
		final BlockState marker = MixedSlots.marker(placing, EmbedRulesImpl.mix(placing).orElseThrow().count());
		final List<Embed> updated = new ArrayList<>(get(level, pos));
		final Embed added = new Embed(marker, Vec3.ZERO, false);
		updated.add(added);
		return finish(context, pos, added, List.copyOf(updated), host.setValue(count, host.getValue(count) + 1));
	}

	private static @Nullable InteractionResult joinBeside(BlockItem item, BlockPlaceContext context, BlockPos pos, BlockState primary) {
		if (!EmbedRulesImpl.mayHoldContent(primary)) return null;
		final List<Embed> parts = get(context.getLevel(), pos);
		final Embed host = parts.isEmpty() ? null : MixedSlots.hostPart(primary, parts);
		if (host == null) return null;

		final int index = parts.indexOf(host);
		final InteractionResult mixed = mixPart(context, item, pos, primary, parts, index);
		if (mixed != null || !host.state().is(item.getBlock())) return mixed;

		return growPart(context, item, pos, parts, index);
	}

	public static BlockState mixedDropState(BlockState state, LootParams.Builder params) {
		final Optional<ResolvedEmbedRules.Mix> mix = EmbedRulesImpl.mix(state);
		final Vec3 origin = params.getOptionalParameter(LootContextParams.ORIGIN);
		if (mix.isEmpty() || origin == null || DROPPING_MARKER.get()[0]) return state;

		final ServerLevel level = params.getLevel();
		final BlockPos pos = BlockPos.containing(origin);
		final int markers = holdsMix(level, pos, state) ? Math.max(MixedSlots.markers(get(level, pos)), takeMixedDrops(level, pos)) : takeMixedDrops(level, pos);
		if (markers <= 0) return state;

		final IntegerProperty count = mix.get().count();
		return state.setValue(count, Math.max(count.getPossibleValues().getFirst(), state.getValue(count) - markers));
	}

	private static boolean holdsMix(Level level, BlockPos pos, BlockState state) {
		final BlockState primary = level.getBlockState(pos);
		if (primary == state) return true;

		final Embed host = MixedSlots.hostPart(primary, get(level, pos));
		return host != null && host.state() == state;
	}

	private static int takeMixedDrops(ServerLevel level, BlockPos pos) {
		if (MIXED_DROPS.isEmpty()) return 0;
		final MixedDrops pending = MIXED_DROPS.remove(pos.asLong());
		return pending != null && pending.dimension() == level.dimension() && pending.time() == level.getGameTime() ? pending.markers() : 0;
	}

	private static void addMixedDrop(Level level, BlockPos pos) {
		if (!(level instanceof ServerLevel serverLevel)) return;

		final long time = serverLevel.getGameTime();
		if (!MIXED_DROPS.isEmpty()) MIXED_DROPS.values().removeIf(pending -> pending.time() != time);
		MIXED_DROPS.compute(pos.asLong(), (key, pending) -> pending == null || pending.dimension() != serverLevel.dimension()
			? new MixedDrops(serverLevel.dimension(), time, 1)
			: new MixedDrops(pending.dimension(), time, pending.markers() + 1));
	}

	public static void destroy(Level level, BlockPos pos, Embed part) {
		if (CellPartRules.isMixMarker(part)) {
			if (UNDROPPED_MARKERS.get().holds(level, pos)) {
				showDestroyed(level, pos, part);
				return;
			}

			addMixedDrop(level, pos);
			final boolean[] dropping = DROPPING_MARKER.get();
			dropping[0] = true;
			try {
				destroyPart(level, pos, part);
			} finally {
				dropping[0] = false;
			}
			return;
		}
		destroyPart(level, pos, part);
	}

	private static void destroyPart(Level level, BlockPos pos, Embed part) {
		showDestroyed(level, pos, part);
		drop(level, pos, part);
	}

	private static void showDestroyed(Level level, BlockPos pos, Embed part) {
		if (level instanceof ServerLevel serverLevel) {
			CellPartEventPacket.broadcast(serverLevel, null, LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, pos, Block.getId(part.state()), part);
		} else {
			CellPartContext.suspend(() -> level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, pos, Block.getId(part.state())));
		}
	}

	private static void drop(Level level, BlockPos pos, BlockState state) {
		if (level instanceof ServerLevel serverLevel) Block.dropResources(state, serverLevel, pos);
	}

	private static void drop(Level level, BlockPos pos, Embed part) {
		if (level instanceof ServerLevel serverLevel) Block.dropResources(part.state(), serverLevel, pos, EmbedBlockEntities.forDrops(level, pos, part));
	}

	private static final class Footing {
		private final double minX;
		private final double maxX;
		private final double minZ;
		private final double maxZ;
		private final double feet;
		private final double height;
		private final double centerX;
		private final double centerZ;
		@Nullable private BlockState state;
		private boolean spans;
		private double top = Double.NEGATIVE_INFINITY;
		private double distance = Double.MAX_VALUE;

		private Footing(BlockPos pos, Entity entity, double depth) {
			final AABB box = entity.getBoundingBox();
			this.minX = box.minX - pos.getX() + FOOTPRINT_INSET;
			this.maxX = box.maxX - pos.getX() - FOOTPRINT_INSET;
			this.minZ = box.minZ - pos.getZ() + FOOTPRINT_INSET;
			this.maxZ = box.maxZ - pos.getZ() - FOOTPRINT_INSET;
			this.feet = entity.getY() - pos.getY();
			this.height = this.feet - depth;
			this.centerX = entity.getX() - pos.getX();
			this.centerZ = entity.getZ() - pos.getZ();
		}

		private boolean under(AABB box) {
			return box.maxX > this.minX && box.minX < this.maxX && box.maxZ > this.minZ && box.minZ < this.maxZ && box.minY <= this.feet + TIE;
		}

		private void consider(BlockState member, VoxelShape shape, boolean winsTies) {
			for (AABB box : shape.toAabbs()) {
				if (!this.under(box) || box.maxY > this.feet + FEET_SLACK || box.minY > this.height) continue;

				final boolean spans = box.maxY >= this.height;
				final double dx = Math.max(0D, Math.max(box.minX - this.centerX, this.centerX - box.maxX));
				final double dz = Math.max(0D, Math.max(box.minZ - this.centerZ, this.centerZ - box.maxZ));
				final double distance = dx * dx + dz * dz;
				if (!this.beats(spans, box.maxY, distance, winsTies)) continue;

				this.state = member;
				this.spans = spans;
				this.top = box.maxY;
				this.distance = distance;
			}
		}

		private boolean beats(boolean spans, double top, double distance, boolean winsTies) {
			if (this.state == null) return true;
			if (spans != this.spans) return spans;
			if (Math.abs(top - this.top) > TIE) return top > this.top;
			if (Math.abs(distance - this.distance) > TIE) return distance < this.distance;
			return winsTies;
		}
	}

	private static final class UndroppedMarkers {
		@Nullable private Level level;
		private long pos;

		private boolean holds(Level level, BlockPos pos) {
			return this.level == level && this.pos == pos.asLong();
		}
	}

	private record StepCover(List<Embed> parts, int above) {}

	private record MixedDrops(ResourceKey<Level> dimension, long time, int markers) {}

	public record Promotion(@Nullable BlockState primary, @Nullable Embed promoted, List<Embed> kept, List<Embed> dropped) {}

	public record Contents(List<Embed> parts, @Nullable EncasedTile encased) {
		public boolean isEmpty() {
			return this.parts.isEmpty() && this.encased == null;
		}
	}

	@FunctionalInterface
	public interface PartShape {
		VoxelShape get(Embed part);
	}

	private static final class BeyondPlaceContext extends BlockPlaceContext {
		private BeyondPlaceContext(BlockPlaceContext context, BlockPos pos) {
			super(
				context.getLevel(),
				context.getPlayer(),
				context.getHand(),
				context.getItemInHand(),
				new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, false)
			);
			this.replaceClicked = true;
		}
	}

	private static final class CellPlaceContext extends BlockPlaceContext {
		private CellPlaceContext(BlockPlaceContext context, BlockPos pos) {
			this(context, pos, context.getClickedFace());
		}

		private CellPlaceContext(BlockPlaceContext context, BlockPos pos, Direction face) {
			super(
				context.getLevel(),
				context.getPlayer(),
				context.getHand(),
				context.getItemInHand(),
				new BlockHitResult(context.getClickLocation(), face, pos, false)
			);
			this.replaceClicked = true;
		}
	}
}
