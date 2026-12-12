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

package net.frozenblock.lib.embedding.api;

import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.LegacyLayers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

@UtilityClass
public final class EmbeddedBlocks {

	public static List<Embed> get(BlockGetter level, BlockPos pos) {
		return EmbeddedBlocksImpl.get(level, pos);
	}

	/**
	 * Replaces the embeds in a tile without checking that they fit.
	 *
	 * @return whether the embeds changed
	 * @throws IllegalArgumentException if there are more than 256 embeds, or one is air or offset more than two blocks
	 */
	public static boolean tryForceSet(Level level, BlockPos pos, List<Embed> parts) {
		return EmbeddedBlocksImpl.set(level, pos, List.copyOf(parts));
	}

	public static boolean canLayerInto(BlockState primary, BlockState layer) {
		return CellPartRules.canLayerInto(primary, layer);
	}

	public static boolean canRestOn(BlockState layer, BlockState block) {
		return CellPartRules.canRestOn(layer, block);
	}

	public static boolean canHangUnder(BlockState host, BlockState block) {
		return CellPartRules.canHangUnder(host, block);
	}

	/**
	 * Converts an old block state property that stored layers in a block, such as {@code snow_layers}, into embedded layers of
	 * {@code layer} when chunks load. Call during startup.
	 */
	public static void registerLegacyLayerProperty(String property, Block layer) {
		LegacyLayers.register(property, layer);
	}
}
