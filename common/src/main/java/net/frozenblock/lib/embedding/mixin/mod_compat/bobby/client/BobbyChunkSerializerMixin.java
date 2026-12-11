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

package net.frozenblock.lib.embedding.mixin.mod_compat.bobby.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.function.Supplier;
import net.frozenblock.lib.embedding.impl.EmbedSectionData;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.LevelChunk;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Pseudo
@Mixin(targets = "de.johni0702.minecraft.bobby.ChunkSerializer")
public abstract class BobbyChunkSerializerMixin {

	@ModifyReturnValue(
		method = "serialize(Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/lighting/LevelLightEngine;)Lnet/minecraft/nbt/CompoundTag;",
		at = @At("RETURN"),
		require = 0
	)
	private static CompoundTag frozenLib$saveEmbeds(CompoundTag tag, @Local(argsOnly = true) LevelChunk chunk) {
		EmbedSectionData.writeSections(tag, chunk);
		return tag;
	}

	@ModifyReturnValue(
		method = "deserialize(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/Level;)Lorg/apache/commons/lang3/tuple/Pair;",
		at = @At("RETURN"),
		require = 0
	)
	private static Pair<LevelChunk, Supplier<LevelChunk>> frozenLib$loadEmbeds(
		Pair<LevelChunk, Supplier<LevelChunk>> loaded,
		@Local(argsOnly = true) CompoundTag tag
	) {
		if (loaded != null && loaded.getLeft() != null) EmbedSectionData.readSections(tag, loaded.getLeft());
		return loaded;
	}
}
