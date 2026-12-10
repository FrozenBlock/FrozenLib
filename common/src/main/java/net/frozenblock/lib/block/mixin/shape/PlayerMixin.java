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

package net.frozenblock.lib.block.mixin.shape;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.block.impl.shape.TurnedSlides;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Player.class)
public abstract class PlayerMixin {

	@ModifyVariable(method = "canFallAtLeast", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private double frozenLib$watchFooting(double deltaX) {
		TurnedSlides.watchFooting();
		return deltaX;
	}

	@ModifyReturnValue(method = "canFallAtLeast", at = @At("RETURN"))
	private boolean frozenLib$footingOnTurnedBoxes(
		boolean falls,
		@Local(argsOnly = true, ordinal = 0) double deltaX,
		@Local(argsOnly = true, ordinal = 1) double deltaZ,
		@Local(argsOnly = true, ordinal = 2) double minHeight
	) {
		return TurnedSlides.fallsAtLeast(Player.class.cast(this), deltaX, deltaZ, minHeight, falls);
	}
}
