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

package net.frozenblock.lib.sound.impl.bound;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.networking.api.NetworkingHelper;
import net.frozenblock.lib.networking.api.PlayerLookup;
import net.frozenblock.lib.sound.api.bound.BoundSoundSettings;
import net.frozenblock.lib.sound.api.bound.EntitySongs;
import net.frozenblock.lib.sound.impl.networking.BoundSoundPacket;
import net.frozenblock.lib.sound.impl.networking.BoundSoundStopPacket;
import net.frozenblock.lib.sound.impl.networking.BoundSoundTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class JukeboxSongSync {
	private static final double LEVEL_EVENT_RANGE = 64D;

	public static void sendPlaying(ServerPlayer player, LevelChunk chunk) {
		boolean receives = false;
		for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
			if (!(blockEntity instanceof JukeboxBlockEntity jukebox)) continue;

			final JukeboxSongPlayer songPlayer = jukebox.getSongPlayer();
			final JukeboxSong song = songPlayer.getSong();
			final long elapsed = songPlayer.getTicksSinceSongStarted();
			if (song == null || elapsed >= song.lengthInTicks()) continue;

			if (!receives) {
				if (!BoundSoundServer.canReceive(player)) return;
				receives = true;
			}
			NetworkingHelper.sendToPlayer(player, createPacket(jukebox.getBlockPos(), song, elapsed));
		}
	}

	public static void started(LevelAccessor level, BlockPos pos, JukeboxSongPlayer songPlayer, JukeboxSong song) {
		if (!(level instanceof ServerLevel serverLevel) || !inLevel(serverLevel, pos, songPlayer)) return;

		BoundSoundPacket packet = null;
		for (ServerPlayer player : PlayerLookup.tracking(serverLevel, pos)) {
			if (heardLevelEvent(player, pos) || !BoundSoundServer.canReceive(player)) continue;

			if (packet == null) packet = createPacket(pos, song, 0L);
			NetworkingHelper.sendToPlayer(player, packet);
		}
	}

	public static void stopped(LevelAccessor level, BlockPos pos, JukeboxSongPlayer songPlayer) {
		if (level instanceof ServerLevel serverLevel && inLevel(serverLevel, pos, songPlayer)) sendStop(serverLevel, pos);
	}

	public static void removed(JukeboxBlockEntity jukebox) {
		if (!(jukebox.getLevel() instanceof ServerLevel level) || !jukebox.getSongPlayer().isPlaying()) return;

		final BlockPos pos = jukebox.getBlockPos();
		final LevelChunk chunk = getChunkNow(level, pos);
		if (chunk == null || chunk.getBlockEntities().get(pos) instanceof JukeboxBlockEntity other && other != jukebox) return;

		sendStop(level, pos);
	}

	private static void sendStop(ServerLevel level, BlockPos pos) {
		BoundSoundStopPacket packet = null;
		for (ServerPlayer player : PlayerLookup.tracking(level, pos)) {
			if (!BoundSoundServer.canReceive(player)) continue;
			if (packet == null) packet = new BoundSoundStopPacket(BoundSoundTarget.of(pos), EntitySongs.KEY);
			NetworkingHelper.sendToPlayer(player, packet);
		}
	}

	private static boolean inLevel(ServerLevel level, BlockPos pos, JukeboxSongPlayer songPlayer) {
		final LevelChunk chunk = getChunkNow(level, pos);
		return chunk != null && chunk.getBlockEntities().get(pos) instanceof JukeboxBlockEntity jukebox && jukebox.getSongPlayer() == songPlayer;
	}

	private static @Nullable LevelChunk getChunkNow(ServerLevel level, BlockPos pos) {
		return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
	}

	private static boolean heardLevelEvent(ServerPlayer player, BlockPos pos) {
		final double x = pos.getX() - player.getX();
		final double y = pos.getY() - player.getY();
		final double z = pos.getZ() - player.getZ();
		return x * x + y * y + z * z < LEVEL_EVENT_RANGE * LEVEL_EVENT_RANGE;
	}

	private static BoundSoundPacket createPacket(BlockPos pos, JukeboxSong song, long elapsed) {
		return new BoundSoundPacket(
			BoundSoundTarget.of(pos),
			EntitySongs.KEY,
			song.soundEvent(),
			SoundSource.RECORDS,
			BoundSoundServer.SONG_VOLUME,
			1F,
			pos.asLong(),
			BoundSoundSettings.song(song),
			elapsed
		);
	}
}
