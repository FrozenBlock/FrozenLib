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

package net.frozenblock.lib.embedding.mixin.chunk.storage;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.frozenblock.lib.embedding.impl.datafix.EmbedDataFix;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SimpleRegionStorage.class)
public abstract class SimpleRegionStorageMixin {
	@Shadow
	@Final
	private DataFixTypes dataFixType;

	@WrapMethod(method = "upgradeChunkTag(Lnet/minecraft/nbt/CompoundTag;ILnet/minecraft/nbt/CompoundTag;I)Lnet/minecraft/nbt/CompoundTag;")
	private CompoundTag frozenLib$upgradeEmbeds(
		CompoundTag chunkTag,
		int defaultVersion,
		CompoundTag dataFixContextTag,
		int targetVersion,
		Operation<CompoundTag> original
	) {
		if (this.dataFixType != DataFixTypes.CHUNK) return original.call(chunkTag, defaultVersion, dataFixContextTag, targetVersion);

		final int version = NbtUtils.getDataVersion(chunkTag, defaultVersion);
		final EmbedDataFix.Saved saved = version < targetVersion ? EmbedDataFix.save(chunkTag) : null;
		final CompoundTag upgraded = original.call(chunkTag, defaultVersion, dataFixContextTag, targetVersion);
		if (saved != null) EmbedDataFix.restore(upgraded, saved, version, targetVersion);
		return upgraded;
	}
}
