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

package net.frozenblock.lib.block.impl.clipgroup;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import org.jetbrains.annotations.Nullable;

public record ClipGroup(HolderSet<Block> blocks) {
	public static final Codec<ClipGroup> DIRECT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
		RegistryCodecs.holderSet(Registries.BLOCK).fieldOf("blocks").forGetter(ClipGroup::blocks)
	).apply(instance, ClipGroup::new));
	public static final Codec<Holder<ClipGroup>> CODEC = RegistryCodecs.holder(FrozenLibRegistries.CLIP_GROUP);
	public static final StreamCodec<RegistryFriendlyByteBuf, Holder<ClipGroup>> STREAM_CODEC = ByteBufCodecs.holderRegistry(FrozenLibRegistries.CLIP_GROUP);

	public boolean contains(BlockState state) {
		return state.is(this.blocks);
	}

	public static void start(BlockGetter level, ClipContext context) {
		final ClipGroupContext groups = (ClipGroupContext) context;
		groups.frozenLib$startInGroups(null);
		if (!(context.collisionContext instanceof EntityCollisionContext entityContext)) return;

		final Entity entity = entityContext.getEntity();
		if (entity == null) return;

		final Registry<ClipGroup> registry = entity.registryAccess().lookupOrThrow(FrozenLibRegistries.CLIP_GROUP);
		if (registry.size() == 0) return;

		final BlockPos start = BlockPos.containing(context.getFrom());
		final BlockState startState = level.getBlockState(start);
		ClipGroup[] joined = join(registry, startState);
		if (joined == null && EmbedRulesImpl.mayHoldContent(startState)) {
			final BlockState filler = EmbeddedBlocksImpl.getFillerPartState(level, start);
			if (filler != null) joined = join(registry, filler);
		}

		groups.frozenLib$startInGroups(joined);
	}

	private static ClipGroup @Nullable [] join(Registry<ClipGroup> groups, BlockState eyeState) {
		List<ClipGroup> joined = null;
		for (int id = 0, size = groups.size(); id < size; id++) {
			final ClipGroup group = groups.byId(id);
			if (group == null || !group.contains(eyeState)) continue;

			if (joined == null) joined = new ArrayList<>(1);
			joined.add(group);
		}

		return joined == null ? null : joined.toArray(ClipGroup[]::new);
	}
}
