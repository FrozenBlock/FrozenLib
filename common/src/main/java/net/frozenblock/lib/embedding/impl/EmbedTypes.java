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

import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
// TODO: should these be serializable?
public final class EmbedTypes {
	public enum LogMode {
		NONE,
		SHAPED,
		PASSABLE
	}

	public enum PartResponse {
		DESTROY,
		KEEP,
		BLOCK
	}

	public enum EncasedRender {
		OVER,
		UNDER
	}

	public enum CasingReplaced {
		TRANSFER,
		DROP,
		DISCARD
	}

	public enum PistonAction {
		CARRY,
		POPPED,
		IMMOVEABLE
	}
}
