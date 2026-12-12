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

package net.frozenblock.lib.embedding.mixin.client.model.overlay;

import net.frozenblock.lib.embedding.impl.client.BlockCulling;
import net.frozenblock.lib.embedding.impl.client.BlockOverlays;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@ClientOnly
@Mixin(Block.class)
public abstract class BlockOverlayCacheMixin implements BlockOverlays.Cached, BlockCulling.Cached {

	@Unique
	@Nullable private volatile BlockOverlays.OverlayCache frozenLib$overlays;
	@Unique
	@Nullable private volatile BlockCulling.Info frozenLib$culling;

	@Unique
	@Override
	public @Nullable BlockOverlays.OverlayCache frozenLib$overlays() {
		return this.frozenLib$overlays;
	}

	@Unique
	@Override
	public void frozenLib$setOverlays(BlockOverlays.OverlayCache cache) {
		this.frozenLib$overlays = cache;
	}

	@Unique
	@Override
	public @Nullable BlockCulling.Info frozenLib$culling() {
		return this.frozenLib$culling;
	}

	@Unique
	@Override
	public void frozenLib$setCulling(BlockCulling.Info info) {
		this.frozenLib$culling = info;
	}
}
