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

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Saves and loads what a chunk section holds besides its blocks.
 * <p>
 * Embeds and encased blocks are saved under {@value #KEY} as a block state palette, the distinct offsets, and one long per embed or encased tile.
 * An embed's long holds its tile (bits 0-11), layer flag (bit 12), offset index (bits 13-31, 0 for none) and palette index (bits 32-63).
 * An encased tile's long holds its tile, its embed count (bits 12-31) and its palette index; its embeds follow in {@code encased_parts}.
 * Block entities of embeds are in {@value #BLOCK_ENTITIES}, each with its tile, its embed's place in the tile and its data.
 */
@ApiStatus.Internal
@UtilityClass
public final class EmbedSectionData {
	public static final String KEY = "frozenlib:embeds";
	private static final String PALETTE = "palette";
	private static final String OFFSETS = "offsets";
	private static final String PARTS = "parts";
	private static final String ENCASED = "encased";
	private static final String ENCASED_PARTS = "encased_parts";
	private static final String ENCASED_DATA = "encased_data";
	private static final String TILE = "pos";
	private static final String BLOCK_ENTITY = "block_entity";
	private static final String DISPLAY = "display";
	public static final String BLOCK_ENTITIES = "block_entities";
	public static final String ENTITY_INDEX = "index";
	public static final String ENTITY_DATA = "data";
	private static final int TILE_MASK = 0xFFF;
	private static final long LAYER = 1L << 12;
	private static final int OFFSET_SHIFT = 13;
	private static final long OFFSET_MASK = (1L << 19) - 1L;
	private static final int COUNT_SHIFT = 12;
	private static final long COUNT_MASK = (1L << 20) - 1L;
	private static final int STATE_SHIFT = 32;
	private static final EmbedThreadLocal<LevelChunkSection> PENDING = EmbedThreadLocal.create();

	public static void pend(@Nullable LevelChunkSection section) {
		PENDING.set(section);
	}

	public static @Nullable LevelChunkSection takePending() {
		final LevelChunkSection section = PENDING.get();
		if (section != null) PENDING.remove();
		return section;
	}

	public static boolean isEmpty(LevelChunkSection section) {
		final LoggedFluidSection logged = LoggedFluidStorage.of(section);
		return logged.frozenLib$getLoggedFluids() == null
			&& logged.frozenLib$getEncased().isEmpty()
			&& logged.frozenLib$getSides().isEmpty()
			&& CellPartStorage.of(section).frozenLib$getParts().isEmpty();
	}

	public static boolean holdsData(CompoundTag sectionTag) {
		return sectionTag.contains(KEY) || sectionTag.contains(LoggedFluidStorage.KEY) || sectionTag.contains(LoggedFluidStorage.SIDES_KEY);
	}

	public static void writeSections(CompoundTag chunkTag, ChunkAccess chunk) {
		final ListTag sectionTags = chunkTag.getListOrEmpty("sections");
		final LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sectionTags.size(); i++) {
			final CompoundTag sectionTag = sectionTags.getCompound(i).orElse(null);
			if (sectionTag == null) continue;
			final int index = chunk.getSectionIndexFromSectionY(sectionTag.getByteOr("Y", (byte) 0));
			if (index >= 0 && index < sections.length && !isEmpty(sections[index])) write(sectionTag, sections[index]);
		}
	}

	public static String where(int chunkX, int sectionY, int chunkZ) {
		return "chunk section " + chunkX + ", " + sectionY + ", " + chunkZ;
	}

	public static void readSections(CompoundTag chunkTag, ChunkAccess chunk) {
		final ListTag sectionTags = chunkTag.getListOrEmpty("sections");
		final LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sectionTags.size(); i++) {
			final CompoundTag sectionTag = sectionTags.getCompound(i).orElse(null);
			if (sectionTag == null || !holdsData(sectionTag)) continue;

			final int sectionY = sectionTag.getByteOr("Y", (byte) 0);
			final int index = chunk.getSectionIndexFromSectionY(sectionY);
			if (index >= 0 && index < sections.length) read(sectionTag, sections[index], where(chunk.getPos().x(), sectionY, chunk.getPos().z()));
		}
	}

	public static void write(CompoundTag sectionTag, LevelChunkSection section) {
		final LoggedFluidSection logged = LoggedFluidStorage.of(section);
		final PalettedContainer<FluidState> fluids = logged.frozenLib$getLoggedFluids();
		if (fluids != null) sectionTag.store(LoggedFluidStorage.KEY, LoggedFluidStorage.codec(), fluids);

		final Short2ObjectMap<FluidState[]> sides = logged.frozenLib$getSides();
		if (!sides.isEmpty()) {
			final ListTag sideTags = new ListTag();
			for (short tile : sortedKeys(sides)) {
				final CompoundTag sideTag = new CompoundTag();
				sideTag.putShort(TILE, tile);
				sideTag.store("sides", LoggedFluidStorage.SIDES_CODEC, List.of(sides.get(tile)));
				sideTags.add(sideTag);
			}
			sectionTag.put(LoggedFluidStorage.SIDES_KEY, sideTags);
		}

		final Short2ObjectMap<List<Embed>> parts = CellPartStorage.of(section).frozenLib$getParts();
		final Short2ObjectMap<EncasedTile> encased = logged.frozenLib$getEncased();
		if (parts.isEmpty() && encased.isEmpty()) return;

		final Writer writer = new Writer();
		final LongArrayList partData = new LongArrayList();
		for (short tile : sortedKeys(parts)) {
			for (Embed embed : parts.get(tile)) partData.add(writer.embed(tile, embed));
		}

		final LongArrayList encasedData = new LongArrayList();
		final LongArrayList encasedParts = new LongArrayList();
		final ListTag extras = new ListTag();
		for (short tile : sortedKeys(encased)) {
			final EncasedTile cell = encased.get(tile);
			encasedData.add(tile | (long) cell.parts().size() << COUNT_SHIFT | (long) writer.state(cell.state()) << STATE_SHIFT);
			for (Embed embed : cell.parts()) encasedParts.add(writer.embed(tile, embed));
			if (cell.blockEntity().isEmpty() && cell.display().isEmpty()) continue;

			final CompoundTag extra = new CompoundTag();
			extra.putShort(TILE, tile);
			cell.blockEntity().ifPresent(tag -> extra.put(BLOCK_ENTITY, tag.copy()));
			cell.display().ifPresent(tag -> extra.put(DISPLAY, tag.copy()));
			extras.add(extra);
		}

		final CompoundTag tag = new CompoundTag();
		final ListTag entities = blockEntities(section);
		if (!entities.isEmpty()) tag.put(BLOCK_ENTITIES, entities);
		tag.put(PALETTE, writer.palette);
		if (!writer.offsetBits.isEmpty()) tag.putLongArray(OFFSETS, writer.offsetBits.toLongArray());
		if (!partData.isEmpty()) tag.putLongArray(PARTS, partData.toLongArray());
		if (!encasedData.isEmpty()) {
			tag.putLongArray(ENCASED, encasedData.toLongArray());
			if (!encasedParts.isEmpty()) tag.putLongArray(ENCASED_PARTS, encasedParts.toLongArray());
			if (!extras.isEmpty()) tag.put(ENCASED_DATA, extras);
		}

		sectionTag.put(KEY, tag);
	}

	public static void read(CompoundTag sectionTag, LevelChunkSection section, String where) {
		final LoggedFluidSection logged = LoggedFluidStorage.of(section);
		if (sectionTag.contains(LoggedFluidStorage.KEY)) {
			readPart(where, "logged fluids", () -> sectionTag.read(LoggedFluidStorage.KEY, LoggedFluidStorage.codec())
				.ifPresent(fluids -> logged.frozenLib$setLoggedFluids(LoggedFluidStorage.checked(fluids))));
		}

		final Short2ObjectMap<List<Embed>> parts = new Short2ObjectOpenHashMap<>();
		final CompoundTag tag = sectionTag.getCompound(KEY).orElse(null);
		if (tag != null) readPart(where, "embeds", () -> readPacked(tag, logged, parts));
		if (!parts.isEmpty()) {
			final Short2ObjectMap<List<Embed>> stored = new Short2ObjectOpenHashMap<>(parts.size());
			for (Short2ObjectMap.Entry<List<Embed>> entry : parts.short2ObjectEntrySet()) {
				final List<Embed> listed = entry.getValue();
				stored.put(entry.getShortKey(), List.copyOf(listed.size() > CellPartStorage.MAX_PARTS ? listed.subList(0, CellPartStorage.MAX_PARTS) : listed));
			}
			CellPartStorage.of(section).frozenLib$setParts(stored);
			if (tag != null && tag.contains(BLOCK_ENTITIES)) readPart(where, "embed block entities", () -> readBlockEntities(tag.getListOrEmpty(BLOCK_ENTITIES), section));
		}

		if (sectionTag.contains(LoggedFluidStorage.SIDES_KEY)) readPart(where, "fluid sides", () -> readSides(sectionTag, logged));
	}

	private static ListTag blockEntities(LevelChunkSection section) {
		final ListTag entities = new ListTag();
		final ChunkSectionContents contents = ((CellPartSection) section).frozenLib$heldContents();
		final Short2ObjectMap<List<CompoundTag>> saved = contents == null ? null : contents.savedBlockEntities;
		if (saved == null || saved.isEmpty()) return entities;
		for (short tile : sortedKeys(saved)) {
			final List<CompoundTag> tags = saved.get(tile);
			for (int i = 0; i < tags.size(); i++) {
				final CompoundTag data = tags.get(i);
				if (data == null) continue;
				final CompoundTag entry = new CompoundTag();
				entry.putShort(TILE, tile);
				entry.putInt(ENTITY_INDEX, i);
				entry.put(ENTITY_DATA, data);
				entities.add(entry);
			}
		}
		return entities;
	}

	private static void readBlockEntities(ListTag entities, LevelChunkSection section) {
		final ChunkSectionContents contents = ((CellPartSection) section).frozenLib$heldContents();
		if (contents == null) return;
		final Short2ObjectMap<List<CompoundTag>> pending = new Short2ObjectOpenHashMap<>();
		for (int i = 0; i < entities.size(); i++) {
			final CompoundTag entry = entities.getCompound(i).orElse(null);
			if (entry == null) continue;
			final short tile = entry.getShortOr(TILE, (short) -1);
			final int index = entry.getIntOr(ENTITY_INDEX, -1);
			final CompoundTag data = entry.getCompound(ENTITY_DATA).orElse(null);
			if (!isTile(tile) || index < 0 || index >= CellPartStorage.MAX_PARTS || data == null) continue;
			final List<CompoundTag> tags = pending.computeIfAbsent(tile, key -> new ArrayList<>());
			while (tags.size() <= index) tags.add(null);
			tags.set(index, data);
		}
		contents.pendingBlockEntities = pending.isEmpty() ? null : pending;
	}

	private static void readPart(String where, String what, Runnable read) {
		try {
			read.run();
		} catch (RuntimeException exception) {
			FrozenLibConstants.LOGGER.warn("FrozenLib embedding: dropped the {} saved in {}, which could not be read: {}", what, where, exception.toString());
		}
	}

	private static boolean isTile(int tile) {
		return tile >= 0 && tile <= TILE_MASK;
	}

	private static void readPacked(CompoundTag tag, LoggedFluidSection logged, Short2ObjectMap<List<Embed>> parts) {
		final Reader reader = new Reader(tag);
		for (long entry : tag.getLongArray(PARTS).orElse(new long[0])) {
			final Embed embed = reader.embed(entry);
			if (embed != null) parts.computeIfAbsent((short) (entry & TILE_MASK), tile -> new ArrayList<>()).add(embed);
		}

		final Short2ObjectMap<CompoundTag> extras = new Short2ObjectOpenHashMap<>();
		final ListTag extraTags = tag.getListOrEmpty(ENCASED_DATA);
		for (int i = 0; i < extraTags.size(); i++) {
			extraTags.getCompound(i).ifPresent(extra -> {
				final short tile = extra.getShortOr(TILE, (short) -1);
				if (isTile(tile)) extras.put(tile, extra);
			});
		}
		final long[] encasedParts = tag.getLongArray(ENCASED_PARTS).orElse(new long[0]);
		int next = 0;
		for (long entry : tag.getLongArray(ENCASED).orElse(new long[0])) {
			final short tile = (short) (entry & TILE_MASK);
			final int count = (int) (entry >>> COUNT_SHIFT & COUNT_MASK);
			final List<Embed> held = new ArrayList<>(Math.min(Math.min(count, CellPartStorage.MAX_PARTS), encasedParts.length - next));
			for (int i = 0; i < count && next < encasedParts.length; i++) {
				final Embed embed = reader.embed(encasedParts[next++]);
				if (embed != null && held.size() < CellPartStorage.MAX_PARTS) held.add(embed);
			}
			final BlockState state = reader.state(entry);
			if (state == null) continue;
			final CompoundTag extra = extras.get(tile);
			final Optional<CompoundTag> blockEntity = extra == null ? Optional.empty() : extra.getCompound(BLOCK_ENTITY);
			final Optional<CompoundTag> display = extra == null ? Optional.empty() : extra.getCompound(DISPLAY);
			logged.frozenLib$setEncased(
				SectionPos.sectionRelativeX(tile),
				SectionPos.sectionRelativeY(tile),
				SectionPos.sectionRelativeZ(tile),
				new EncasedTile(state, List.copyOf(held), blockEntity, display)
			);
		}
	}

	private static void readSides(CompoundTag sectionTag, LoggedFluidSection logged) {
		final Short2ObjectMap<FluidState[]> sides = new Short2ObjectOpenHashMap<>();
		final ListTag sideTags = sectionTag.getListOrEmpty(LoggedFluidStorage.SIDES_KEY);
		for (int i = 0; i < sideTags.size(); i++) {
			final CompoundTag sideTag = sideTags.getCompound(i).orElse(null);
			if (sideTag == null) continue;
			final short tile = sideTag.getShortOr(TILE, (short) -1);
			if (!isTile(tile)) continue;
			sideTag.read("sides", LoggedFluidStorage.SIDES_CODEC)
				.filter(list -> !list.isEmpty() && list.size() <= LoggedFluidStorage.MAX_SIDES)
				.ifPresent(list -> sides.put(tile, list.toArray(FluidState[]::new)));
		}
		logged.frozenLib$setSides(sides);
	}

	public static void addLayers(CompoundTag sectionTag, Short2ObjectMap<BlockState> layers) {
		final CompoundTag tag = sectionTag.getCompound(KEY).orElseGet(CompoundTag::new);
		final ListTag palette = tag.getListOrEmpty(PALETTE);
		final LongArrayList parts = new LongArrayList(tag.getLongArray(PARTS).orElse(new long[0]));
		final Reference2IntOpenHashMap<BlockState> indices = new Reference2IntOpenHashMap<>();
		indices.defaultReturnValue(-1);
		for (Short2ObjectMap.Entry<BlockState> entry : layers.short2ObjectEntrySet()) {
			int index = indices.getInt(entry.getValue());
			if (index < 0) {
				index = palette.size();
				indices.put(entry.getValue(), index);
				palette.add(NbtUtils.writeBlockState(entry.getValue()));
			}
			parts.add(entry.getShortKey() | LAYER | (long) index << STATE_SHIFT);
		}
		tag.put(PALETTE, palette);
		tag.putLongArray(PARTS, parts.toLongArray());
		sectionTag.put(KEY, tag);
	}

	private static short[] sortedKeys(Short2ObjectMap<?> map) {
		final short[] keys = map.keySet().toShortArray();
		Arrays.sort(keys);
		return keys;
	}

	private static final class Writer {
		private final Reference2IntOpenHashMap<BlockState> states = new Reference2IntOpenHashMap<>();
		private final Object2IntOpenHashMap<Vec3> offsets = new Object2IntOpenHashMap<>();
		private final ListTag palette = new ListTag();
		private final LongArrayList offsetBits = new LongArrayList();

		private Writer() {
			this.states.defaultReturnValue(-1);
		}

		private int state(BlockState state) {
			int index = this.states.getInt(state);
			if (index < 0) {
				index = this.palette.size();
				this.states.put(state, index);
				this.palette.add(NbtUtils.writeBlockState(state));
			}
			return index;
		}

		private int offset(Vec3 offset) {
			if (offset.equals(Vec3.ZERO)) return 0;
			int index = this.offsets.getInt(offset);
			if (index == 0) {
				index = this.offsets.size() + 1;
				this.offsets.put(offset, index);
				this.offsetBits.add(Double.doubleToRawLongBits(offset.x));
				this.offsetBits.add(Double.doubleToRawLongBits(offset.y));
				this.offsetBits.add(Double.doubleToRawLongBits(offset.z));
			}
			return index;
		}

		private long embed(short tile, Embed embed) {
			return tile
				| (embed.layer() ? LAYER : 0L)
				| (long) this.offset(embed.offset()) << OFFSET_SHIFT
				| (long) this.state(embed.state()) << STATE_SHIFT;
		}
	}

	private static final class Reader {
		private final BlockState[] states;
		private final Vec3[] offsets;

		private Reader(CompoundTag tag) {
			final ListTag palette = tag.getListOrEmpty(PALETTE);
			this.states = new BlockState[palette.size()];
			for (int i = 0; i < palette.size(); i++) {
				final CompoundTag entry = palette.getCompound(i).orElse(null);
				if (entry == null) continue;
				final BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, entry);
				this.states[i] = state.isAir() ? null : state;
			}
			final long[] bits = tag.getLongArray(OFFSETS).orElse(new long[0]);
			this.offsets = new Vec3[bits.length / 3 + 1];
			this.offsets[0] = Vec3.ZERO;
			for (int i = 0; i + 2 < bits.length; i += 3) {
				final Vec3 offset = new Vec3(Double.longBitsToDouble(bits[i]), Double.longBitsToDouble(bits[i + 1]), Double.longBitsToDouble(bits[i + 2]));
				if (CellPartStorage.validOffset(offset)) this.offsets[i / 3 + 1] = offset;
			}
		}

		@Nullable
		private BlockState state(long entry) {
			final long index = entry >>> STATE_SHIFT;
			return index < this.states.length ? this.states[(int) index] : null;
		}

		@Nullable
		private Embed embed(long entry) {
			final BlockState state = this.state(entry);
			if (state == null) return null;
			final int offset = (int) (entry >>> OFFSET_SHIFT & OFFSET_MASK);
			if (offset >= this.offsets.length || this.offsets[offset] == null) return null;
			return new Embed(state, this.offsets[offset], (entry & LAYER) != 0L);
		}
	}
}
