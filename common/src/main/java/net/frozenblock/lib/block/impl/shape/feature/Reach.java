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

package net.frozenblock.lib.block.impl.shape.feature;

import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Which neighboring blocks each block state's selection reaches into.
 *
 * @param masks per block state, the neighbors its selection may reach, as {@link ShapeGetter#bit} bits
 * @param offsets every neighbor any selection may reach
 * @param regions per offset, the box in that neighbor holding every selection that reaches it, as min and max corners
 */
public record Reach(int[] masks, int[] offsets, double[] regions) {
	private static final Reach NONE = new Reach(new int[0], new int[0], new double[0]);

	public int of(BlockState state) {
		final int[] masks = this.masks;
		if (masks.length == 0) return 0;
		final int index = EmbedRulesImpl.stateIndex(state);
		return index < masks.length ? masks[index] : 0;
	}

	// FIXME: what does this do? could we have docs or a better name?
	// FIXME: break away from indices, perhaps use a block attachment
	public static int reaching(int[] masks, double[] reached, int index, @Nullable AABB bounds) {
		final int mask = ShapeGetter.reach(bounds);
		if (mask == 0) return 0;

		masks[index] = mask;
		for (int bits = mask; bits != 0; bits &= bits - 1) {
			final int bit = Integer.numberOfTrailingZeros(bits);
			final int x = bit / 9 - 1;
			final int y = bit / 3 % 3 - 1;
			final int z = bit % 3 - 1;
			final int at = bit * 6;
			reached[at] = Math.min(reached[at], Math.max(bounds.minX - x, 0D));
			reached[at + 1] = Math.min(reached[at + 1], Math.max(bounds.minY - y, 0D));
			reached[at + 2] = Math.min(reached[at + 2], Math.max(bounds.minZ - z, 0D));
			reached[at + 3] = Math.max(reached[at + 3], Math.min(bounds.maxX - x, 1D));
			reached[at + 4] = Math.max(reached[at + 4], Math.min(bounds.maxY - y, 1D));
			reached[at + 5] = Math.max(reached[at + 5], Math.min(bounds.maxZ - z, 1D));
		}

		return mask;
	}
}
