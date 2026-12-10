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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

abstract class FrozenJsonProvider<B> implements DataProvider {
	private final PackOutput.PathProvider paths;
	private final CompletableFuture<HolderLookup.Provider> registries;
	private final Map<Identifier, B> files = new LinkedHashMap<>();

	FrozenJsonProvider(PackOutput output, PackOutput.Target target, String directory, CompletableFuture<HolderLookup.Provider> registries) {
		this.paths = output.createPathProvider(target, directory);
		this.registries = registries;
	}

	abstract void generate(HolderLookup.Provider registries);

	abstract JsonElement write(B file);

	List<String> check(Identifier id, JsonElement json) {
		return List.of();
	}

	final <T extends B> T file(Identifier id, Class<T> type, Supplier<T> create) {
		final B file = this.files.computeIfAbsent(id, key -> create.get());
		if (!type.isInstance(file)) throw new IllegalArgumentException(id + " is already another kind of file");
		return type.cast(file);
	}

	@Override
	public final CompletableFuture<?> run(CachedOutput output) {
		return this.registries.thenCompose(registries -> {
			this.files.clear();
			this.generate(registries);
			final Map<Identifier, JsonElement> written = new LinkedHashMap<>();
			final List<String> problems = new ArrayList<>();
			this.files.forEach((id, file) -> {
				try {
					final JsonElement json = this.write(file);
					problems.addAll(this.check(id, json));
					written.put(id, json);
				} catch (IllegalStateException | IllegalArgumentException exception) {
					problems.add(id + ": " + exception.getMessage());
				}
			});
			if (!problems.isEmpty()) {
				return CompletableFuture.failedFuture(new IllegalStateException(this.getName() + ":\n" + String.join("\n", problems)));
			}
			final List<CompletableFuture<?>> saved = new ArrayList<>(written.size());
			written.forEach((id, json) -> saved.add(DataProvider.saveStable(output, json, this.paths.json(id))));
			return CompletableFuture.allOf(saved.toArray(CompletableFuture[]::new));
		});
	}

	@Nullable
	static StatePropertiesPredicate build(StatePropertiesPredicate.Builder state) {
		final StatePropertiesPredicate built = state.build();
		return built.properties().isEmpty() ? null : built;
	}

	static JsonElement encode(StatePropertiesPredicate state) {
		return StatePropertiesPredicate.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow(IllegalStateException::new);
	}

	static JsonPrimitive number(double value) {
		if (value == Math.rint(value) && Math.abs(value) < 1.0E15D) return new JsonPrimitive((long) value);
		return new JsonPrimitive(value);
	}

	static JsonArray strings(Collection<String> values) {
		final JsonArray array = new JsonArray(values.size());
		for (String value : values) array.add(value);
		return array;
	}

	static JsonArray ids(Collection<Identifier> ids) {
		final JsonArray array = new JsonArray(ids.size());
		for (Identifier id : ids) array.add(id.toString());
		return array;
	}
}
