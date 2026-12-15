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
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public record EmbedGrant(boolean any, Optional<HolderSet<Block>> allowedBlocks, Optional<HolderSet<Block>> deniedBlocks) {
	public static final EmbedGrant ALLOWS_NONE = new EmbedGrant(false, Optional.empty(), Optional.empty());
	public static final EmbedGrant ALLOWS_ANY = new EmbedGrant(true, Optional.empty(), Optional.empty());
	public static final Codec<EmbedGrant> CODEC = RecordCodecBuilder.<EmbedGrant>create(instance -> instance.group(
		Codec.BOOL.optionalFieldOf("allows_any", false).forGetter(EmbedGrant::any),
		RegistryCodecs.holderSet(Registries.BLOCK).optionalFieldOf("allowed_blocks").forGetter(EmbedGrant::allowedBlocks),
		RegistryCodecs.holderSet(Registries.BLOCK).optionalFieldOf("denied_blocks").forGetter(EmbedGrant::deniedBlocks)
	).apply(instance, EmbedGrant::new))
		.validate(embedGrant -> {
			if (embedGrant.any()) {
				if (embedGrant.allowedBlocks.isPresent()) {
					return DataResult.error(() -> "Embed grants should cannot contain an \"allows_any\" field set to true with a non-empty \"allowed_blocks\" field");
				} else if (!embedGrant.deniedBlocks.isPresent()) {
					return DataResult.success(ALLOWS_ANY);
				}
			} else if (embedGrant.allowedBlocks.isEmpty() && embedGrant.deniedBlocks.isEmpty()) return DataResult.success(ALLOWS_NONE);

			return DataResult.success(embedGrant);
		});

	public boolean test(BlockState state) {
		if (this.any) return true;
		return (this.allowedBlocks.isPresent() && state.is(this.allowedBlocks.get()))
			&& !(this.deniedBlocks.isPresent() && state.is(this.deniedBlocks.get()));
	}
}
