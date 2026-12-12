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
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.tag.api.FrozenLibEmbedBlockTags;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Reads the rules resolved from the embed families.
 */
@UtilityClass
public final class EmbedRules {

	public static ResolvedEmbedRules get(BlockState state) {
		return EmbedRulesImpl.get(state);
	}

	/**
	 * @return whether the families allow {@code embed} to join {@code host} as {@code role}, without checking that it fits
	 */
	public static boolean allows(BlockState embed, BlockState host, EmbedRole role) {
		return !embed.is(FrozenLibEmbedBlockTags.CANNOT_SUPPORT_EMBEDDING)
			&& !host.is(FrozenLibEmbedBlockTags.CANNOT_SUPPORT_EMBEDDING)
			&& EmbedRulesImpl.allows(embed, host, role);
	}

	/**
	 * @return the ids of the block families the block belongs to, in id order
	 */
	public static List<Identifier> familiesOf(Block block) {
		return EmbedRulesImpl.familiesOf(block);
	}
}
