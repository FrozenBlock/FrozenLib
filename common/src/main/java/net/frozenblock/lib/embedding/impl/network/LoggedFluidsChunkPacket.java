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

package net.frozenblock.lib.embedding.impl.network;

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public record LoggedFluidsChunkPacket(int chunkX, int chunkZ, List<Section> sections) implements CustomPacketPayload {
	public static final Type<LoggedFluidsChunkPacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("logged_fluids_chunk"));
	public static final StreamCodec<RegistryFriendlyByteBuf, LoggedFluidsChunkPacket> STREAM_CODEC = StreamCodec.ofMember(
		LoggedFluidsChunkPacket::write,
		LoggedFluidsChunkPacket::create
	);

	public static @Nullable LoggedFluidsChunkPacket of(LevelChunk chunk) {
		List<Section> sections = null;
		final LevelChunkSection[] chunkSections = chunk.getSections();
		for (int index = 0; index < chunkSections.length; index++) {
			final PalettedContainer<FluidState> fluids = LoggedFluidStorage.of(chunkSections[index]).frozenLib$getLoggedFluids();
			if (fluids == null) continue;

			if (sections == null) sections = new ArrayList<>();
			sections.add(new Section(chunk.getSectionYFromSectionIndex(index), fluids.copy(), LoggedFluidStorage.of(chunkSections[index]).frozenLib$getSides()));
		}

		if (sections == null) return null;

		final ChunkPos pos = chunk.getPos();
		return new LoggedFluidsChunkPacket(pos.x(), pos.z(), sections);
	}

	public static LoggedFluidsChunkPacket create(RegistryFriendlyByteBuf buf) {
		final int chunkX = buf.readInt();
		final int chunkZ = buf.readInt();
		final int count = EmbedPacketBounds.read(buf, EmbedPacketBounds.SECTIONS);
		final List<Section> sections = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			final int sectionY = buf.readVarInt();
			final PalettedContainer<FluidState> fluids = LoggedFluidStorage.createContainer();
			fluids.read(buf);
			sections.add(new Section(sectionY, LoggedFluidStorage.checked(fluids), LoggedFluidStorage.readSideMap(buf)));
		}
		return new LoggedFluidsChunkPacket(chunkX, chunkZ, sections);
	}

	public void write(RegistryFriendlyByteBuf buf) {
		buf.writeInt(this.chunkX);
		buf.writeInt(this.chunkZ);
		buf.writeVarInt(this.sections.size());
		for (Section section : this.sections) {
			buf.writeVarInt(section.y());
			section.fluids().write(buf);
			LoggedFluidStorage.writeSides(buf, section.sides());
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}

	public record Section(int y, PalettedContainer<FluidState> fluids, Short2ObjectMap<FluidState[]> sides) {}
}
