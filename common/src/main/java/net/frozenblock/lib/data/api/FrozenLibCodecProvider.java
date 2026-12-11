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

package net.frozenblock.lib.data.api;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;

/**
 * Writes the files of one format with its codec. Each file is read back with the same codec first, and the run fails on any the
 * game could not read.
 */
public abstract class FrozenLibCodecProvider<T> implements DataProvider {
	private final PackOutput.PathProvider paths;
	private final CompletableFuture<HolderLookup.Provider> registries;
	private final Codec<T> codec;

	protected FrozenLibCodecProvider(
		PackOutput output,
		CompletableFuture<HolderLookup.Provider> registries,
		PackOutput.Target target,
		String directory,
		Codec<T> codec
	) {
		this.paths = output.createPathProvider(target, directory);
		this.registries = registries;
		this.codec = codec;
	}

	protected abstract void generate(HolderLookup.Provider registries, BiConsumer<Identifier, T> files);

	@Override
	public final CompletableFuture<?> run(CachedOutput output) {
		return this.registries.thenCompose(registries -> {
			final Map<Identifier, T> files = new LinkedHashMap<>();
			this.generate(registries, (id, file) -> {
				if (files.putIfAbsent(id, file) != null) throw new IllegalArgumentException(this.getName() + " has two files named " + id);
			});

			final RegistryOps<JsonElement> ops = registries.createSerializationContext(JsonOps.INSTANCE);
			final Map<Identifier, JsonElement> written = new LinkedHashMap<>();
			final List<String> problems = new ArrayList<>();
			files.forEach((id, file) -> this.codec.encodeStart(ops, file)
				.flatMap(json -> this.codec.parse(ops, json).map(read -> json))
				.ifSuccess(json -> written.put(id, json))
				.ifError(error -> problems.add(id + ": " + error.message())));
			if (!problems.isEmpty()) {
				return CompletableFuture.failedFuture(new IllegalStateException(this.getName() + ":\n" + String.join("\n", problems)));
			}

			final List<CompletableFuture<?>> saved = new ArrayList<>(written.size());
			written.forEach((id, json) -> saved.add(DataProvider.saveStable(output, json, this.paths.json(id))));
			return CompletableFuture.allOf(saved.toArray(CompletableFuture[]::new));
		});
	}
}
