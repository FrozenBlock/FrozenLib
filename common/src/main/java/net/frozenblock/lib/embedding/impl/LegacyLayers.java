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

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class LegacyLayers {
	private static final int SECTION_SIZE = 4096;
	private static final Map<String, Block> PROPERTIES = new ConcurrentHashMap<>();

	public static void register(String property, Block layer) {
		PROPERTIES.put(property, layer);
	}

	public static void convert(CompoundTag chunkData) {
		if (!PROPERTIES.isEmpty()) convert(chunkData, PROPERTIES);
	}

	public static void convert(CompoundTag chunkData, Map<String, Block> properties) {
		final ListTag sections = chunkData.getListOrEmpty("sections");
		for (int i = 0; i < sections.size(); i++) sections.getCompound(i).ifPresent(section -> convertSection(section, properties));
	}

	private static void convertSection(CompoundTag section, Map<String, Block> properties) {
		final CompoundTag blockStates = section.getCompound("block_states").orElse(null);
		if (blockStates == null) return;

		final Int2ObjectMap<BlockState> layers = new Int2ObjectOpenHashMap<>();
		final ListTag palette = blockStates.getListOrEmpty("palette");
		for (int index = 0; index < palette.size(); index++) {
			final CompoundTag entry = palette.getCompound(index).orElse(null);
			if (entry == null) continue;

			final CompoundTag values = entry.getCompound("Properties").orElse(null);
			if (values == null) continue;

			final Block block = entry.getString("Name").map(Identifier::tryParse).flatMap(BuiltInRegistries.BLOCK::getOptional).orElse(null);
			for (Map.Entry<String, Block> property : properties.entrySet()) {
				final String value = values.getString(property.getKey()).orElse(null);
				if (value == null || block != null && block.getStateDefinition().getProperty(property.getKey()) != null) continue;

				values.remove(property.getKey());
				if (values.isEmpty()) entry.remove("Properties");
				final int count = parse(value);
				if (count > 0) layers.put(index, layer(property.getValue(), count));
			}
		}
		if (layers.isEmpty()) return;

		final Short2ObjectMap<BlockState> added = new Short2ObjectOpenHashMap<>();
		final long[] data = blockStates.getLongArray("data").orElse(new long[0]);
		final int bits = palette.size() <= 1 ? 0 : Math.max(4, Mth.ceillog2(palette.size()));
		final int perLong = bits == 0 ? 0 : 64 / bits;
		for (int index = 0; index < SECTION_SIZE; index++) {
			final int paletteIndex = bits == 0 ? 0 : read(data, index, bits, perLong);
			final BlockState layer = layers.get(paletteIndex);
			if (layer == null) continue;

			final int x = index & 15;
			final int z = (index >> 4) & 15;
			final int y = index >> 8;
			added.put((short) (x << 8 | z << 4 | y), layer);
		}

		if (!added.isEmpty()) EmbedSectionData.addLayers(section, added);
	}

	private static int read(long[] data, int index, int bits, int perLong) {
		final int word = index / perLong;
		if (word >= data.length) return 0;
		final int shift = (index % perLong) * bits;
		return (int) ((data[word] >>> shift) & ((1L << bits) - 1L));
	}

	private static int parse(String value) {
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException exception) {
			return 0;
		}
	}

	private static BlockState layer(Block block, int count) {
		final BlockState state = block.defaultBlockState();
		if (!state.hasProperty(BlockStateProperties.LAYERS)) return state;
		return state.setValue(BlockStateProperties.LAYERS, Math.clamp(count, 1, BlockStateProperties.MAX_LEVEL_8));
	}
}
