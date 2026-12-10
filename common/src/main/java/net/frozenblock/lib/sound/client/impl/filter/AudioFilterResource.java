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

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.lib.sound.client.api.filter.AudioFilter;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public record AudioFilterResource(
	String slot,
	int priority,
	FilterCondition condition,
	TestedAt testedAt,
	int categories,
	List<ExtraCodecs.TagOrElementLocation> except,
	AudioFilter gains,
	int fadeIn,
	int fadeOut
) {
	public static final String DEFAULT_SLOT = "default";
	public static final int ALL_CATEGORIES = (1 << SoundSource.values().length) - 1;
	private static final Codec<Float> GAIN = Codec.floatRange(0F, 1F).xmap(gain -> Math.max(gain, GainFade.MIN_GAIN), gain -> gain);
	private static final Codec<Integer> TICKS = Codec.intRange(0, 1200);
	private static final Codec<SoundSource> CATEGORY = Codec.STRING.comapFlatMap(AudioFilterResource::category, SoundSource::getName);
	private static final Codec<Integer> CATEGORIES = CATEGORY.listOf().xmap(AudioFilterResource::mask, AudioFilterResource::categoryList);
	public static final Codec<AudioFilterResource> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		ExtraCodecs.NON_EMPTY_STRING.optionalFieldOf("slot", DEFAULT_SLOT).forGetter(AudioFilterResource::slot),
		Codec.INT.optionalFieldOf("priority", 0).forGetter(AudioFilterResource::priority),
		FilterCondition.CODEC.fieldOf("condition").forGetter(AudioFilterResource::condition),
		TestedAt.CODEC.optionalFieldOf("tested_at", TestedAt.EITHER).forGetter(AudioFilterResource::testedAt),
		CATEGORIES.optionalFieldOf("categories", ALL_CATEGORIES).forGetter(AudioFilterResource::categories),
		ExtraCodecs.TAG_OR_ELEMENT_ID.listOf().optionalFieldOf("except", List.of()).forGetter(AudioFilterResource::except),
		GAIN.optionalFieldOf("gain", 1F).forGetter(file -> file.gains().gain()),
		GAIN.optionalFieldOf("gain_lf", 1F).forGetter(file -> file.gains().gainLf()),
		GAIN.optionalFieldOf("gain_hf", 1F).forGetter(file -> file.gains().gainHf()),
		TICKS.optionalFieldOf("fade_in", 5).forGetter(AudioFilterResource::fadeIn),
		TICKS.optionalFieldOf("fade_out", 8).forGetter(AudioFilterResource::fadeOut)
	).apply(instance, (slot, priority, condition, testedAt, categories, except, gain, gainLf, gainHf, fadeIn, fadeOut) ->
		new AudioFilterResource(slot, priority, condition, testedAt, categories, except, new AudioFilter(gain, gainLf, gainHf), fadeIn, fadeOut)
	));

	public boolean affects(SoundSource category) {
		return (this.categories & 1 << category.ordinal()) != 0;
	}

	private static DataResult<SoundSource> category(String name) {
		for (SoundSource source : SoundSource.values()) {
			if (source.getName().equals(name)) return DataResult.success(source);
		}
		return DataResult.error(() -> "Unknown sound category: " + name);
	}

	private static int mask(List<SoundSource> categories) {
		int mask = 0;
		for (SoundSource category : categories) mask |= 1 << category.ordinal();
		return mask;
	}

	private static List<SoundSource> categoryList(int mask) {
		final List<SoundSource> categories = new ArrayList<>();
		for (SoundSource category : SoundSource.values()) {
			if ((mask & 1 << category.ordinal()) != 0) categories.add(category);
		}
		return categories;
	}

	public enum TestedAt implements StringRepresentable {
		LISTENER("listener"),
		SOURCE("source"),
		EITHER("either");

		public static final Codec<TestedAt> CODEC = StringRepresentable.fromEnum(TestedAt::values);
		private final String name;

		TestedAt(String name) {
			this.name = name;
		}

		public boolean atListener() {
			return this != SOURCE;
		}

		public boolean atSound() {
			return this != LISTENER;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}
}
