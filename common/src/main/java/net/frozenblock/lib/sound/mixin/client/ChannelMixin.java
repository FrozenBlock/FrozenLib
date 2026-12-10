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

package net.frozenblock.lib.sound.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import net.frozenblock.lib.sound.client.impl.filter.FilterUploader;
import net.frozenblock.lib.sound.client.impl.filter.FilteredChannel;
import net.frozenblock.lib.sound.client.impl.filter.SourceFilter;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(Channel.class)
public class ChannelMixin implements FilteredChannel {
	@Shadow
	@Final
	private int source;

	@Unique
	@Nullable private SourceFilter frozenLib$filter;
	@Unique
	private long frozenLib$uploaded;

	@Inject(method = "play", at = @At("HEAD"))
	private void frozenLib$filterFromTheStart(CallbackInfo info) {
		if (FilterUploader.available() && this.frozenLib$sync()) FilterUploader.drain();
	}

	@Unique
	@Override
	public void frozenLib$bind(SourceFilter filter) {
		this.frozenLib$filter = filter;
	}

	@Unique
	@Override
	public boolean frozenLib$sync() {
		final SourceFilter filter = this.frozenLib$filter;
		if (filter == null) return false;

		final long wanted = filter.published();
		if (wanted == this.frozenLib$uploaded) return false;

		this.frozenLib$uploaded = wanted;
		FilterUploader.upload(this.source, wanted);
		return true;
	}
}
