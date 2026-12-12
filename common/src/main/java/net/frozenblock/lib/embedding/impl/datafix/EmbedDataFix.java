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

package net.frozenblock.lib.embedding.impl.datafix;

import com.mojang.datafixers.DSL;
import com.mojang.serialization.Dynamic;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.CellPartStorage;
import net.frozenblock.lib.embedding.impl.EmbedSectionData;
import net.frozenblock.lib.embedding.impl.StructureCells;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import net.minecraft.SharedConstants;

@ApiStatus.Internal
@UtilityClass
public final class EmbedDataFix {
	private static final String PREFIX = "frozenlib:";
	private static final String SECTIONS = "sections";
	private static final String BLOCK_ENTITIES = "block_entities";
	private static final String STATE = "state";
	private static final String PARTS = "parts";
	private static final String ENCASED = "encased";
	private static final String BLOCK = "block";
	private static final String BLOCK_ENTITY = "block_entity";
	private static final String DISPLAY = "display";
	private static final String ID = "id";

	public static int currentVersion() {
		return SharedConstants.getCurrentVersion().dataVersion().version();
	}

	/**
	 * @return FrozenLib's keys of the chunk's sections and block entities, or null when it has none
	 */
	public static @Nullable Saved save(CompoundTag chunk) {
		Int2ObjectMap<CompoundTag> sections = null;
		final ListTag sectionTags = chunk.getListOrEmpty(SECTIONS);
		for (int i = 0; i < sectionTags.size(); i++) {
			final CompoundTag section = sectionTags.getCompound(i).orElse(null);
			if (section == null) continue;

			final CompoundTag ours = ours(section);
			if (ours == null) continue;

			if (sections == null) sections = new Int2ObjectOpenHashMap<>();
			sections.put(section.getIntOr("Y", Integer.MIN_VALUE), ours);
		}

		Long2ObjectMap<CompoundTag> entities = null;
		final ListTag entityTags = chunk.getListOrEmpty(BLOCK_ENTITIES);
		for (int i = 0; i < entityTags.size(); i++) {
			final CompoundTag entity = entityTags.getCompound(i).orElse(null);
			if (entity == null) continue;

			final CompoundTag ours = ours(entity);
			if (ours == null) continue;

			if (entities == null) entities = new Long2ObjectOpenHashMap<>();
			entities.put(
				BlockPos.asLong(
					entity.getIntOr("x", 0),
					entity.getIntOr("y", 0),
					entity.getIntOr("z", 0)
				),
				ours
			);
		}

		return sections == null && entities == null ? null : new Saved(sections, entities);
	}

	public static void restore(CompoundTag chunk, Saved saved, int from, int to) {
		if (saved.sections() != null) {
			final ListTag sectionTags = chunk.getListOrEmpty(SECTIONS);
			for (int i = 0; i < sectionTags.size(); i++) {
				final CompoundTag section = sectionTags.getCompound(i).orElse(null);
				if (section == null) continue;

				final CompoundTag ours = saved.sections().get(section.getIntOr("Y", Integer.MIN_VALUE));
				if (ours != null) putFixed(section, ours, from, to);
			}
		}

		if (saved.entities() != null) {
			final ListTag entityTags = chunk.getListOrEmpty(BLOCK_ENTITIES);
			for (int i = 0; i < entityTags.size(); i++) {
				final CompoundTag entity = entityTags.getCompound(i).orElse(null);
				if (entity == null) continue;

				final CompoundTag ours = saved.entities().get(
					BlockPos.asLong(
						entity.getIntOr("x", 0),
						entity.getIntOr("y", 0),
						entity.getIntOr("z", 0)
					)
				);
				if (ours != null) putFixed(entity, ours, from, to);
			}
		}
	}

	public static void structure(CompoundTag before, CompoundTag after, int from) {
		final int to = currentVersion();
		if (from >= to || !before.contains(StructureCells.KEY)) return;

		final ListTag cells = before.getListOrEmpty(StructureCells.KEY).copy();
		for (int i = 0; i < cells.size(); i++) {
			final CompoundTag cell = cells.getCompound(i).orElse(null);
			if (cell == null) continue;

			embeds(cell.getListOrEmpty(PARTS), from, to);
			cell.getCompound(ENCASED).ifPresent(encased -> encased(encased, from, to));
			cell.getCompound(BLOCK).ifPresent(block -> cell.put(BLOCK, state(block, from, to)));
		}

		after.put(StructureCells.KEY, cells);
	}

	private static @Nullable CompoundTag ours(CompoundTag tag) {
		CompoundTag ours = null;
		for (String key : tag.keySet()) {
			if (!key.startsWith(PREFIX)) continue;

			if (ours == null) ours = new CompoundTag();
			ours.put(key, tag.get(key).copy());
		}

		return ours;
	}

	private static void putFixed(CompoundTag into, CompoundTag ours, int from, int to) {
		for (String key : ours.keySet()) {
			final Tag value = ours.get(key).copy();
			if (key.equals(EmbedSectionData.KEY) && value instanceof CompoundTag embeds) {
				section(embeds, from, to);
			} else if (key.equals(LoggedFluidStorage.ENCASED_KEY) && value instanceof CompoundTag encased) {
				encased(encased, from, to);
			} else if (key.equals(CellPartStorage.KEY) && value instanceof ListTag list) {
				embeds(list, from, to);
			}
			into.put(key, value);
		}
	}

	private static void section(CompoundTag embeds, int from, int to) {
		final ListTag palette = embeds.getListOrEmpty("palette");
		for (int i = 0; i < palette.size(); i++) palette.set(i, state(palette.get(i), from, to));

		final ListTag extras = embeds.getListOrEmpty("encased_data");
		for (int i = 0; i < extras.size(); i++) extras.getCompound(i).ifPresent(extra -> blockEntityData(extra, from, to));

		final ListTag entities = embeds.getListOrEmpty(EmbedSectionData.BLOCK_ENTITIES);
		for (int i = 0; i < entities.size(); i++) {
			entities.getCompound(i).ifPresent(entry -> entry.getCompound(EmbedSectionData.ENTITY_DATA)
				.ifPresent(data -> entry.put(EmbedSectionData.ENTITY_DATA, fix(References.BLOCK_ENTITY, data, from, to))));
		}
	}

	private static void encased(CompoundTag encased, int from, int to) {
		encased.getCompound(STATE).ifPresent(state -> encased.put(STATE, state(state, from, to)));
		embeds(encased.getListOrEmpty(PARTS), from, to);
		blockEntityData(encased, from, to);
	}

	private static void embeds(ListTag embeds, int from, int to) {
		for (int i = 0; i < embeds.size(); i++) {
			embeds.getCompound(i).ifPresent(embed -> embed.getCompound(STATE).ifPresent(state -> embed.put(STATE, state(state, from, to))));
		}
	}

	private static void blockEntityData(CompoundTag holder, int from, int to) {
		final CompoundTag snapshot = holder.getCompound(BLOCK_ENTITY).orElse(null);
		final String id = snapshot == null ? null : snapshot.getString(ID).orElse(null);
		if (snapshot != null) holder.put(BLOCK_ENTITY, fix(References.BLOCK_ENTITY, snapshot, from, to));

		final CompoundTag display = holder.getCompound(DISPLAY).orElse(null);
		if (display == null || id == null) return;

		final CompoundTag identified = display.copy();
		identified.putString(ID, id);
		final Tag fixed = fix(References.BLOCK_ENTITY, identified, from, to);
		if (fixed instanceof CompoundTag fixedDisplay) {
			fixedDisplay.remove(ID);
			holder.put(DISPLAY, fixedDisplay);
		}
	}

	private static Tag state(Tag state, int from, int to) {
		return fix(References.BLOCK_STATE, state, from, to);
	}

	private static Tag fix(DSL.TypeReference type, Tag tag, int from, int to) {
		return DataFixers.getDataFixer().update(type, new Dynamic<>(NbtOps.INSTANCE, tag), from, to).getValue();
	}

	public record Saved(@Nullable Int2ObjectMap<CompoundTag> sections, @Nullable Long2ObjectMap<CompoundTag> entities) {}
}
