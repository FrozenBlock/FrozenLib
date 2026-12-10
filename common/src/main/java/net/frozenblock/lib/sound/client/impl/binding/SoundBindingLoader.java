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

package net.frozenblock.lib.sound.client.impl.binding;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.event.api.events.CommonLifecycleEvents;
import net.frozenblock.lib.platform.api.resource.FrozenLibResourceLoader;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class SoundBindingLoader {
	public static final FileToIdConverter SOUND_BINDING_LISTER = FileToIdConverter.json(FrozenLibConstants.MOD_ID + "/sound_binding");
	private static final TagEntry.Lookup<EntityType<?>> ENTITY_TYPES = lookup(
		BuiltInRegistries.ENTITY_TYPE,
		id -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null),
		Holder::value
	);
	private static final TagEntry.Lookup<Identifier> SOUND_LOOKUP = lookup(BuiltInRegistries.SOUND_EVENT, id -> id, sound -> sound.value().location());
	private static volatile List<Entry> entries = List.of();
	private static volatile Rules rules = Rules.NONE;

	public static void init() {
		FrozenLibResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(FrozenLibConstants.id("sound_binding"), new Listener());
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
			if (client) rules = resolve(entries, new ArrayList<>());
		});
	}

	public static Rules rules() {
		return rules;
	}

	public static List<Entry> read(ResourceManager manager) {
		final List<Entry> found = new ArrayList<>();
		for (Map.Entry<Identifier, net.minecraft.server.packs.resources.Resource> resource : SOUND_BINDING_LISTER.listMatchingResources(manager).entrySet()) {
			final Identifier id = SOUND_BINDING_LISTER.fileToId(resource.getKey());
			final String pack = resource.getValue().sourcePackId();
			try (Reader reader = resource.getValue().openAsReader()) {
				Resource.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
					.ifSuccess(data -> found.add(new Entry(id, pack, data)))
					.ifError(error -> FrozenLibConstants.LOGGER.error("Could not read sound binding {} from {}: {}", id, pack, error.message()));
			} catch (Exception exception) {
				FrozenLibConstants.LOGGER.error("Could not read sound binding {} from {}", id, pack, exception);
			}
		}
		return List.copyOf(found);
	}

	static Rules resolve(List<Entry> files, List<String> problems) {
		final Set<EntityType<?>> entities = new HashSet<>();
		final Set<Identifier> unboundSounds = new HashSet<>();
		for (Entry file : files) {
			for (TagEntry entry : file.resource().entities()) {
				if (!entry.build(ENTITY_TYPES, entities::add)) problems.add(file.id() + " (" + file.pack() + "): unknown entity type " + entry);
			}
			for (TagEntry entry : file.resource().unboundSounds()) entry.build(SOUND_LOOKUP, unboundSounds::add);
		}
		return new Rules(Set.copyOf(entities), Set.copyOf(unboundSounds));
	}

	private static <T, R> TagEntry.Lookup<R> lookup(Registry<T> registry, Function<Identifier, R> element, Function<Holder<T>, R> member) {
		return new TagEntry.Lookup<>() {
			@Override
			public @Nullable R element(Identifier id, boolean required) {
				return element.apply(id);
			}

			@Override
			public Collection<R> tag(Identifier id) {
				return registry.get(TagKey.create(registry.key(), id)).map(set -> set.stream().map(member).toList()).orElse(List.of());
			}
		};
	}

	public record Resource(List<TagEntry> entities, List<TagEntry> unboundSounds) {
		public static final Codec<Resource> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			TagEntry.CODEC.listOf().optionalFieldOf("entities", List.of()).forGetter(Resource::entities),
			TagEntry.CODEC.listOf().optionalFieldOf("unbound_sounds", List.of()).forGetter(Resource::unboundSounds)
		).apply(instance, Resource::new));
	}

	public record Entry(Identifier id, String pack, Resource resource) {}

	public record Rules(Set<EntityType<?>> entities, Set<Identifier> unboundSounds) implements BindingRules {
		public static final Rules NONE = new Rules(Set.of(), Set.of());

		public boolean binds() {
			return !this.entities.isEmpty();
		}

		@Override
		public boolean emits(Entity entity) {
			return this.entities.contains(entity.getType());
		}

		@Override
		public boolean unbound(SoundEvent sound) {
			return this.unboundSounds.contains(sound.location());
		}
	}

	private static final class Listener extends SimplePreparableReloadListener<List<Entry>> {

		@Override
		protected List<Entry> prepare(ResourceManager manager, ProfilerFiller profiler) {
			return read(manager);
		}

		@Override
		protected void apply(List<Entry> read, ResourceManager manager, ProfilerFiller profiler) {
			final List<String> problems = new ArrayList<>();
			entries = read;
			rules = resolve(read, problems);
			for (String problem : problems) FrozenLibConstants.LOGGER.warn("Sound binding file {}", problem);
		}
	}
}
