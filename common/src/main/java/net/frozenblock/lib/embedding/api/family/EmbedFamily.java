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

package net.frozenblock.lib.embedding.api.family;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.frozenblock.lib.registry.FrozenLibBuiltInRegistries;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import java.util.function.Function;

public interface EmbedFamily {
	Codec<EmbedFamily> DIRECT_CODEC = FrozenLibBuiltInRegistries.EMBED_FAMILY_TYPE.byNameCodec().dispatch(EmbedFamily::codec, Function.identity());
	Codec<Holder<EmbedFamily>> HOLDER_CODEC = RegistryCodecs.holder(FrozenLibRegistries.EMBED_FAMILY);

	// TODO: add builders
	static BlockEmbedFamily createBlock(HolderSet<Block> members) {
		return BlockEmbedFamily.createWithMembers(members);
	}

	// TODO: add builders
	static FluidEmbedFamily createFluid(HolderSet<Fluid> members) {
		return FluidEmbedFamily.createWithMembers(members);
	}

	MapCodec<? extends EmbedFamily> codec();
}
