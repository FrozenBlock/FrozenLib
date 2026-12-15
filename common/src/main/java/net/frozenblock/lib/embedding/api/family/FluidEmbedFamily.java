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
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

public record FluidEmbedFamily(
	HolderSet<Fluid> members,
	Embeds embeds,
	EmbedGrant encases
) implements EmbedFamily {
	public static final MapCodec<FluidEmbedFamily> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		RegistryCodecs.holderSet(Registries.FLUID).fieldOf("members").forGetter(FluidEmbedFamily::members),
		Embeds.CODEC.optionalFieldOf("embeds", Embeds.EMPTY).forGetter(FluidEmbedFamily::embeds),
		EmbedGrant.CODEC.optionalFieldOf("encases", EmbedGrant.ALLOWS_NONE).forGetter(FluidEmbedFamily::encases)
	).apply(instance, FluidEmbedFamily::new));

	@Override
	public MapCodec<FluidEmbedFamily> codec() {
		return MAP_CODEC;
	}

	// TODO: add a builder
	public static FluidEmbedFamily createWithMembers(HolderSet<Fluid> members) {
		return new FluidEmbedFamily(
			members,
			Embeds.EMPTY,
			EmbedGrant.ALLOWS_NONE
		);
	}

	/**
	 * Vanilla's conversions of this fluid also encase every block that holds it natively.
	 */
	public FluidEmbedFamily encasesNative() {
		return this.withEncases(EmbedGrant.ALLOWS_ANY);
	}

	private FluidEmbedFamily withEmbeds(Embeds embeds) {
		return new FluidEmbedFamily(this.members, embeds, this.encases);
	}

	private FluidEmbedFamily withEncases(EmbedGrant grant) {
		return new FluidEmbedFamily(this.members, this.embeds, grant);
	}

	public record Embeds(HolderSet<Block> in, HolderSet<Block> flowsThrough, HolderSet<Block> deniedBlocks) {
		private static final Embeds EMPTY = new Embeds(HolderSet.empty(), HolderSet.empty(), HolderSet.empty());
		private static final Codec<Embeds> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			RegistryCodecs.holderSet(Registries.BLOCK).optionalFieldOf("in", HolderSet.empty()).forGetter(Embeds::in),
			RegistryCodecs.holderSet(Registries.BLOCK).optionalFieldOf("flows_through", HolderSet.empty()).forGetter(Embeds::flowsThrough),
			RegistryCodecs.holderSet(Registries.BLOCK).optionalFieldOf("denied_blocks", HolderSet.empty()).forGetter(Embeds::deniedBlocks)
		).apply(instance, Embeds::new));
	}
}
