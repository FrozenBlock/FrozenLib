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

import java.util.List;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.embedding.impl.EmbedSectionData;
import net.frozenblock.lib.embedding.impl.LegacyLayers;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SerializableChunkData.class)
public abstract class SerializableChunkDataMixin {

	@Shadow
	public abstract List<SerializableChunkData.SectionData> sectionData();

	@Inject(method = "copyOf", at = @At("RETURN"))
	private static void frozenLib$snapshotEmbedBlockEntities(
		ServerLevel level,
		ChunkAccess chunk,
		CallbackInfoReturnable<SerializableChunkData> info
	) {
		final ChunkAccess unwrapped = chunk instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : chunk;
		if (!(unwrapped instanceof LevelChunk levelChunk)) return;

		for (SerializableChunkData.SectionData data : info.getReturnValue().sectionData()) {
			final LevelChunkSection copy = data.chunkSection();
			if (copy == null) continue;

			final int index = levelChunk.getSectionIndexFromSectionY(data.y());
			if (index >= 0 && index < levelChunk.getSectionsCount()) EmbedBlockEntities.snapshot(levelChunk, index, copy);
		}
	}

	@Inject(method = "write", at = @At("RETURN"))
	private void frozenLib$writeEmbeds(CallbackInfoReturnable<CompoundTag> info) {
		final ListTag sectionTags = info.getReturnValue().getListOrEmpty("sections");
		for (SerializableChunkData.SectionData data : this.sectionData()) {
			final LevelChunkSection section = data.chunkSection();
			if (section == null || EmbedSectionData.isEmpty(section)) continue;

			final CompoundTag sectionTag = frozenLib$sectionTag(sectionTags, data.y());
			if (sectionTag != null) EmbedSectionData.write(sectionTag, section);
		}
	}

	@Inject(method = "parse", at = @At("HEAD"))
	private static void frozenLib$convertLegacyLayers(
		LevelHeightAccessor levelHeight,
		PalettedContainerFactory containerFactory,
		CompoundTag chunkData,
		CallbackInfoReturnable<SerializableChunkData> info
	) {
		LegacyLayers.convert(chunkData);
	}

	@Inject(method = "parse", at = @At("RETURN"))
	private static void frozenLib$readEmbeds(
		LevelHeightAccessor levelHeight,
		PalettedContainerFactory containerFactory,
		CompoundTag chunkData,
		CallbackInfoReturnable<SerializableChunkData> info
	) {
		final SerializableChunkData parsed = info.getReturnValue();
		if (parsed == null) return;

		final ListTag sectionTags = chunkData.getListOrEmpty("sections");
		for (int i = 0; i < sectionTags.size(); i++) {
			final CompoundTag sectionTag = sectionTags.getCompound(i).orElse(null);
			if (sectionTag == null || !EmbedSectionData.holdsData(sectionTag)) continue;

			final int sectionY = sectionTag.getByteOr("Y", (byte) 0);
			final LevelChunkSection section = frozenLib$section(parsed, sectionY);
			if (section != null) {
				EmbedSectionData.read(
					sectionTag,
					section,
					EmbedSectionData.where(
						chunkData.getIntOr(SerializableChunkData.X_POS_TAG, 0),
						sectionY,
						chunkData.getIntOr(SerializableChunkData.Z_POS_TAG, 0)
					)
				);
			}
		}
	}

	@Unique
	private static @Nullable CompoundTag frozenLib$sectionTag(ListTag sectionTags, int y) {
		for (int i = 0; i < sectionTags.size(); i++) {
			final CompoundTag sectionTag = sectionTags.getCompound(i).orElse(null);
			if (sectionTag != null && sectionTag.getByteOr("Y", (byte) 0) == (byte) y) return sectionTag;
		}

		return null;
	}

	@Unique
	private static @Nullable LevelChunkSection frozenLib$section(SerializableChunkData parsed, int y) {
		for (SerializableChunkData.SectionData data : parsed.sectionData()) if (data.y() == y) return data.chunkSection();
		return null;
	}
}
