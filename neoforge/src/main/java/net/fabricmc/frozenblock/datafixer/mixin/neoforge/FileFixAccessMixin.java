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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import java.util.Optional;
import net.fabricmc.frozenblock.datafixer.impl.FabricDataFixesInternals;
import net.minecraft.util.filefix.access.LevelDat;
import net.minecraft.util.filefix.access.PlayerData;
import net.minecraft.util.filefix.access.SavedDataNbt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({
	LevelDat.class,
	PlayerData.class,
	SavedDataNbt.class
})
public class FileFixAccessMixin {

	@WrapOperation(
		method = "lambda$read$0(Lcom/mojang/serialization/Dynamic;)Lcom/mojang/serialization/Dynamic;",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/datafixers/DataFixer;update(Lcom/mojang/datafixers/DSL$TypeReference;Lcom/mojang/serialization/Dynamic;II)Lcom/mojang/serialization/Dynamic;"
		)
	)
	private <T> Dynamic<T> frozenLib$updateWithModFixers(
		DataFixer fixer, DSL.TypeReference type, Dynamic<T> input, int fromVersion, int toVersion, Operation<Dynamic<T>> original
	) {
		final Dynamic<T> fixed = original.call(fixer, type, input, fromVersion, toVersion);
		return FabricDataFixesInternals.get().updateWithAllFixers(type, fixed, Optional.empty());
	}
}
