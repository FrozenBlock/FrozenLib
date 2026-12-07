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

package net.frozenblock.lib.renderer.shader;

import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;

/**
 * A helper Default Uniform interface, that takes {@link GameRenderState} as a parameter directly when updating.
 * <p>
 * Should be attached to the {@link GameRenderer}
 */
@ClientOnly
public interface FrozenLibDefaultUniform extends AutoCloseable {
	/**
	 * Updates the values of the uniform.
	 * @param gameRenderState The current {@link GameRenderState}.
	 */
	void update(GameRenderState gameRenderState);
}
