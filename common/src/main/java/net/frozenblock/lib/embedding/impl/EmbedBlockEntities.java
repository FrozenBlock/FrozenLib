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

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.event.EmbedBlockEntityEvent;
import net.frozenblock.lib.embedding.impl.network.EmbedBlockEntityPacket;
import net.frozenblock.lib.event.api.events.LifecycleEvents;
import net.frozenblock.lib.event.api.events.TickEvents;
import net.frozenblock.lib.network.api.NetworkingHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.storage.TagValueInput;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Block entities of embeds, which each chunk keeps beside its own.
 */
@ApiStatus.Internal
@UtilityClass
public final class EmbedBlockEntities {
	private static final String ID = "id";
	private static final int REMEMBERED = 64;
	private static final EmbedThreadLocal<List<Removed>> REMOVED = EmbedThreadLocal.withInitial(ArrayList::new);
	private static final EmbedThreadLocal<List<BlockEntity>> KEPT = EmbedThreadLocal.withInitial(ArrayList::new);
	private static final Map<ServerLevel, Map<Long, BlockPos>> DIRTY = new ConcurrentHashMap<>();
	private static final Map<Long, List<EmbedBlockEntityPacket.Entry>> UNMATCHED = new ConcurrentHashMap<>();
	private static final EmbedThreadLocal<Promoted> PROMOTED = EmbedThreadLocal.create();

	public static void init() {
		TickEvents.START_SERVER_TICK.register(server -> forgetRemoved());
		TickEvents.END_SERVER_TICK.register(server -> {
			if (DIRTY.isEmpty()) return;
			for (ServerLevel level : server.getAllLevels()) flush(level);
		});
		LifecycleEvents.SERVER_STOPPED.register(server -> DIRTY.clear());
	}

	public static @Nullable Embed partOf(BlockEntity entity) {
		return ((DisplayedPart) entity).frozenLib$getDisplayedPart();
	}

	public static List<BlockEntity> at(Level level, BlockPos pos) {
		final LevelChunk chunk = chunk(level, pos);
		if (chunk == null) return List.of();
		final List<BlockEntity> here = ((Holder) chunk).frozenLib$embedBlockEntities().get(pos.asLong());
		return here == null ? List.of() : here;
	}

	public static @Nullable BlockEntity get(Level level, BlockPos pos, Embed part) {
		for (BlockEntity entity : at(level, pos)) {
			if (part.equals(partOf(entity))) return entity;
		}
		return null;
	}

	public static @Nullable BlockEntity forDrops(Level level, BlockPos pos, Embed part) {
		final BlockEntity live = get(level, pos, part);
		if (live != null) return live;
		final List<Removed> removed = REMOVED.get();
		final long key = pos.asLong();
		for (int i = removed.size() - 1; i >= 0; i--) {
			final Removed entry = removed.get(i);
			if (entry.level == level && entry.pos == key && entry.part.equals(part)) return entry.entity;
		}
		return null;
	}

	/**
	 * @return inside an embed's frame at the tile, that embed's block entity (or none); otherwise {@code original}
	 */
	public static @Nullable BlockEntity inFrame(Level level, BlockPos pos, @Nullable BlockEntity original) {
		final CellPartContext.Frame frame = CellPartContext.owner(level, pos);
		if (frame == null) return original;

		final Embed part = frame.part();
		if (part == null) return frame.state().hasBlockEntity() ? original : null;

		return part.state().hasBlockEntity() ? get(level, pos, part) : null;
	}

	public static boolean stillHeld(BlockEntity entity) {
		final Level level = entity.getLevel();
		return level != null && !entity.isRemoved() && partOf(entity) != null && at(level, entity.getBlockPos()).contains(entity);
	}
	public static @Nullable Container container(Level level, BlockPos pos) {
		for (BlockEntity entity : at(level, pos)) {
			if (entity instanceof Container container && !entity.isRemoved()) return container;
		}
		return null;
	}

	public static @Nullable Embed eventPart(Level level, BlockPos pos, Block block) {
		for (Embed part : EmbeddedBlocksImpl.get(level, pos)) if (part.state().is(block)) return part;
		return null;
	}

	/**
	 * An embed keeps its block entity through changes of its own state and moves within the tile; one that goes takes its
	 * block entity with it.
	 */
	public static void update(Level level, BlockPos pos, List<Embed> parts, @Block.UpdateFlags int flags) {
		final LevelChunk chunk = chunk(level, pos);
		if (chunk == null) return;

		final Holder holder = (Holder) chunk;
		final long key = pos.asLong();
		final List<BlockEntity> before = holder.frozenLib$embedBlockEntities().getOrDefault(key, List.of());
		if (before.isEmpty() && !anyBlockEntity(parts)) return;

		final List<BlockEntity> left = new ArrayList<>(before);
		final List<BlockEntity> kept = new ArrayList<>(2);
		boolean created = false;
		for (Embed part : parts) {
			if (!holdsBlockEntity(part)) continue;

			BlockEntity entity = take(left, part);
			if (entity != null && !entity.getType().isValid(part.state())) {
				removed(level, chunk, pos, entity, flags);
				entity = null;
			}
			if (entity == null) {
				entity = create(level, chunk, pos, part, null);
				if (entity == null) continue;

				created = true;
			} else if (entity.getBlockState() != part.state()) {
				entity.setBlockState(part.state());
			}

			((DisplayedPart) entity).frozenLib$setDisplayedPart(part);
			kept.add(entity);
		}

		for (BlockEntity entity : left) removed(level, chunk, pos, entity, flags);

		store(holder, key, kept.isEmpty() ? null : List.copyOf(kept));

		if (created && level instanceof ServerLevel serverLevel) markDirty(serverLevel, pos);
		if (level.isClientSide()) applyUnmatched(level, pos);
	}

	private static void store(Holder holder, long key, @Nullable List<BlockEntity> entities) {
		final Long2ObjectMap<List<BlockEntity>> current = holder.frozenLib$embedBlockEntities();
		if (entities == null && !current.containsKey(key)) return;

		final Long2ObjectOpenHashMap<List<BlockEntity>> copy = new Long2ObjectOpenHashMap<>(current);
		if (entities == null) {
			copy.remove(key);
		} else {
			copy.put(key, entities);
		}

		holder.frozenLib$setEmbedBlockEntities(copy);
	}

	private static boolean holdsBlockEntity(Embed part) {
		return part.state().hasBlockEntity() && !CellPartRules.isMixMarker(part);
	}

	private static boolean anyBlockEntity(List<Embed> parts) {
		for (Embed part : parts) if (holdsBlockEntity(part)) return true;
		return false;
	}

	private static @Nullable BlockEntity take(List<BlockEntity> left, Embed part) {
		for (int i = 0; i < left.size(); i++) {
			if (part.equals(partOf(left.get(i)))) return left.remove(i);
		}

		for (int i = 0; i < left.size(); i++) {
			final Embed was = partOf(left.get(i));
			if (was != null && was.state().is(part.state().getBlock()) && was.offset().equals(part.offset())) return left.remove(i);
		}

		int found = -1;
		for (int i = 0; i < left.size(); i++) {
			final Embed was = partOf(left.get(i));
			if (was == null || !was.state().is(part.state().getBlock())) continue;

			if (found >= 0) return null;
			found = i;
		}

		return found < 0 ? null : left.remove(found);
	}

	private static @Nullable BlockEntity create(Level level, LevelChunk chunk, BlockPos pos, Embed part, @Nullable CompoundTag data) {
		if (!(part.state().getBlock() instanceof EntityBlock block)) return null;

		final BlockPos at = pos.immutable();
		BlockEntity entity = data == null ? null : BlockEntity.loadStatic(at, part.state(), data, level.registryAccess());
		if (entity == null) entity = block.newBlockEntity(at, part.state());
		if (entity == null) return null;

		((DisplayedPart) entity).frozenLib$setDisplayedPart(part);
		entity.setLevel(level);
		level.addBlockEntityTicker(new Ticker(entity));
		listen(chunk, entity, true);
		EmbedBlockEntityEvent.loaded(entity);
		return entity;
	}

	private static void listen(LevelChunk chunk, BlockEntity entity, boolean add) {
		if (!(chunk.getLevel() instanceof ServerLevel level) || !(entity.getBlockState().getBlock() instanceof EntityBlock block)) return;

		final GameEventListener listener = block.getListener(level, entity);
		if (listener == null) return;

		if (add) {
			chunk.getListenerRegistry(SectionPos.blockToSectionCoord(entity.getBlockPos().getY())).register(listener);
		} else {
			chunk.getListenerRegistry(SectionPos.blockToSectionCoord(entity.getBlockPos().getY())).unregister(listener);
		}
	}

	private static void removed(Level level, LevelChunk chunk, BlockPos pos, BlockEntity entity, @Block.UpdateFlags int flags) {
		final Embed part = partOf(entity);
		if (level.isClientSide()) {
			entity.setRemoved();
			return;
		}

		listen(chunk, entity, false);
		final boolean keep = KEPT.get().remove(entity);
		if (!keep && (flags & Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS) == 0) {
			if (part == null) {
				entity.preRemoveSideEffects(pos, entity.getBlockState());
			} else {
				CellPartContext.run(level, pos, part, () -> entity.preRemoveSideEffects(pos, part.state()));
			}
		}
		entity.setRemoved();
		if (part == null) return;

		final List<Removed> removed = REMOVED.get();
		if (removed.size() >= REMEMBERED) removed.removeFirst();
		removed.add(new Removed(level, pos.asLong(), part, entity));
	}

	public static void forgetRemoved() {
		REMOVED.get().clear();
		KEPT.get().clear();
		PROMOTED.remove();
	}

	/**
	 * Takes the data of an embed's block entity as the embed becomes the tile's block, for that block's new block entity, and
	 * lets the embed's go without its removal side effects.
	 */
	public static void promoting(Level level, BlockPos pos, Embed part) {
		final BlockEntity entity = get(level, pos, part);
		if (entity == null || level.isClientSide()) return;

		KEPT.get().add(entity);
		PROMOTED.set(new Promoted(level, pos.asLong(), entity.getType(), entity.saveWithFullMetadata(level.registryAccess())));
	}

	public static void promoted(Level level, LevelChunk chunk, BlockPos pos) {
		final Promoted promoted = PROMOTED.get();
		if (promoted == null || promoted.level != level || promoted.pos != pos.asLong()) return;

		PROMOTED.remove();
		final BlockEntity entity = chunk.getBlockEntity(pos);
		if (entity == null || entity.getType() != promoted.type) return;

		entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), promoted.data));
		entity.setChanged();
	}

	public static boolean isPromoting() {
		return PROMOTED.get() != null;
	}

	public static void load(Level level, LevelChunk chunk) {
		if (level.isClientSide()) return;

		for (int index = 0; index < chunk.getSectionsCount(); index++) {
			final ChunkSectionContents contents = ((CellPartSection) chunk.getSection(index)).frozenLib$heldContents();
			if (contents == null) continue;

			final Short2ObjectMap<List<CompoundTag>> pending = contents.pendingBlockEntities;
			contents.pendingBlockEntities = null;
			final Short2ObjectMap<List<Embed>> parts = contents.parts;
			if (parts == null || parts.isEmpty()) continue;

			final int sectionY = chunk.getSectionYFromSectionIndex(index);
			for (Short2ObjectMap.Entry<List<Embed>> tile : parts.short2ObjectEntrySet()) {
				if (!anyBlockEntity(tile.getValue())) continue;

				final short packed = tile.getShortKey();
				final List<CompoundTag> saved = pending == null ? List.of() : pending.getOrDefault(packed, List.of());
				restore(level, chunk, tilePos(chunk, sectionY, packed), tile.getValue(), saved);
			}
		}
	}

	public static void refresh(Level level, LevelChunk chunk) {
		for (long key : ((Holder) chunk).frozenLib$embedBlockEntities().keySet().toLongArray()) {
			final BlockPos pos = BlockPos.of(key);
			update(level, pos, EmbeddedBlocksImpl.get(chunk, pos), Block.UPDATE_ALL);
		}

		for (int index = 0; index < chunk.getSectionsCount(); index++) {
			final ChunkSectionContents contents = ((CellPartSection) chunk.getSection(index)).frozenLib$heldContents();
			final Short2ObjectMap<List<Embed>> parts = contents == null ? null : contents.parts;
			if (parts == null || parts.isEmpty()) continue;

			final int sectionY = chunk.getSectionYFromSectionIndex(index);
			for (Short2ObjectMap.Entry<List<Embed>> tile : parts.short2ObjectEntrySet()) {
				if (anyBlockEntity(tile.getValue())) update(level, tilePos(chunk, sectionY, tile.getShortKey()), tile.getValue(), Block.UPDATE_ALL);
			}
		}
	}

	private static BlockPos tilePos(LevelChunk chunk, int sectionY, short packed) {
		return new BlockPos(
			SectionPos.sectionToBlockCoord(chunk.getPos().x(), SectionPos.sectionRelativeX(packed)),
			SectionPos.sectionToBlockCoord(sectionY, SectionPos.sectionRelativeY(packed)),
			SectionPos.sectionToBlockCoord(chunk.getPos().z(), SectionPos.sectionRelativeZ(packed))
		);
	}

	private static void restore(Level level, LevelChunk chunk, BlockPos pos, List<Embed> parts, List<CompoundTag> saved) {
		final Holder holder = (Holder) chunk;
		if (holder.frozenLib$embedBlockEntities().containsKey(pos.asLong())) return;

		final List<CompoundTag> unused = new ArrayList<>(saved);
		final List<BlockEntity> created = new ArrayList<>(2);
		for (int i = 0; i < parts.size(); i++) {
			final Embed part = parts.get(i);
			if (!holdsBlockEntity(part)) continue;

			CompoundTag data = i < saved.size() ? saved.get(i) : null;
			if (data != null && !fits(data, part.state())) data = null;
			if (data == null) data = firstFitting(unused, part.state());
			if (data != null) unused.remove(data);
			final BlockEntity entity = create(level, chunk, pos, part, data);
			if (entity != null) created.add(entity);
		}
		if (!created.isEmpty()) store(holder, pos.asLong(), List.copyOf(created));
	}

	private static boolean fits(CompoundTag data, BlockState state) {
		final Optional<String> id = data.getString(ID);
		if (id.isEmpty()) return false;
		final Identifier key = Identifier.tryParse(id.get());
		final BlockEntityType<?> type = key == null ? null : BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(key);
		return type != null && type.isValid(state);
	}

	private static @Nullable CompoundTag firstFitting(List<CompoundTag> saved, BlockState state) {
		for (CompoundTag data : saved) if (data != null && fits(data, state)) return data;
		return null;
	}

	/**
	 * Lets a chunk's embed block entities go as the chunk unloads, after it saved.
	 */
	public static void unload(LevelChunk chunk) {
		final Holder holder = (Holder) chunk;
		final Long2ObjectMap<List<BlockEntity>> map = holder.frozenLib$embedBlockEntities();
		if (map.isEmpty()) return;

		for (List<BlockEntity> here : map.values()) {
			for (BlockEntity entity : here) {
				listen(chunk, entity, false);
				EmbedBlockEntityEvent.unloaded(entity);
				entity.setRemoved();
			}
		}

		holder.frozenLib$setEmbedBlockEntities(Long2ObjectMaps.emptyMap());
	}

	/**
	 * Copies a chunk's embed block entities into the section copies a save writes, on the main thread, by tile and by the
	 * embed's place in the tile.
	 */
	public static void snapshot(LevelChunk chunk, int sectionIndex, LevelChunkSection copy) {
		final ChunkSectionContents contents = ((CellPartSection) copy).frozenLib$heldContents();
		if (contents == null || contents.parts == null) return;

		final ChunkSectionContents live = ((CellPartSection) chunk.getSection(sectionIndex)).frozenLib$heldContents();
		final Short2ObjectMap<List<CompoundTag>> pending = live == null ? null : live.pendingBlockEntities;
		final Long2ObjectMap<List<BlockEntity>> map = ((Holder) chunk).frozenLib$embedBlockEntities();
		if (map.isEmpty() && pending == null) return;

		final int sectionY = chunk.getSectionYFromSectionIndex(sectionIndex);
		Short2ObjectMap<List<CompoundTag>> saved = pending == null ? null : new Short2ObjectOpenHashMap<>(pending);
		for (Short2ObjectMap.Entry<List<Embed>> tile : contents.parts.short2ObjectEntrySet()) {
			final short packed = tile.getShortKey();
			final List<BlockEntity> here = map.get(tilePos(chunk, sectionY, packed).asLong());
			if (here == null) continue;

			final List<Embed> parts = tile.getValue();
			final CompoundTag[] tags = new CompoundTag[parts.size()];
			boolean any = false;
			for (BlockEntity entity : here) {
				final int index = parts.indexOf(partOf(entity));
				if (index < 0) continue;

				tags[index] = entity.saveWithFullMetadata(chunk.getLevel().registryAccess());
				any = true;
			}
			if (!any) continue;

			if (saved == null) saved = new Short2ObjectOpenHashMap<>();
			saved.put(packed, Arrays.asList(tags));
		}
		contents.savedBlockEntities = saved;
	}

	public static void markDirty(ServerLevel level, BlockPos pos) {
		if (at(level, pos).isEmpty()) return;
		DIRTY.computeIfAbsent(level, key -> new LinkedHashMap<>()).put(pos.asLong(), pos.immutable());
	}

	public static void flush(ServerLevel level) {
		final Map<Long, BlockPos> dirty = DIRTY.remove(level);
		if (dirty == null || dirty.isEmpty()) return;

		for (BlockPos pos : dirty.values()) {
			final EmbedBlockEntityPacket packet = packet(level, pos);
			if (packet == null) continue;

			for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(ChunkPos.containing(pos), false)) NetworkingHelper.sendToPlayer(player, packet);
		}
	}

	public static void sendTile(ServerPlayer player, Level level, BlockPos pos) {
		final EmbedBlockEntityPacket packet = packet(level, pos);
		if (packet != null) NetworkingHelper.sendToPlayer(player, packet);
	}

	public static void send(ServerPlayer player, LevelChunk chunk) {
		for (long pos : ((Holder) chunk).frozenLib$embedBlockEntities().keySet().toLongArray()) {
			final EmbedBlockEntityPacket packet = packet(chunk.getLevel(), BlockPos.of(pos));
			if (packet != null) NetworkingHelper.sendToPlayer(player, packet);
		}
	}

	private static @Nullable EmbedBlockEntityPacket packet(Level level, BlockPos pos) {
		final List<BlockEntity> here = at(level, pos);
		if (here.isEmpty()) return null;

		final List<EmbedBlockEntityPacket.Entry> entries = new ArrayList<>(here.size());
		for (BlockEntity entity : here) {
			final Embed part = partOf(entity);
			if (part == null) continue;

			final CompoundTag tag = entity.getUpdateTag(level.registryAccess());
			if (!tag.isEmpty()) entries.add(new EmbedBlockEntityPacket.Entry(part, tag));
		}

		return entries.isEmpty() ? null : new EmbedBlockEntityPacket(pos.immutable(), List.copyOf(entries));
	}

	/**
	 * Applies the block entity data the server sent for a tile's embeds; data for an embed the client doesn't hold yet waits
	 * for it.
	 */
	public static void apply(Level level, EmbedBlockEntityPacket packet) {
		List<EmbedBlockEntityPacket.Entry> unmatched = null;
		for (EmbedBlockEntityPacket.Entry entry : packet.entries()) {
			final BlockEntity entity = get(level, packet.pos(), entry.part());
			if (entity == null) {
				if (unmatched == null) unmatched = new ArrayList<>(1);
				unmatched.add(entry);
				continue;
			}

			applyTo(level, entity, entry.data());
		}
		if (unmatched == null) {
			UNMATCHED.remove(packet.pos().asLong());
		} else {
			UNMATCHED.put(packet.pos().asLong(), List.copyOf(unmatched));
		}
	}

	private static void applyUnmatched(Level level, BlockPos pos) {
		final List<EmbedBlockEntityPacket.Entry> waiting = UNMATCHED.remove(pos.asLong());
		if (waiting == null) return;

		for (EmbedBlockEntityPacket.Entry entry : waiting) {
			final BlockEntity entity = get(level, pos, entry.part());
			if (entity != null) applyTo(level, entity, entry.data());
		}
	}

	private static void applyTo(Level level, BlockEntity entity, CompoundTag data) {
		EmbedBlockEntityEvent.synced(entity, TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
	}

	public static void forgetClient() {
		UNMATCHED.clear();
	}

	private static @Nullable LevelChunk chunk(Level level, BlockPos pos) {
		if (level.isOutsideBuildHeight(pos)) return null;
		final ChunkAccess chunk = level.getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()), ChunkStatus.FULL, false);
		return chunk instanceof LevelChunk levelChunk ? levelChunk : null;
	}

	public interface Holder {
		Long2ObjectMap<List<BlockEntity>> frozenLib$embedBlockEntities();

		void frozenLib$setEmbedBlockEntities(Long2ObjectMap<List<BlockEntity>> map);
	}

	private record Removed(Level level, long pos, Embed part, BlockEntity entity) {}

	private record Promoted(Level level, long pos, BlockEntityType<?> type, CompoundTag data) {}

	private static final class Ticker implements TickingBlockEntity {
		private final BlockEntity entity;
		@Nullable private BlockState state;
		@Nullable private BlockEntityTicker<BlockEntity> ticker;

		private Ticker(BlockEntity entity) {
			this.entity = entity;
		}

		@Override
		public void tick() {
			final Level level = this.entity.getLevel();
			final Embed part = partOf(this.entity);
			if (level == null || part == null || this.entity.isRemoved()) return;
			if (this.state != part.state()) {
				this.state = part.state();
				this.ticker = ticker(level, part.state(), this.entity);
			}
			final BlockEntityTicker<BlockEntity> ticker = this.ticker;
			if (ticker == null) return;
			final BlockPos pos = this.entity.getBlockPos();
			CellPartContext.run(level, pos, part, () -> ticker.tick(level, pos, part.state(), this.entity));
		}

		@SuppressWarnings("unchecked")
		private static @Nullable BlockEntityTicker<BlockEntity> ticker(Level level, BlockState state, BlockEntity entity) {
			if (!(state.getBlock() instanceof EntityBlock block)) return null;
			return block.getTicker(level, state, (BlockEntityType<BlockEntity>) entity.getType());
		}

		@Override
		public boolean isRemoved() {
			return this.entity.isRemoved();
		}

		@Override
		public BlockPos getPos() {
			return this.entity.getBlockPos();
		}

		@Override
		public String getType() {
			return BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(this.entity.getType()) + " (embedded)";
		}
	}
}
