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

package net.frozenblock.lib.embedding.impl.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class EncasedDisplays {
	private static final int MAX_DISPLAYS = 4096;
	private static final Map<Long, Display> DISPLAYS = new ConcurrentHashMap<>();

	public static void clear() {
		DISPLAYS.clear();
	}

	public static @Nullable BlockEntity tryGetBlockEntity(BlockPos pos, EncasedTile cell) {
		if (!(cell.state().getBlock() instanceof EntityBlock block)) return null;

		final ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return null;

		final Long key = pos.asLong();
		final Display display = DISPLAYS.get(key);
		if (display != null && display.cell() == cell && display.level() == level) return display.entity();

		final BlockEntity entity = block.newBlockEntity(pos.immutable(), cell.state());
		if (entity == null) return null;

		entity.setLevel(level);
		cell.display().ifPresent(tag -> entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag)));
		if (DISPLAYS.size() >= MAX_DISPLAYS) DISPLAYS.clear();
		DISPLAYS.put(key, new Display(cell, level, entity));
		return entity;
	}

	private record Display(EncasedTile cell, ClientLevel level, BlockEntity entity) {}
}
