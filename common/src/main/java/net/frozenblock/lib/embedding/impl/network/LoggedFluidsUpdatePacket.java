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

import it.unimi.dsi.fastutil.shorts.ShortSet;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidSection;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record LoggedFluidsUpdatePacket(long sectionPos, short[] positions, FluidState[] fluids, FluidState[][] sides) implements CustomPacketPayload {
	public static final Type<LoggedFluidsUpdatePacket> PACKET_TYPE = new Type<>(FrozenLibConstants.id("logged_fluids_update"));
	public static final StreamCodec<RegistryFriendlyByteBuf, LoggedFluidsUpdatePacket> STREAM_CODEC = StreamCodec.ofMember(
		LoggedFluidsUpdatePacket::write,
		LoggedFluidsUpdatePacket::create
	);

	public static LoggedFluidsUpdatePacket of(Level level, BlockPos pos) {
		final LevelChunkSection section = level.getChunkAt(pos).getSection(level.getSectionIndex(pos.getY()));
		return of(SectionPos.of(pos), ShortSet.of(SectionPos.sectionRelativePos(pos)), section);
	}

	public static LoggedFluidsUpdatePacket of(SectionPos sectionPos, ShortSet changed, LevelChunkSection section) {
		final LoggedFluidSection logged = LoggedFluidStorage.of(section);
		final short[] positions = changed.toShortArray();
		final FluidState[] fluids = new FluidState[positions.length];
		final FluidState[][] sides = new FluidState[positions.length][];
		for (int i = 0; i < positions.length; i++) {
			final short pos = positions[i];
			final int x = SectionPos.sectionRelativeX(pos);
			final int y = SectionPos.sectionRelativeY(pos);
			final int z = SectionPos.sectionRelativeZ(pos);
			fluids[i] = logged.frozenLib$getLoggedFluid(x, y, z);
			sides[i] = logged.frozenLib$getSides(x, y, z);
		}
		return new LoggedFluidsUpdatePacket(sectionPos.asLong(), positions, fluids, sides);
	}

	public static LoggedFluidsUpdatePacket create(RegistryFriendlyByteBuf buf) {
		final long sectionPos = buf.readLong();
		final int count = EmbedPacketBounds.read(buf, EmbedPacketBounds.TILES);
		final short[] positions = new short[count];
		final FluidState[] fluids = new FluidState[count];
		final FluidState[][] sides = new FluidState[count][];
		for (int i = 0; i < count; i++) {
			positions[i] = EmbedPacketBounds.readTile(buf);
			final FluidState fluid = Fluid.FLUID_STATE_REGISTRY.byId(buf.readVarInt());
			fluids[i] = fluid == null ? LoggedFluidStorage.getEmptyState() : fluid;
			sides[i] = LoggedFluidStorage.readSides(buf);
		}
		return new LoggedFluidsUpdatePacket(sectionPos, positions, fluids, sides);
	}

	public void write(RegistryFriendlyByteBuf buf) {
		buf.writeLong(this.sectionPos);
		buf.writeVarInt(this.positions.length);
		for (int i = 0; i < this.positions.length; i++) {
			buf.writeShort(this.positions[i]);
			buf.writeVarInt(Fluid.FLUID_STATE_REGISTRY.getId(this.fluids[i]));
			LoggedFluidStorage.writeSides(buf, this.sides[i]);
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return PACKET_TYPE;
	}
}
