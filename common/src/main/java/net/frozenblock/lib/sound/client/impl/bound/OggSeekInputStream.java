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

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import org.jetbrains.annotations.ApiStatus;
import net.minecraft.SharedConstants;

@ClientOnly
@ApiStatus.Internal
final class OggSeekInputStream extends InputStream {
	private static final int OVERLAP = 2048;
	private static final int LEAD = 576;
	private static final int HEADER_PACKETS = 3;
	private static final int HEADER_SIZE = 27;
	private static final int[] CRC = new int[256];

	static {
		for (int i = 0; i < 256; i++) {
			int remainder = i << 24;
			for (int bit = 0; bit < 8; bit++) remainder = (remainder & 0x80000000) != 0 ? (remainder << 1) ^ 0x04C11DB7 : remainder << 1;
			CRC[i] = remainder;
		}
	}

	private final InputStream in;
	private final long seekTicks;
	private final byte[] header = new byte[HEADER_SIZE];
	private final byte[] lacing = new byte[255];
	private final byte[] one = new byte[1];
	private byte[] page = new byte[8192];
	private int position;
	private int length;
	private int headerPackets;
	private int sequence;
	private long target;
	private boolean seeking;
	private boolean skipped;
	private long previousGranule;
	private long drop = -1L;

	OggSeekInputStream(InputStream in, long seekTicks) {
		this.in = in;
		this.seekTicks = Math.max(seekTicks, 0L);
	}

	long dropFrames() {
		return Math.max(this.drop, 0L);
	}

	@Override
	public int read() throws IOException {
		return this.read(this.one, 0, 1) < 0 ? -1 : this.one[0] & 0xFF;
	}

	@Override
	public int read(byte[] buffer, int offset, int count) throws IOException {
		if (count <= 0) return 0;
		if (this.position >= this.length && !this.nextPage()) return -1;

		final int read = Math.min(count, this.length - this.position);
		System.arraycopy(this.page, this.position, buffer, offset, read);
		this.position += read;
		return read;
	}

	@Override
	public void close() throws IOException {
		this.in.close();
	}

	private boolean nextPage() throws IOException {
		while (true) {
			if (!this.readFully(this.header, HEADER_SIZE)) return false;

			if (this.header[0] != 'O'
				|| this.header[1] != 'g'
				|| this.header[2] != 'g'
				|| this.header[3] != 'S'
			) throw new IOException("Lost Ogg page sync");

			final int segments = this.header[26] & 0xFF;
			if (!this.readFully(this.lacing, segments)) return false;

			int body = 0;
			for (int i = 0; i < segments; i++) body += this.lacing[i] & 0xFF;

			if (this.headerPackets < HEADER_PACKETS) {
				if (!this.readPage(segments, body)) return false;

				if (this.headerPackets == 0) this.readIdentification(segments, body);
				for (int i = 0; i < segments; i++) {
					if ((this.lacing[i] & 0xFF) < 255) this.headerPackets++;
				}
				this.sequence = this.sequence() + 1;
				return true;
			}

			final long granule = this.granule();
			boolean first = false;
			if (this.seeking) {
				if (granule == -1L || granule < this.target - OVERLAP - LEAD) {
					if (!this.skipBody(body)) return false;

					if (granule != -1L) this.previousGranule = granule;
					this.skipped = true;
					continue;
				}

				this.seeking = false;
				first = this.skipped;
				this.drop = this.skipped ? Math.max(OVERLAP, this.target - this.previousGranule - LEAD) : this.target;
			}

			if (!this.readPage(segments, body)) return false;

			if (first && (this.header[5] & 1) != 0) this.trim(segments);
			this.renumber();
			return true;
		}
	}

	private void readIdentification(int segments, int body) throws IOException {
		final int start = HEADER_SIZE + segments;
		if (body < 16
			|| this.page[start] != 1
			|| this.page[start + 1] != 'v'
			|| this.page[start + 2] != 'o'
			|| this.page[start + 3] != 'r'
			|| this.page[start + 4] != 'b'
			|| this.page[start + 5] != 'i'
			|| this.page[start + 6] != 's'
		) {
			throw new IOException("Not a Vorbis stream");
		}

		final long rate = (this.page[start + 12] & 0xFFL) | (this.page[start + 13] & 0xFFL) << 8 | (this.page[start + 14] & 0xFFL) << 16 | (this.page[start + 15] & 0xFFL) << 24;
		if (rate <= 0L) throw new IOException("Invalid Vorbis sample rate");

		this.target = this.seekTicks * rate / SharedConstants.TICKS_PER_SECOND;
		this.seeking = this.target >= OVERLAP + LEAD;
		if (!this.seeking) this.drop = this.target;
	}

	private boolean readPage(int segments, int body) throws IOException {
		final int size = HEADER_SIZE + segments + body;
		if (this.page.length < size) this.page = new byte[size];
		System.arraycopy(this.header, 0, this.page, 0, HEADER_SIZE);
		System.arraycopy(this.lacing, 0, this.page, HEADER_SIZE, segments);
		if (!this.readFully(this.page, HEADER_SIZE + segments, body)) return false;
		this.position = 0;
		this.length = size;
		return true;
	}

	private void trim(int segments) {
		int dropped = 0;
		int bytes = 0;
		while (dropped < segments) {
			final int value = this.page[HEADER_SIZE + dropped] & 0xFF;
			bytes += value;
			dropped++;
			if (value < 255) break;
		}

		final int kept = segments - dropped;
		System.arraycopy(this.page, HEADER_SIZE + dropped, this.page, HEADER_SIZE, kept);
		System.arraycopy(this.page, HEADER_SIZE + segments + bytes, this.page, HEADER_SIZE + kept, this.length - HEADER_SIZE - segments - bytes);
		this.page[5] &= ~1;
		this.page[26] = (byte) kept;
		this.length -= dropped + bytes;
	}

	private void renumber() {
		final int number = this.sequence++;
		this.page[18] = (byte) number;
		this.page[19] = (byte) (number >>> 8);
		this.page[20] = (byte) (number >>> 16);
		this.page[21] = (byte) (number >>> 24);
		this.page[22] = 0;
		this.page[23] = 0;
		this.page[24] = 0;
		this.page[25] = 0;
		int crc = 0;
		for (int i = 0; i < this.length; i++) crc = (crc << 8) ^ CRC[((crc >>> 24) & 0xFF) ^ (this.page[i] & 0xFF)];
		this.page[22] = (byte) crc;
		this.page[23] = (byte) (crc >>> 8);
		this.page[24] = (byte) (crc >>> 16);
		this.page[25] = (byte) (crc >>> 24);
	}

	private long granule() {
		long granule = 0L;
		for (int i = 13; i >= 6; i--) granule = granule << 8 | (this.header[i] & 0xFFL);
		return granule;
	}

	private int sequence() {
		return (this.header[18] & 0xFF) | (this.header[19] & 0xFF) << 8 | (this.header[20] & 0xFF) << 16 | (this.header[21] & 0xFF) << 24;
	}

	private boolean readFully(byte[] buffer, int count) throws IOException {
		return this.readFully(buffer, 0, count);
	}

	private boolean readFully(byte[] buffer, int offset, int count) throws IOException {
		while (count > 0) {
			final int read = this.in.read(buffer, offset, count);
			if (read < 0) return false;

			offset += read;
			count -= read;
		}
		return true;
	}

	private boolean skipBody(int count) throws IOException {
		try {
			this.in.skipNBytes(count);
			return true;
		} catch (EOFException exception) {
			return false;
		}
	}
}
