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

package net.frozenblock.lib.embedding.api.entry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public record BlockEmbedEntry(HolderSet<Block> blocks) implements EmbedEntry {
	public static MapCodec<BlockEmbedEntry> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		RegistryCodecs.holderSet(Registries.BLOCK).fieldOf("blocks").forGetter(BlockEmbedEntry::blocks)
	).apply(instance, BlockEmbedEntry::new));

	@Override
	public MapCodec<BlockEmbedEntry> codec() {
		return MAP_CODEC;
	}

	@Override
	public boolean matches(BlockState state) {
		return state.is(this.blocks);
	}
}
