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

package net.frozenblock.lib.embedding.mixin.client.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.model.light.data.ArrayLightDataCache;
import net.caffeinemc.mods.sodium.client.model.light.data.LightDataAccess;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Pseudo
@Mixin(ArrayLightDataCache.class)
public abstract class ArrayLightDataCacheMixin extends LightDataAccess {

	@Unique
	private final BlockPos.MutableBlockPos frozenLib$cellPos = new BlockPos.MutableBlockPos();

	@ModifyReturnValue(method = "get(III)I", at = @At("RETURN"))
	private int frozenLib$computeFilledCells(
		int light,
		@Local(argsOnly = true, ordinal = 0) int x,
		@Local(argsOnly = true, ordinal = 1) int y,
		@Local(argsOnly = true, ordinal = 2) int z
	) {
		if (this.level instanceof CellPartRenderView view && view.frozenLib$hasContents() && view.frozenLib$isFilled(this.frozenLib$cellPos.set(x, y, z))) {
			return this.compute(x, y, z);
		}
		return light;
	}
}
