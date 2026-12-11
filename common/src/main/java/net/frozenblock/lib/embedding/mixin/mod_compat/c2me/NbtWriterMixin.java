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

package net.frozenblock.lib.embedding.mixin.mod_compat.c2me;

import net.frozenblock.lib.embedding.impl.EmbedSectionData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.ishland.c2me.rewrites.chunk_serializer.common.NbtWriter")
public abstract class NbtWriterMixin {

	@Shadow
	public abstract void putElement(String name, Tag tag);

	@Inject(method = "finishCompound", at = @At("HEAD"), require = 0)
	private void frozenLib$writeSectionEmbeds(CallbackInfo info) {
		final LevelChunkSection section = EmbedSectionData.takePending();
		if (section == null || EmbedSectionData.isEmpty(section)) return;

		final CompoundTag tag = new CompoundTag();
		EmbedSectionData.write(tag, section);
		for (String key : tag.keySet()) this.putElement(key, tag.get(key));
	}
}
