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

package net.frozenblock.lib.embedding.impl;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.frozenblock.lib.embedding.api.Embed;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public record EncasedTile(BlockState state, List<Embed> parts, Optional<CompoundTag> blockEntity, Optional<CompoundTag> display) {
	public static final MapCodec<EncasedTile> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		BlockState.CODEC.fieldOf("state").forGetter(EncasedTile::state),
		CellPartStorage.LIST_CODEC.optionalFieldOf("parts", List.of()).forGetter(EncasedTile::parts),
		CompoundTag.CODEC.optionalFieldOf("block_entity").forGetter(EncasedTile::blockEntity),
		CompoundTag.CODEC.optionalFieldOf("display").forGetter(EncasedTile::display)
	).apply(instance, EncasedTile::new));
	public static final Codec<EncasedTile> CODEC = MAP_CODEC.codec();
	public static final StreamCodec<RegistryFriendlyByteBuf, EncasedTile> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY::byIdOrThrow, Block.BLOCK_STATE_REGISTRY::getIdOrThrow), EncasedTile::state,
		CellPartStorage.LIST_STREAM_CODEC, EncasedTile::parts,
		ByteBufCodecs.optional(ByteBufCodecs.COMPOUND_TAG), EncasedTile::display,
		(state, parts, display) -> new EncasedTile(state, parts, Optional.empty(), display)
	);

	public EncasedTile {
		parts = List.copyOf(parts);
		blockEntity = blockEntity.map(CompoundTag::copy);
		display = display.map(CompoundTag::copy);
	}

	public static EncasedTile of(BlockState state) {
		return new EncasedTile(state, List.of(), Optional.empty(), Optional.empty());
	}

	public EncasedTile withState(BlockState state) {
		return new EncasedTile(state, this.parts, this.blockEntity, this.display);
	}

	@Nullable
	public BlockEntity createBlockEntity(ServerLevel level, BlockPos pos) {
		if (this.blockEntity.isEmpty() || !this.state.hasBlockEntity()) return null;

		final BlockEntity entity = BlockEntity.loadStatic(pos, this.state, this.blockEntity.get().copy(), level.registryAccess());
		if (entity != null) entity.setLevel(level);
		return entity;
	}

	public void drop(ServerLevel level, BlockPos pos) {
		final BlockEntity entity = this.createBlockEntity(level, pos);
		Block.dropResources(this.state, level, pos, entity);
		if (entity != null) entity.preRemoveSideEffects(pos, this.state);
		for (Embed part : this.parts) Block.dropResources(part.state(), level, pos);
	}
}
