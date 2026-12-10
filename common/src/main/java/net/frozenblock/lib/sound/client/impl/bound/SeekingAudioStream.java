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

package net.frozenblock.lib.sound.client.impl.bound;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.floats.FloatConsumer;
import java.io.IOException;
import java.io.InputStream;
import javax.sound.sampled.AudioFormat;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.sounds.FloatSampleSource;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
final class SeekingAudioStream implements FloatSampleSource {
	private final OggSeekInputStream input;
	private final JOrbisAudioStream decoder;
	private final int channels;
	@Nullable private FloatArrayList pending = new FloatArrayList();
	private long dropping = -1L;

	SeekingAudioStream(InputStream input, long seekTicks) throws IOException {
		this.input = new OggSeekInputStream(input, seekTicks);
		this.decoder = new JOrbisAudioStream(this.input);
		this.channels = this.decoder.getFormat().getChannels();
		final FloatConsumer preRoll = this::preRoll;
		// TODO: this is empty bruh
		while (this.pending.isEmpty() && this.decoder.readChunk(preRoll)) {}
	}

	private void preRoll(float sample) {
		if (this.dropping < 0L) this.dropping = this.input.dropFrames() * this.channels;
		if (this.dropping > 0L) {
			this.dropping--;
		} else {
			this.pending.add(sample);
		}
	}

	@Override
	public AudioFormat getFormat() {
		return this.decoder.getFormat();
	}

	@Override
	public boolean readChunk(FloatConsumer output) throws IOException {
		final FloatArrayList samples = this.pending;
		if (samples == null) return this.decoder.readChunk(output);
		this.pending = null;
		if (samples.isEmpty()) return this.decoder.readChunk(output);
		for (int i = 0; i < samples.size(); i++) output.accept(samples.getFloat(i));
		return true;
	}

	@Override
	public void close() throws IOException {
		this.decoder.close();
	}
}
