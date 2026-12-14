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
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.frozenblock.lib.config.v2.entry.predicates.ConfigPredicate;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.embedding.api.family_old.EmbedEntry;
import net.frozenblock.lib.embedding.api.family_old.EmbedFamilyFile;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.util.StringRepresentable;

public record BlockEmbedFamily(
	boolean replace,
	Map<EmbedRole, EmbedGrant> embeds,
	Map<EmbedRole, EmbedGrant> hosts,
	Optional<WhenEncased> whenEncased,
	Optional<WhenUnsupported> whenUnsupported,
	Rendering rendering,
	Optional<String> mixCount,
	Optional<Integer> openTopLayers
) implements EmbedFamily {
	static final BlockEmbedFamily EMPTY = new BlockEmbedFamily(
		false,
		Map.of(),
		Map.of(),
		Optional.empty(),
		Optional.empty(),
		Rendering.AUTO,
		Optional.empty(),
		Optional.empty()
	);
	private static final Codec<Map<EmbedRole, EmbedGrant>> ROLES = new MapCodec<Map<EmbedRole, EmbedGrant>>() {
		@Override
		public <T> Stream<T> keys(DynamicOps<T> ops) {
			return Arrays.stream(EmbedRole.values()).map(role -> ops.createString(role.getSerializedName()));
		}

		@Override
		public <T> DataResult<Map<EmbedRole, EmbedGrant>> decode(DynamicOps<T> ops, MapLike<T> input) {
			final Map<EmbedRole, EmbedGrant> roles = new EnumMap<>(EmbedRole.class);
			for (EmbedRole role : EmbedRole.values()) {
				final T value = input.get(role.getSerializedName());
				if (value == null) continue;

				final DataResult<EmbedGrant> grant = EmbedGrant.CODEC.parse(ops, value);
				if (grant.isError()) return grant.map(failed -> roles);
				roles.put(role, grant.getOrThrow());
			}
			return DataResult.success(roles);
		}

		@Override
		public <T> RecordBuilder<T> encode(Map<EmbedRole, EmbedGrant> input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
			input.forEach((role, grant) -> prefix.add(role.getSerializedName(), grant, EmbedGrant.CODEC));
			return prefix;
		}
	}.codec();
	public static final MapCodec<BlockEmbedFamily> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		Codec.BOOL.optionalFieldOf("replace", false).forGetter(BlockEmbedFamily::replace),
		ROLES.optionalFieldOf("embeds", Map.of()).forGetter(BlockEmbedFamily::embeds),
		ROLES.optionalFieldOf("hosts", Map.of()).forGetter(BlockEmbedFamily::hosts),
		WhenEncased.CODEC.optionalFieldOf("when_encased").forGetter(BlockEmbedFamily::whenEncased),
		autoFieldOf("when_unsupported", WhenUnsupported.CODEC).forGetter(BlockEmbedFamily::whenUnsupported),
		Rendering.CODEC.optionalFieldOf("rendering", Rendering.AUTO).forGetter(BlockEmbedFamily::rendering),
		Codec.STRING.fieldOf("count").codec().optionalFieldOf("mixes").forGetter(BlockEmbedFamily::mixCount),
		Codec.intRange(1, ResolvedEmbedRules.MAX_LAYERS).optionalFieldOf("open_top_layers").forGetter(BlockEmbedFamily::openTopLayers)
	).apply(instance, BlockEmbedFamily::new));

	public BlockEmbedFamily {
		embeds = Collections.unmodifiableMap(copy(embeds));
		hosts = Collections.unmodifiableMap(copy(hosts));
	}

	@Override
	public MapCodec<BlockEmbedFamily> codec() {
		return MAP_CODEC;
	}

	/**
	 * Drops what lower packs' files give this family.
	 */
	public BlockEmbedFamily replacing() {
		return new BlockEmbedFamily(
			true, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, this.rendering, this.mixCount, this.openTopLayers
		);
	}

	public BlockEmbedFamily embeds(EmbedRole role, EmbedEntry... hosts) {
		return this.withEmbeds(role, new EmbedGrant(false, List.of(hosts), List.of()));
	}

	public BlockEmbedFamily embedsInAnything(EmbedRole role) {
		return this.withEmbeds(role, EmbedGrant.ANY);
	}

	/**
	 * The members never embed in this role into these hosts, whatever other files grant.
	 */
	public BlockEmbedFamily neverEmbeds(EmbedRole role, EmbedEntry... hosts) {
		return this.withEmbeds(role, new EmbedGrant(false, List.of(), List.of(hosts)));
	}

	/**
	 * The members take embeds of this role from these blocks, even when those blocks' families don't name them.
	 */
	public BlockEmbedFamily hosts(EmbedRole role, EmbedEntry... embeds) {
		return this.withHosts(role, new EmbedGrant(false, List.of(embeds), List.of()));
	}

	public BlockEmbedFamily hostsAnything(EmbedRole role) {
		return this.withHosts(role, EmbedGrant.ANY);
	}

	public BlockEmbedFamily neverHosts(EmbedRole role, EmbedEntry... embeds) {
		return this.withHosts(role, new EmbedGrant(false, List.of(), List.of(embeds)));
	}

	public BlockEmbedFamily whenEncased(WhenEncased value) {
		return new BlockEmbedFamily(
			this.replace, this.embeds, this.hosts, Optional.of(value), this.whenUnsupported, this.rendering, this.mixCount, this.openTopLayers
		);
	}

	public BlockEmbedFamily whenUnsupported(WhenUnsupported value) {
		return new BlockEmbedFamily(
			this.replace, this.embeds, this.hosts, this.whenEncased, Optional.of(value), this.rendering, this.mixCount, this.openTopLayers
		);
	}

	public BlockEmbedFamily renderedWhenEncased(EncasedRendering value) {
		final Rendering rendering = new Rendering(Optional.of(value), this.rendering.showsContents());
		return new BlockEmbedFamily(
			this.replace, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, rendering, this.mixCount, this.openTopLayers
		);
	}

	public BlockEmbedFamily showsContents(boolean value) {
		final Rendering rendering = new Rendering(this.rendering.whenEncased(), Optional.of(value));
		return new BlockEmbedFamily(
			this.replace, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, rendering, this.mixCount, this.openTopLayers
		);
	}

	/**
	 * The members share one tile, counted by this property of the tile's block.
	 */
	public BlockEmbedFamily mixes(Property<Integer> count) {
		final Optional<String> mixCount = Optional.of(count.getName());
		return new BlockEmbedFamily(
			this.replace, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, this.rendering, mixCount, this.openTopLayers
		);
	}

	/**
	 * How many layers the members stack on an open top, such as a fence's, from 1 to 8.
	 */
	public BlockEmbedFamily openTopLayers(int layers) {
		return new BlockEmbedFamily(
			this.replace, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, this.rendering, this.mixCount, Optional.of(layers)
		);
	}

	private BlockEmbedFamily withEmbeds(EmbedRole role, EmbedGrant grant) {
		final Map<EmbedRole, EmbedGrant> embeds = copy(this.embeds);
		embeds.merge(role, grant, EmbedGrant::and);
		return new BlockEmbedFamily(
			this.replace, embeds, this.hosts, this.whenEncased, this.whenUnsupported, this.rendering, this.mixCount, this.openTopLayers
		);
	}

	private BlockEmbedFamily withHosts(EmbedRole role, EmbedGrant grant) {
		final Map<EmbedRole, EmbedGrant> hosts = copy(this.hosts);
		hosts.merge(role, grant, EmbedGrant::and);
		return new BlockEmbedFamily(
			this.replace, this.embeds, hosts, this.whenEncased, this.whenUnsupported, this.rendering, this.mixCount, this.openTopLayers
		);
	}

	private static Map<EmbedRole, EmbedGrant> copy(Map<EmbedRole, EmbedGrant> roles) {
		final Map<EmbedRole, EmbedGrant> copy = new EnumMap<>(EmbedRole.class);
		copy.putAll(roles);
		return copy;
	}

	// TODO: what's the purpose of this
	private static <T> MapCodec<Optional<T>> autoFieldOf(String name, Codec<T> codec) {
		final Codec<Optional<T>> auto = Codec.STRING.xmap(value -> Optional.empty(), value -> "auto");
		final Codec<Optional<T>> set = codec.xmap(Optional::of, Optional::orElseThrow);

		return FormatCodecs.byInput(
			input -> input.asString().result().filter("auto"::equals).isPresent() ? auto : set,
			value -> value.isPresent() ? set : auto
		).optionalFieldOf(name, Optional.empty());
	}

	/**
	 * How the members are drawn inside a casing, and whether they show what they hold when they are the casing. Unset values,
	 * written as {@code "auto"}, are worked out from the block.
	 */
	public record Rendering(Optional<EncasedRendering> whenEncased, Optional<Boolean> showsContents) {
		private static final Rendering AUTO = new Rendering(Optional.empty(), Optional.empty());
		private static final Codec<Rendering> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			autoFieldOf("when_encased", EncasedRendering.CODEC).forGetter(Rendering::whenEncased),
			autoFieldOf("shows_contents", Codec.BOOL).forGetter(Rendering::showsContents)
		).apply(instance, Rendering::new));
	}

	public enum WhenEncased implements StringRepresentable {
		KEEP("keep"),
		BREAK("break");
		private static final Codec<WhenEncased> CODEC = StringRepresentable.fromEnum(WhenEncased::values);
		private final String name;

		WhenEncased(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum WhenUnsupported implements StringRepresentable {
		KEEP("keep"),
		BREAK("break");
		private static final Codec<WhenUnsupported> CODEC = StringRepresentable.fromEnum(WhenUnsupported::values);
		private final String name;

		WhenUnsupported(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum EncasedRendering implements StringRepresentable {
		THROUGH_CASING("through_casing"),
		INSIDE_CASING("inside_casing");
		private static final Codec<EncasedRendering> CODEC = StringRepresentable.fromEnum(EncasedRendering::values);
		private final String name;

		EncasedRendering(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}
}
