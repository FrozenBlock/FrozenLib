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

import org.jetbrains.annotations.ApiStatus;

/**
 * A clip that remembers the last sections it found with and without parts nearby.
 */
@ApiStatus.Internal
public interface ClipSections {
	long NONE = Long.MIN_VALUE;

	long frozenLib$quietSection();

	void frozenLib$setQuietSection(long section);

	long frozenLib$busySection();

	void frozenLib$setBusySection(long section);

	default void frozenLib$forgetSections() {
		this.frozenLib$setQuietSection(NONE);
		this.frozenLib$setBusySection(NONE);
	}
}
