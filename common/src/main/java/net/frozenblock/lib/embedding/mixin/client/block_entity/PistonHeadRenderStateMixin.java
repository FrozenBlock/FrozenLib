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

package net.frozenblock.lib.embedding.mixin.client.block_entity;

import java.util.List;
import net.frozenblock.lib.embedding.impl.client.MovingCellRenderState;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.blockentity.state.PistonHeadRenderState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@ClientOnly
@Mixin(PistonHeadRenderState.class)
public abstract class PistonHeadRenderStateMixin implements MovingCellRenderState {

	@Unique
	@Nullable private List<MovingPart> frozenLib$movingParts;

	@Unique
	@Override
	public List<MovingPart> frozenLib$getMovingParts() {
		final List<MovingPart> parts = this.frozenLib$movingParts;
		return parts == null ? List.of() : parts;
	}

	@Unique
	@Override
	public void frozenLib$setMovingParts(List<MovingPart> parts) {
		this.frozenLib$movingParts = parts;
	}
}
