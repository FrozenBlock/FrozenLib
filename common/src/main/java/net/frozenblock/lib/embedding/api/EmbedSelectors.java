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

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Named block state predicates that embed family files can use as {@code "$name"}.
 */
@UtilityClass
public final class EmbedSelectors {
	public static final String WATERLOGGABLE = "waterloggable";
	public static final String IGNITED_BY_LAVA = "ignited_by_lava";
	public static final String FULL_BLOCK = "full_block";
	public static final String LOW_TOP = "low_top";
	public static final String POST = "post";
	public static final String VEGETATION = "vegetation";
	private static final Map<String, Predicate<BlockState>> SELECTORS = new ConcurrentHashMap<>();

	static {
		register(WATERLOGGABLE, state -> state.hasProperty(BlockStateProperties.WATERLOGGED));
		register(IGNITED_BY_LAVA, BlockState::ignitedByLava);
		register(FULL_BLOCK, state -> state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
		register(LOW_TOP, CellPartRules::hasLowTop);
		register(POST, CellPartRules::isPost);
		register(VEGETATION, state -> state.getBlock() instanceof VegetationBlock);
	}

	/**
	 * Registers a selector that embed family files can use as {@code "$name"}. Takes effect on the next reload.
	 */
	public static void register(String name, Predicate<BlockState> selector) {
		if (SELECTORS.putIfAbsent(name, selector) != null) throw new IllegalArgumentException("The embed selector $" + name + " is already registered");
	}

	public static Optional<Predicate<BlockState>> get(String name) {
		return Optional.ofNullable(SELECTORS.get(name));
	}
}
