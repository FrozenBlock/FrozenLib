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

package net.frozenblock.lib.resource.impl;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import lombok.experimental.UtilityClass;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class FormatCodecs {

	public static <A> Codec<A> byInput(Function<Dynamic<?>, Decoder<A>> decoder, Function<A, Encoder<A>> encoder) {
		return new Codec<>() {
			@Override
			public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
				return decoder.apply(new Dynamic<>(ops, input)).decode(ops, input);
			}

			@Override
			public <T> DataResult<T> encode(A value, DynamicOps<T> ops, T prefix) {
				return encoder.apply(value).encode(value, ops, prefix);
			}
		};
	}

	public static <A, B extends A> Codec<A> upcast(Codec<B> codec, Class<B> type) {
		return codec.xmap(Function.identity(), type::cast);
	}

	public static <A> Codec<List<A>> listOrSingle(Codec<A> codec) {
		final Codec<List<A>> list = codec.listOf();
		final Codec<List<A>> single = codec.xmap(List::of, List::getFirst);
		return byInput(input -> input.asStreamOpt().isSuccess() ? list : single, value -> list);
	}

	public static <A> Codec<A> checked(Codec<A> codec, Function<A, DataResult<A>> check) {
		return checked(codec, check, Function.identity());
	}

	public static <A, B> Codec<B> checked(Codec<A> codec, Function<A, DataResult<B>> read, Function<B, A> write) {
		return new Codec<>() {
			@Override
			public <T> DataResult<Pair<B, T>> decode(DynamicOps<T> ops, T input) {
				final DataResult<Pair<A, T>> decoded = codec.decode(ops, input);
				if (decoded.isError()) return DataResult.error(decoded.error().orElseThrow().messageSupplier());
				return decoded.flatMap(pair -> read.apply(pair.getFirst()).map(value -> Pair.of(value, pair.getSecond())));
			}

			@Override
			public <T> DataResult<T> encode(B value, DynamicOps<T> ops, T prefix) {
				final A written = write.apply(value);
				return read.apply(written).flatMap(valid -> codec.encode(written, ops, prefix));
			}
		};
	}

	public static <A> Codec<List<A>> nonEmptyList(Codec<List<A>> codec) {
		return checked(codec, list -> list.isEmpty() ? DataResult.error(() -> "List must have contents") : DataResult.success(list));
	}

	public static <A> MapCodec<A> checked(MapCodec<A> codec, Function<A, DataResult<A>> check) {
		return new MapCodec<>() {
			@Override
			public <T> Stream<T> keys(DynamicOps<T> ops) {
				return codec.keys(ops);
			}

			@Override
			public <T> DataResult<A> decode(DynamicOps<T> ops, MapLike<T> input) {
				final DataResult<A> decoded = codec.decode(ops, input);
				if (decoded.isError()) return decoded;
				return decoded.flatMap(check);
			}

			@Override
			public <T> RecordBuilder<T> encode(A value, DynamicOps<T> ops, RecordBuilder<T> prefix) {
				final DataResult<A> checked = check.apply(value);
				if (checked.isError()) return prefix.withErrorsFrom(checked);
				return codec.encode(value, ops, prefix);
			}
		};
	}

	public static Optional<StatePropertiesPredicate> predicate(StatePropertiesPredicate.Builder state) {
		final StatePropertiesPredicate predicate = state.build();
		return predicate.properties().isEmpty() ? Optional.empty() : Optional.of(predicate);
	}
}
