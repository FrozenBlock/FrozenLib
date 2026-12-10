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

package net.frozenblock.lib.sound.client.impl.filter;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.frozenblock.lib.block.impl.waterlike.WaterLikeType;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public sealed interface FilterCondition {
	Codec<FilterCondition> CODEC = Codec.recursive("audio filter condition", FilterCondition::codec);

	Kind kind();

	boolean test(FilterPoint point);

	int kinds();

	private static Codec<FilterCondition> codec(Codec<FilterCondition> self) {
		final Codec<List<FilterCondition>> terms = ExtraCodecs.nonEmptyList(self.listOf());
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

		public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
		private final String name;

		Kind(String name) {
			this.name = name;
		}

		public int bit() {
			return 1 << this.ordinal();
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	record FluidIs(Either<TagKey<Fluid>, Fluid> fluid) implements FilterCondition {
		static final MapCodec<FluidIs> CODEC = Codec.either(TagKey.hashedCodec(Registries.FLUID), BuiltInRegistries.FLUID.byNameCodec())
			.fieldOf("fluid")
			.xmap(FluidIs::new, FluidIs::fluid);

		@Override
		public Kind kind() {
			return Kind.FLUID;
		}

		@Override
		public boolean test(FilterPoint point) {
			final FluidState state = point.fluid();
			return !state.isEmpty() && this.fluid.map(tag -> state.is(tag), fluid -> state.is(fluid));
		}

		@Override
		public int kinds() {
			return Kind.FLUID.bit();
		}
	}

	record WaterLikeIs(ResourceKey<WaterLikeType> type) implements FilterCondition {
		static final MapCodec<WaterLikeIs> CODEC = ResourceKey.codec(FrozenLibRegistries.WATER_LIKE_TYPE)
			.fieldOf("water_like_type")
			.xmap(WaterLikeIs::new, WaterLikeIs::type);

		@Override
		public Kind kind() {
			return Kind.WATER_LIKE;
		}

		@Override
		public boolean test(FilterPoint point) {
			return this.type.equals(point.waterLike());
		}

		@Override
		public int kinds() {
			return Kind.WATER_LIKE.bit();
		}
	}

	record BlockIs(Either<TagKey<Block>, Block> block) implements FilterCondition {
		static final MapCodec<BlockIs> CODEC = Codec.either(TagKey.hashedCodec(Registries.BLOCK), BuiltInRegistries.BLOCK.byNameCodec())
			.fieldOf("block")
			.xmap(BlockIs::new, BlockIs::block);

		@Override
		public Kind kind() {
			return Kind.BLOCK;
		}

		@Override
		public boolean test(FilterPoint point) {
			final BlockState state = point.blockState();
			return this.block.map(tag -> state.is(tag), block -> state.is(block));
		}

		@Override
		public int kinds() {
			return Kind.BLOCK.bit();
		}
	}

	record BiomeIs(Either<TagKey<Biome>, ResourceKey<Biome>> biome) implements FilterCondition {
		static final MapCodec<BiomeIs> CODEC = Codec.either(TagKey.hashedCodec(Registries.BIOME), ResourceKey.codec(Registries.BIOME))
			.fieldOf("biome")
			.xmap(BiomeIs::new, BiomeIs::biome);

		@Override
		public Kind kind() {
			return Kind.BIOME;
		}

		@Override
		public boolean test(FilterPoint point) {
			final Holder<Biome> biome = point.biome();
			return this.biome.map(tag -> biome.is(tag), key -> biome.is(key));
		}

		@Override
		public int kinds() {
			return Kind.BIOME.bit();
		}
	}

	record DimensionIs(ResourceKey<Level> dimension) implements FilterCondition {
		static final MapCodec<DimensionIs> CODEC = Level.RESOURCE_KEY_CODEC
			.fieldOf("dimension")
			.xmap(DimensionIs::new, DimensionIs::dimension);

		@Override
		public Kind kind() {
			return Kind.DIMENSION;
		}

		@Override
		public boolean test(FilterPoint point) {
			return this.dimension.equals(point.level().dimension());
		}

		@Override
		public int kinds() {
			return Kind.DIMENSION.bit();
		}
	}

	record Weather(Optional<Biome.Precipitation> precipitation, Optional<Boolean> thundering) implements FilterCondition {
		static final MapCodec<Weather> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Biome.Precipitation.CODEC.optionalFieldOf("precipitation").forGetter(Weather::precipitation),
			Codec.BOOL.optionalFieldOf("thundering").forGetter(Weather::thundering)
		).apply(instance, Weather::new));

		@Override
		public Kind kind() {
			return Kind.WEATHER;
		}

		@Override
		public boolean test(FilterPoint point) {
			if (this.precipitation.isPresent() && point.precipitation() != this.precipitation.get()) return false;
			return this.thundering.isEmpty() || point.level().isThundering() == this.thundering.get();
		}

		@Override
		public int kinds() {
			return Kind.WEATHER.bit();
		}
	}

	record SkyLight(int min, int max) implements FilterCondition {
		static final MapCodec<SkyLight> CODEC = RecordCodecBuilder.<SkyLight>mapCodec(instance -> instance.group(
			Codec.intRange(0, 15).optionalFieldOf("min", 0).forGetter(SkyLight::min),
			Codec.intRange(0, 15).optionalFieldOf("max", 15).forGetter(SkyLight::max)
		).apply(instance, SkyLight::new)).validate(light -> light.min() <= light.max()
			? DataResult.success(light)
			: DataResult.error(() -> "Sky light min " + light.min() + " is above max " + light.max()));

		@Override
		public Kind kind() {
			return Kind.SKY_LIGHT;
		}

		@Override
		public boolean test(FilterPoint point) {
			final int light = point.skyLight();
			return light >= this.min && light <= this.max;
		}

		@Override
		public int kinds() {
			return Kind.SKY_LIGHT.bit();
		}
	}

	record AllOf(List<FilterCondition> terms) implements FilterCondition {
		@Override
		public Kind kind() {
			return Kind.ALL_OF;
		}

		@Override
		public boolean test(FilterPoint point) {
			for (FilterCondition term : this.terms) {
				if (!term.test(point)) return false;
			}
			return true;
		}

		@Override
		public int kinds() {
			int kinds = 0;
			for (FilterCondition term : this.terms) kinds |= term.kinds();
			return kinds;
		}
	}

	record AnyOf(List<FilterCondition> terms) implements FilterCondition {
		@Override
		public Kind kind() {
			return Kind.ANY_OF;
		}

		@Override
		public boolean test(FilterPoint point) {
			for (FilterCondition term : this.terms) {
				if (term.test(point)) return true;
			}
			return false;
		}

		@Override
		public int kinds() {
			int kinds = 0;
			for (FilterCondition term : this.terms) kinds |= term.kinds();
			return kinds;
		}
	}

	record Not(FilterCondition term) implements FilterCondition {
		@Override
		public Kind kind() {
			return Kind.NOT;
		}

		@Override
		public boolean test(FilterPoint point) {
			return !this.term.test(point);
		}

		@Override
		public int kinds() {
			return this.term.kinds();
		}
	}
}
