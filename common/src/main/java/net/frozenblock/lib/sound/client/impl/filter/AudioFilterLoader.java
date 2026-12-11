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

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.event.api.events.CommonLifecycleEvents;
import net.frozenblock.lib.platform.api.resource.FrozenLibResourceLoader;
import net.frozenblock.lib.sound.api.filter.AudioFilterFile;
import net.frozenblock.lib.sound.api.filter.FilterCondition;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class AudioFilterLoader {
	public static final FileToIdConverter AUDIO_FILTER_LISTER = FileToIdConverter.json(FrozenLibConstants.MOD_ID + "/audio_filter");
	private static volatile Loaded loaded = Loaded.EMPTY;

	public static void init() {
		FrozenLibResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(FrozenLibConstants.id("audio_filter"), new Listener());
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
			if (client) loaded = loaded.withTags();
		});
	}

	public static Loaded loaded() {
		return loaded;
	}

	public static List<Entry> read(ResourceManager manager) {
		final List<Entry> found = new ArrayList<>();
		for (Map.Entry<Identifier, Resource> resource : AUDIO_FILTER_LISTER.listMatchingResources(manager).entrySet()) {
			final Identifier id = AUDIO_FILTER_LISTER.fileToId(resource.getKey());
			try (Reader reader = resource.getValue().openAsReader()) {
				AudioFilterFile.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
					.ifSuccess(data -> found.add(new Entry(id, data)))
					.ifError(error -> FrozenLibConstants.LOGGER.error(
						"Could not read audio filter {} from {}: {}",
						id,
						resource.getValue().sourcePackId(),
						error.message())
					);
			} catch (Exception exception) {
				FrozenLibConstants.LOGGER.error("Could not read audio filter {} from {}", id, resource.getValue().sourcePackId(), exception);
			}
		}
		return found;
	}

	private static int kinds(FilterCondition condition) {
		return switch (condition) {
			case FilterCondition.AllOf all -> kinds(all.terms());
			case FilterCondition.AnyOf any -> kinds(any.terms());
			case FilterCondition.Not not -> kinds(not.term());
			default -> 1 << condition.kind().ordinal();
		};
	}

	private static int kinds(List<FilterCondition> terms) {
		int kinds = 0;
		for (FilterCondition term : terms) kinds |= kinds(term);
		return kinds;
	}

	public record Entry(Identifier id, AudioFilterFile file) {}

	public static final class Loaded {
		private static final Comparator<Entry> ORDER = Comparator.<Entry, String>comparing(entry -> entry.file().slot())
			.thenComparing(Comparator.<Entry>comparingInt(entry -> entry.file().priority()).reversed())
			.thenComparing(Entry::id);
		public static final Loaded EMPTY = new Loaded(List.of());
		private final List<Entry> entries;
		private final List<Set<Identifier>> excepted;
		private final String[] slots;
		private final int[] starts;
		private final int categories;
		private final int soundKinds;

		public Loaded(List<Entry> files) {
			final List<Entry> entries = new ArrayList<>(files);
			entries.sort(ORDER);
			this.entries = List.copyOf(entries);
			this.excepted = except(this.entries);
			final List<String> slots = new ArrayList<>();
			final List<Integer> starts = new ArrayList<>();
			int categories = 0;
			int soundKinds = 0;
			for (int i = 0; i < entries.size(); i++) {
				final AudioFilterFile file = entries.get(i).file();
				if (slots.isEmpty() || !slots.getLast().equals(file.slot())) {
					slots.add(file.slot());
					starts.add(i);
				}
				categories |= file.categories();
				if (file.testedAt().atSound()) soundKinds |= kinds(file.condition());
			}
			starts.add(entries.size());
			this.slots = slots.toArray(String[]::new);
			this.starts = starts.stream().mapToInt(Integer::intValue).toArray();
			this.categories = categories;
			this.soundKinds = soundKinds;
		}

		private Loaded(Loaded loaded, List<Set<Identifier>> excepted) {
			this.entries = loaded.entries;
			this.excepted = excepted;
			this.slots = loaded.slots;
			this.starts = loaded.starts;
			this.categories = loaded.categories;
			this.soundKinds = loaded.soundKinds;
		}

		Loaded withTags() {
			return this.entries.isEmpty() ? this : new Loaded(this, except(this.entries));
		}

		public List<Entry> entries() {
			return this.entries;
		}

		public boolean isEmpty() {
			return this.entries.isEmpty();
		}

		public int slots() {
			return this.slots.length;
		}

		public String slot(int slot) {
			return this.slots[slot];
		}

		public int start(int slot) {
			return this.starts[slot];
		}

		public int end(int slot) {
			return this.starts[slot + 1];
		}

		public Identifier id(int file) {
			return this.entries.get(file).id();
		}

		public AudioFilterFile file(int file) {
			return this.entries.get(file).file();
		}

		public boolean testsSounds() {
			return this.soundKinds != 0;
		}

		public boolean testsMovingSounds() {
			return (this.soundKinds & ~(1 << FilterCondition.Kind.DIMENSION.ordinal())) != 0;
		}

		public boolean affects(int file, SoundSource category, Identifier sound) {
			return this.file(file).affects(category) && !this.excepted.get(file).contains(sound);
		}

		public boolean affectsAny(SoundSource category, Identifier sound) {
			if ((this.categories & 1 << category.ordinal()) == 0) return false;
			for (int file = 0; file < this.entries.size(); file++) {
				if (this.affects(file, category, sound)) return true;
			}
			return false;
		}

		private static List<Set<Identifier>> except(List<Entry> entries) {
			final List<Set<Identifier>> excepted = new ArrayList<>(entries.size());
			for (Entry entry : entries) {
				final Set<Identifier> sounds = new HashSet<>();
				for (ExtraCodecs.TagOrElementLocation except : entry.file().except()) {
					if (!except.tag()) {
						sounds.add(except.id());
						continue;
					}
					BuiltInRegistries.SOUND_EVENT.get(TagKey.create(Registries.SOUND_EVENT, except.id()))
						.ifPresent(tag -> tag.forEach(sound -> sounds.add(sound.value().location())));
				}
				excepted.add(Set.copyOf(sounds));
			}
			return List.copyOf(excepted);
		}
	}

	private static final class Listener extends SimplePreparableReloadListener<List<Entry>> {
		@Override
		protected List<Entry> prepare(ResourceManager manager, ProfilerFiller profiler) {
			return read(manager);
		}

		@Override
		protected void apply(List<Entry> read, ResourceManager manager, ProfilerFiller profiler) {
			loaded = new Loaded(read);
		}
	}
}
