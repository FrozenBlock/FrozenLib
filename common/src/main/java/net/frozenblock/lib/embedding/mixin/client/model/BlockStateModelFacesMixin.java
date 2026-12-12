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

package net.frozenblock.lib.embedding.mixin.client.model;

import net.frozenblock.lib.embedding.impl.client.ModelFaces;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@ClientOnly
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateModelFacesMixin implements ModelFaces.Cached {

	@Unique
	@Nullable private volatile ModelFaces frozenLib$modelFaces;

	@Unique
	@Override
	public @Nullable ModelFaces frozenLib$modelFaces() {
		return this.frozenLib$modelFaces;
	}

	@Unique
	@Override
	public void frozenLib$setModelFaces(ModelFaces faces) {
		this.frozenLib$modelFaces = faces;
	}
}
