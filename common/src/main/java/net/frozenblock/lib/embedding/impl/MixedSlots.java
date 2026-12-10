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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.embedding.mixin.AbstractCandleBlockAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class MixedSlots {
	private static final Map<BlockState, int[]> ORDERS = new ConcurrentHashMap<>();

	public static boolean hasMarkers(List<Embed> parts) {
		for (Embed part : parts) {
			if (CellPartRules.isMixMarker(part)) return true;
		}
		return false;
	}

	@Nullable
	public static BlockState hostState(BlockState primary, List<Embed> parts) {
		if (EmbedRulesImpl.mix(primary).isPresent()) return primary;
		final Embed host = hostPart(primary, parts);
		return host == null ? null : host.state();
	}

	/**
	 * @return the embed holding the tile's mixed candles, or null when it is the tile's own block
	 */
	@Nullable
	public static Embed hostPart(BlockState primary, List<Embed> parts) {
		if (EmbedRulesImpl.mix(primary).isPresent()) return null;
		for (Embed part : parts) {
			if (!CellPartRules.isMixMarker(part) && EmbedRulesImpl.mix(part.state()).isPresent()) return part;
		}
		return null;
	}

	public static List<Embed> withoutMarkers(List<Embed> parts) {
		final List<Embed> kept = new ArrayList<>(parts.size());
		for (Embed part : parts) {
			if (!CellPartRules.isMixMarker(part)) kept.add(part);
		}
		return kept;
	}

	public static int markers(List<Embed> parts) {
		int markers = 0;
		for (Embed part : parts) {
			if (CellPartRules.isMixMarker(part)) markers++;
		}
		return markers;
	}

	public static BlockState marker(BlockState state, IntegerProperty count) {
		BlockState marker = state.setValue(count, count.getPossibleValues().getFirst());
		if (marker.hasProperty(BlockStateProperties.LIT)) marker = marker.setValue(BlockStateProperties.LIT, false);
		if (marker.hasProperty(BlockStateProperties.WATERLOGGED)) marker = marker.setValue(BlockStateProperties.WATERLOGGED, false);
		return marker;
	}

	/**
	 * @return the block in each slot, in {@link #centers(BlockState)} order
	 */
	public static List<BlockState> slotStates(BlockState primary, List<Embed> parts) {
		final Optional<ResolvedEmbedRules.Mix> mix = EmbedRulesImpl.mix(primary);
		if (mix.isEmpty()) return List.of(primary);

		final List<BlockState> markers = new ArrayList<>();
		for (Embed part : parts) {
			if (CellPartRules.isMixMarker(part)) markers.add(part.state().getBlock().withPropertiesOf(primary));
		}
		final int count = primary.getValue(mix.get().count());
		final List<BlockState> placed = new ArrayList<>(count);
		for (int i = 0; i < count - markers.size(); i++) placed.add(primary);
		for (int i = 0; i < markers.size() && placed.size() < count; i++) placed.add(markers.get(i));

		final int[] order = order(primary, mix.get().count(), count);
		final BlockState[] slots = new BlockState[count];
		for (int i = 0; i < count; i++) slots[order.length == count ? order[i] : i] = placed.get(i);
		for (int i = 0; i < count; i++) {
			if (slots[i] == null) slots[i] = primary;
		}
		return List.of(slots);
	}

	private static int[] order(BlockState primary, IntegerProperty property, int count) {
		final BlockState key = primary.setValue(property, count);
		final int[] cached = ORDERS.get(key);
		if (cached != null) return cached;
		return ORDERS.computeIfAbsent(key, state -> {
			final int first = property.getPossibleValues().getFirst();
			int[] previous = {0};
			List<Vec3> previousCenters = centers(primary.setValue(property, first));
			for (int candles = first + 1; candles <= count; candles++) {
				final List<Vec3> centers = centers(primary.setValue(property, candles));
				if (centers.size() <= previous.length) return previous;
				final int[] order = new int[centers.size()];
				final List<Vec3> from = new ArrayList<>();
				for (int slot : previous) from.add(previousCenters.get(slot));
				final int[] kept = closest(from, centers);
				System.arraycopy(kept, 0, order, 0, kept.length);
				final boolean[] taken = new boolean[centers.size()];
				for (int slot : kept) taken[slot] = true;
				int next = kept.length;
				for (int slot = 0; slot < taken.length && next < order.length; slot++) {
					if (!taken[slot]) order[next++] = slot;
				}
				previous = order;
				previousCenters = centers;
			}
			return previous;
		});
	}

	public static int[] closest(List<Vec3> from, List<Vec3> slots) {
		final int[] best = new int[from.size()];
		final int[] current = new int[from.size()];
		final double[] bestCost = {Double.MAX_VALUE, Double.MAX_VALUE};
		assign(from, slots, 0, new boolean[slots.size()], current, 0D, 0D, best, bestCost);
		return best;
	}

	private static void assign(
		List<Vec3> from, List<Vec3> slots, int index, boolean[] taken, int[] current, double rise, double shift, int[] best, double[] bestCost
	) {
		if (worse(rise, shift, bestCost)) return;
		if (index == from.size()) {
			bestCost[0] = rise;
			bestCost[1] = shift;
			System.arraycopy(current, 0, best, 0, current.length);
			return;
		}
		for (int slot = 0; slot < slots.size(); slot++) {
			if (taken[slot]) continue;
			final double dx = slots.get(slot).x - from.get(index).x;
			final double dy = slots.get(slot).y - from.get(index).y;
			final double dz = slots.get(slot).z - from.get(index).z;
			taken[slot] = true;
			current[index] = slot;
			assign(from, slots, index + 1, taken, current, rise + Math.abs(dy), shift + dx * dx + dz * dz, best, bestCost);
			taken[slot] = false;
		}
	}

	private static boolean worse(double rise, double shift, double[] best) {
		if (rise > best[0] + 1.0E-9D) return true;
		return rise >= best[0] - 1.0E-9D && shift >= best[1];
	}

	public static List<Vec3> centers(BlockState primary) {
		final List<Vec3> centers = new ArrayList<>();
		if (primary.getBlock() instanceof AbstractCandleBlock candle) {
			for (Vec3 offset : ((AbstractCandleBlockAccessor) candle).frozenLib$getParticleOffsets(primary)) centers.add(offset);
		}
		return centers;
	}

	public static int nearest(List<Vec3> centers, double x, double z) {
		int nearest = -1;
		double closest = Double.MAX_VALUE;
		for (int i = 0; i < centers.size(); i++) {
			final double dx = centers.get(i).x - x;
			final double dz = centers.get(i).z - z;
			final double distance = dx * dx + dz * dz;
			if (distance < closest) {
				closest = distance;
				nearest = i;
			}
		}
		return nearest;
	}

	public static BlockState stateAt(BlockGetter level, BlockPos pos, BlockState primary, Vec3 location) {
		final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
		final BlockState host = hasMarkers(parts) ? hostState(primary, parts) : null;
		if (host == null) return primary;

		final List<BlockState> slots = slotStates(host, parts);
		final int slot = nearest(centers(host), location.x - pos.getX(), location.z - pos.getZ());
		return slot < 0 || slot >= slots.size() ? host : slots.get(slot);
	}
}
