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

package net.frozenblock.lib.embedding.impl.fluid;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap;
import java.util.List;
import java.util.Objects;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.impl.network.EmbedPacketBounds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class LoggedFluidStorage {
	public static final String KEY = FrozenLibConstants.string("logged_fluids");
	public static final String ENCASED_KEY = FrozenLibConstants.string("encased");
	public static final String SIDES_KEY = FrozenLibConstants.string("fluid_sides");
	public static final int MAX_SIDES = 256;
	public static final Codec<List<FluidState>> SIDES_CODEC = FluidState.CODEC.listOf();

	public static void writeSides(RegistryFriendlyByteBuf buf, Short2ObjectMap<FluidState[]> sides) {
		buf.writeVarInt(sides.size());
		for (Short2ObjectMap.Entry<FluidState[]> entry : sides.short2ObjectEntrySet()) {
			buf.writeShort(entry.getShortKey());
			writeSides(buf, entry.getValue());
		}
	}

	public static Short2ObjectMap<FluidState[]> readSideMap(RegistryFriendlyByteBuf buf) {
		final int count = EmbedPacketBounds.read(buf, EmbedPacketBounds.TILES);
		final Short2ObjectMap<FluidState[]> sides = new Short2ObjectOpenHashMap<>(count);
		for (int i = 0; i < count; i++) {
			final short pos = EmbedPacketBounds.readTile(buf);
			sides.put(pos, readSides(buf));
		}

		return sides;
	}

	public static void writeSides(RegistryFriendlyByteBuf buf, FluidState @Nullable [] sides) {
		if (sides == null) {
			buf.writeVarInt(0);
			return;
		}

		buf.writeVarInt(sides.length);
		for (FluidState side : sides) buf.writeVarInt(Fluid.FLUID_STATE_REGISTRY.getId(side));
	}

	public static FluidState @Nullable [] readSides(RegistryFriendlyByteBuf buf) {
		final int count = EmbedPacketBounds.read(buf, MAX_SIDES);
		if (count == 0) return null;

		final FluidState[] sides = new FluidState[count];
		for (int i = 0; i < count; i++) {
			final FluidState side = Fluid.FLUID_STATE_REGISTRY.byId(buf.readVarInt());
			sides[i] = side == null ? getEmptyState() : side;
		}

		return sides;
	}

	public static short pack(int x, int y, int z) {
		return (short) (x << 8 | z << 4 | y);
	}

	public static LoggedFluidSection of(ChunkAccess chunk, int blockY) {
		return of(chunk.getSection(chunk.getSectionIndex(blockY)));
	}

	public static FluidState getEmptyState() {
		return Fluids.EMPTY.defaultFluidState();
	}

	public static PalettedContainer<FluidState> createContainer() {
		return new PalettedContainer<>(getEmptyState(), Holder.STRATEGY);
	}

	public static Codec<PalettedContainer<FluidState>> codec() {
		return Holder.CODEC;
	}

	/**
	 * Throws if a container read from bad data has an unfilled palette, an empty entry or an out-of-range index.
	 */
	public static PalettedContainer<FluidState> checked(PalettedContainer<FluidState> fluids) {
		fluids.count((fluid, count) -> Objects.requireNonNull(fluid, "A logged fluid palette holds an empty entry"));
		return fluids;
	}

	public static LoggedFluidSection of(LevelChunkSection section) {
		return (LoggedFluidSection) section;
	}

	public static int emission(FluidState fluid) {
		return fluid.isEmpty() ? 0 : fluid.createLegacyBlock().getLightEmission();
	}

	public static int encasedEmission(@Nullable BlockState encased) {
		return encased != null ? encased.getLightEmission() : 0;
	}

	private static final class Holder {
		private static final Strategy<FluidState> STRATEGY = Strategy.createForBlockStates(Fluid.FLUID_STATE_REGISTRY);
		private static final Codec<PalettedContainer<FluidState>> CODEC = PalettedContainer.codecRW(FluidState.CODEC, STRATEGY, getEmptyState());
	}
}
