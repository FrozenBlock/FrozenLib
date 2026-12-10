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

package net.frozenblock.lib.sound.client.impl.filter;

import java.util.Arrays;
import java.util.List;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public final class SourceFilter {
	final SoundInstance instance;
	final ChannelAccess.ChannelHandle handle;
	final List<AudioFilterLoader.Entry> entries;
	final SoundSource category;
	final Identifier sound;
	final int[] listener;
	final int[] source;
	final int[] pending;
	final GainFade fade = new GainFade();
	boolean tested;
	boolean moving;
	boolean fromViewer;
	boolean near;
	boolean inFluid;
	boolean pendingNear;
	boolean waiting;
	boolean fresh;
	long block;
	private volatile long published;

	SourceFilter(SoundInstance instance, ChannelAccess.ChannelHandle handle, AudioFilterLoader.Loaded files) {
		this.instance = instance;
		this.handle = handle;
		this.entries = files.entries();
		this.category = instance.getSource();
		this.sound = instance.getIdentifier();
		this.listener = new int[files.slots()];
		this.source = new int[files.slots()];
		this.pending = new int[files.slots()];
		Arrays.fill(this.source, -1);
	}

	public long published() {
		return this.published;
	}

	boolean publish() {
		final long packed = this.fade.packed();
		if (packed == this.published) return false;
		this.published = packed;
		return true;
	}
}
