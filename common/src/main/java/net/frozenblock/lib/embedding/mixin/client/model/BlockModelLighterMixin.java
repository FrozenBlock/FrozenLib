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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.frozenblock.lib.embedding.impl.client.MemberLighting;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockModelLighter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(BlockModelLighter.class)
public abstract class BlockModelLighterMixin {

	// Like Sodium, light corners outside the tile as its edge.
	@ModifyExpressionValue(
		method = "prepareQuadShape",
		at = {
			@At(
				value = "INVOKE",
				target = "Lorg/joml/Vector3fc;x()F"
			),
			@At(
				value = "INVOKE",
				target = "Lorg/joml/Vector3fc;y()F"
			),
			@At(
				value = "INVOKE",
				target = "Lorg/joml/Vector3fc;z()F"
			)
		}
	)
	private float frozenLib$keepMemberInTile(float coordinate) {
		return MemberLighting.active() ? Math.clamp(coordinate, 0F, 1F) : coordinate;
	}
}
