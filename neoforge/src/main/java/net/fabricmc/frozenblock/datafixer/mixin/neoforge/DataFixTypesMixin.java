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

package net.fabricmc.frozenblock.datafixer.mixin.neoforge;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import java.util.Optional;
import net.fabricmc.frozenblock.datafixer.impl.FabricDataFixesInternals;
import net.fabricmc.frozenblock.datafixer.impl.RegionUpgradeGuard;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DataFixTypes.class)
public class DataFixTypesMixin {

	@Shadow
	@Final
	public DSL.TypeReference type;

	@ModifyReturnValue(
		method = "update(Lcom/mojang/datafixers/DataFixer;Lcom/mojang/serialization/Dynamic;II)Lcom/mojang/serialization/Dynamic;",
		at = @At("RETURN")
	)
	private <T> Dynamic<T> frozenLib$updateWithModFixers(Dynamic<T> original, DataFixer fixerUpper) {
		if (fixerUpper != DataFixers.getDataFixer() || RegionUpgradeGuard.active()) return original;
		return FabricDataFixesInternals.get().updateWithAllFixers(this.type, original, Optional.empty());
	}
}
