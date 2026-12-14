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
import net.frozenblock.lib.embedding.api.family_old.EmbedEntry;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import java.util.List;

public record FluidEmbedFamily(
	boolean replace,
	Embeds embeds,
	List<Identifier> embedsLike,
	EmbedGrant encases
) implements EmbedFamily {
	static final FluidEmbedFamily EMPTY = new FluidEmbedFamily(false, Embeds.NONE, List.of(), EmbedGrant.NONE);
	private static final Codec<List<Identifier>> FAMILIES = FormatCodecs.listOrSingle(Identifier.CODEC);
	public static final MapCodec<FluidEmbedFamily> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		Codec.BOOL.optionalFieldOf("replace", false).forGetter(FluidEmbedFamily::replace),
		Embeds.CODEC.optionalFieldOf("embeds", Embeds.NONE).forGetter(FluidEmbedFamily::embeds),
		FAMILIES.optionalFieldOf("embeds_like", List.of()).forGetter(FluidEmbedFamily::embedsLike),
		EmbedGrant.object("native", Codec.BOOL).optionalFieldOf("encases", EmbedGrant.NONE).forGetter(FluidEmbedFamily::encases)
	).apply(instance, FluidEmbedFamily::new));

	public FluidEmbedFamily {
		embedsLike = List.copyOf(embedsLike);
	}

	@Override
	public MapCodec<FluidEmbedFamily> codec() {
		return MAP_CODEC;
	}

	/**
	 * Drops what lower packs' files give this family.
	 */
	public FluidEmbedFamily replacing() {
		return new FluidEmbedFamily(true, this.embeds, this.embedsLike, this.encases);
	}

	public FluidEmbedFamily in(EmbedEntry... blocks) {
		return this.withEmbeds(new Embeds(Util.copyAndAdd(this.embeds.in(), blocks), this.embeds.flowsThrough(), this.embeds.deny()));
	}

	public FluidEmbedFamily flowsThrough(EmbedEntry... blocks) {
		return this.withEmbeds(new Embeds(this.embeds.in(), Util.copyAndAdd(this.embeds.flowsThrough(), blocks), this.embeds.deny()));
	}

	/**
	 * The fluid is never held in these blocks, whatever other files grant.
	 */
	public FluidEmbedFamily neverIn(EmbedEntry... blocks) {
		return this.withEmbeds(new Embeds(this.embeds.in(), this.embeds.flowsThrough(), Util.copyAndAdd(this.embeds.deny(), blocks)));
	}

	/**
	 * The fluid embeds wherever the fluids of these fluid families are held, the same way.
	 */
	public FluidEmbedFamily embedsLike(Identifier... families) {
		return new FluidEmbedFamily(this.replace, this.embeds, Util.copyAndAdd(this.embedsLike, families), this.encases);
	}

	/**
	 * Vanilla's conversions of this fluid also encase every block that holds it natively.
	 */
	public FluidEmbedFamily encasesNative() {
		return this.withEncases(EmbedGrant.ANY);
	}

	/**
	 * Vanilla's conversions of this fluid also encase these blocks when they hold it natively.
	 */
	public FluidEmbedFamily encasesNative(EmbedEntry... blocks) {
		return this.withEncases(new EmbedGrant(false, List.of(blocks), List.of()));
	}

	public FluidEmbedFamily neverEncases(EmbedEntry... blocks) {
		return this.withEncases(new EmbedGrant(false, List.of(), List.of(blocks)));
	}

	private FluidEmbedFamily withEmbeds(Embeds embeds) {
		return new FluidEmbedFamily(this.replace, embeds, this.embedsLike, this.encases);
	}

	private FluidEmbedFamily withEncases(EmbedGrant grant) {
		return new FluidEmbedFamily(this.replace, this.embeds, this.embedsLike, this.encases.and(grant));
	}

	public record Embeds(List<EmbedEntry> in, List<EmbedEntry> flowsThrough, List<EmbedEntry> deny) {
		private static final Embeds NONE = new Embeds(List.of(), List.of(), List.of());
		private static final Codec<Embeds> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			EmbedEntry.LIST.optionalFieldOf("in", List.of()).forGetter(Embeds::in),
			EmbedEntry.LIST.optionalFieldOf("flows_through", List.of()).forGetter(Embeds::flowsThrough),
			EmbedEntry.LIST.optionalFieldOf("deny", List.of()).forGetter(Embeds::deny)
		).apply(instance, Embeds::new));

		public Embeds {
			in = List.copyOf(in);
			flowsThrough = List.copyOf(flowsThrough);
			deny = List.copyOf(deny);
		}
	}
}
