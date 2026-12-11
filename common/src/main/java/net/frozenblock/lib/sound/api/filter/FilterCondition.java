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

package net.frozenblock.lib.sound.api.filter;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.frozenblock.lib.block.impl.waterlike.WaterLikeType;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

/**
 * The condition of an audio filter file, tested at the listener or at the sound.
 */
public sealed interface FilterCondition {
	Codec<FilterCondition> CODEC = Codec.recursive("audio filter condition", FilterCondition::codec);

	Kind kind();

	private static Codec<FilterCondition> codec(Codec<FilterCondition> self) {
		final Codec<List<FilterCondition>> terms = FormatCodecs.nonEmptyList(self.listOf());
		final MapCodec<AllOf> allOf = terms.fieldOf("terms").xmap(AllOf::new, AllOf::terms);
		final MapCodec<AnyOf> anyOf = terms.fieldOf("terms").xmap(AnyOf::new, AnyOf::terms);
		final MapCodec<Not> not = self.fieldOf("term").xmap(Not::new, Not::term);
		return Kind.CODEC.dispatch("type", FilterCondition::kind, kind -> switch (kind) {
			case FLUID -> FluidIs.CODEC;
			case WATER_LIKE -> WaterLikeIs.CODEC;
			case BLOCK -> BlockIs.CODEC;
			case BIOME -> BiomeIs.CODEC;
			case DIMENSION -> DimensionIs.CODEC;
			case WEATHER -> Weather.CODEC;
			case SKY_LIGHT -> SkyLight.CODEC;
			case ALL_OF -> allOf;
			case ANY_OF -> anyOf;
			case NOT -> not;
		});
	}

	private static <T, E> Codec<Either<TagKey<T>, E>> tagOrElement(Codec<TagKey<T>> tag, Codec<E> element) {
		final Codec<Either<TagKey<T>, E>> tags = tag.xmap(Either::left, either -> either.left().orElseThrow());
		final Codec<Either<TagKey<T>, E>> elements = element.xmap(Either::right, either -> either.right().orElseThrow());
		return FormatCodecs.byInput(
			input -> input.asString().result().filter(name -> name.startsWith("#")).isPresent() ? tags : elements,
			either -> either.left().isPresent() ? tags : elements
		);
	}

	enum Kind implements StringRepresentable {
		FLUID("fluid"),
		WATER_LIKE("water_like"),
		BLOCK("block"),
		BIOME("biome"),
		DIMENSION("dimension"),
		WEATHER("weather"),
		SKY_LIGHT("sky_light"),
		ALL_OF("all_of"),
		ANY_OF("any_of"),
		NOT("not");

		private static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
		private final String name;

		Kind(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	record FluidIs(Either<TagKey<Fluid>, Fluid> fluid) implements FilterCondition {
		private static final MapCodec<FluidIs> CODEC = tagOrElement(TagKey.hashedCodec(Registries.FLUID), BuiltInRegistries.FLUID.byNameCodec())
			.fieldOf("fluid")
			.xmap(FluidIs::new, FluidIs::fluid);

		@Override
		public Kind kind() {
			return Kind.FLUID;
		}
	}

	record WaterLikeIs(ResourceKey<WaterLikeType> type) implements FilterCondition {
		private static final MapCodec<WaterLikeIs> CODEC = ResourceKey.codec(FrozenLibRegistries.WATER_LIKE_TYPE)
			.fieldOf("water_like_type")
			.xmap(WaterLikeIs::new, WaterLikeIs::type);

		@Override
		public Kind kind() {
			return Kind.WATER_LIKE;
		}
	}

	record BlockIs(Either<TagKey<Block>, Block> block) implements FilterCondition {
		private static final MapCodec<BlockIs> CODEC = tagOrElement(TagKey.hashedCodec(Registries.BLOCK), BuiltInRegistries.BLOCK.byNameCodec())
			.fieldOf("block")
			.xmap(BlockIs::new, BlockIs::block);

		@Override
		public Kind kind() {
			return Kind.BLOCK;
		}
	}

	record BiomeIs(Either<TagKey<Biome>, ResourceKey<Biome>> biome) implements FilterCondition {
		private static final MapCodec<BiomeIs> CODEC = tagOrElement(TagKey.hashedCodec(Registries.BIOME), ResourceKey.codec(Registries.BIOME))
			.fieldOf("biome")
			.xmap(BiomeIs::new, BiomeIs::biome);

		@Override
		public Kind kind() {
			return Kind.BIOME;
		}
	}

	record DimensionIs(ResourceKey<Level> dimension) implements FilterCondition {
		private static final MapCodec<DimensionIs> CODEC = Level.RESOURCE_KEY_CODEC
			.fieldOf("dimension")
			.xmap(DimensionIs::new, DimensionIs::dimension);

		@Override
		public Kind kind() {
			return Kind.DIMENSION;
		}
	}

	record Weather(Optional<Biome.Precipitation> precipitation, Optional<Boolean> thundering) implements FilterCondition {
		private static final MapCodec<Weather> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Biome.Precipitation.CODEC.optionalFieldOf("precipitation").forGetter(Weather::precipitation),
			Codec.BOOL.optionalFieldOf("thundering").forGetter(Weather::thundering)
		).apply(instance, Weather::new));

		@Override
		public Kind kind() {
			return Kind.WEATHER;
		}
	}

	record SkyLight(int min, int max) implements FilterCondition {
		private static final MapCodec<SkyLight> CODEC = FormatCodecs.checked(RecordCodecBuilder.<SkyLight>mapCodec(instance -> instance.group(
			Codec.intRange(0, 15).optionalFieldOf("min", 0).forGetter(SkyLight::min),
			Codec.intRange(0, 15).optionalFieldOf("max", 15).forGetter(SkyLight::max)
		).apply(instance, SkyLight::new)), SkyLight::check);

		@Override
		public Kind kind() {
			return Kind.SKY_LIGHT;
		}

		private static DataResult<SkyLight> check(SkyLight light) {
			if (light.min <= light.max) return DataResult.success(light);
			return DataResult.error(() -> "Sky light min " + light.min + " is above max " + light.max);
		}
	}

	record AllOf(List<FilterCondition> terms) implements FilterCondition {
		@Override
		public Kind kind() {
			return Kind.ALL_OF;
		}
	}

	record AnyOf(List<FilterCondition> terms) implements FilterCondition {
		@Override
		public Kind kind() {
			return Kind.ANY_OF;
		}
	}

	record Not(FilterCondition term) implements FilterCondition {
		@Override
		public Kind kind() {
			return Kind.NOT;
		}
	}
}
