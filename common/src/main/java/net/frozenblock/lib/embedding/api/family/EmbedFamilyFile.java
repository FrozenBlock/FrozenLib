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
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * A file in {@code data/<namespace>/frozenlib/embed_family/}. Blocks join a block family through its member tag,
 * {@link net.frozenblock.lib.embedding.api.BlockEmbedFamilies#blockMembers}, and fluids join a fluid family through
 * {@link net.frozenblock.lib.embedding.api.BlockEmbedFamilies#fluidMembers}.
 * <p>
 * Every pack's file for a family is loaded, lowest pack first, and what they grant adds up; a file that sets {@code replace}
 * drops the files under it.
 */
public sealed interface EmbedFamilyFile permits EmbedFamilyFile.Block, EmbedFamilyFile.Fluid {
	Codec<EmbedFamilyFile> CODEC = Type.CODEC.dispatch("type", EmbedFamilyFile::type, Type::codec);

	static Block block() {
		return Block.EMPTY;
	}

	static Fluid fluid() {
		return Fluid.EMPTY;
	}

	Type type();

	boolean replace();

	private static <T> MapCodec<Optional<T>> autoFieldOf(String name, Codec<T> codec) {
		final Codec<Optional<T>> auto = Codec.STRING.xmap(value -> Optional.empty(), value -> "auto");
		final Codec<Optional<T>> set = codec.xmap(Optional::of, Optional::orElseThrow);
		return FormatCodecs.<Optional<T>>byInput(
			input -> input.asString().result().filter("auto"::equals).isPresent() ? auto : set,
			value -> value.isPresent() ? set : auto
		).optionalFieldOf(name, Optional.empty());
	}

	enum Type implements StringRepresentable {
		BLOCK("block"),
		FLUID("fluid");

		private static final Codec<Type> CODEC = StringRepresentable.fromEnum(Type::values);
		private final String name;

		Type(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}

		private MapCodec<? extends EmbedFamilyFile> codec() {
			return switch (this) {
				case BLOCK -> Block.CODEC;
				case FLUID -> Fluid.CODEC;
			};
		}
	}

	enum WhenEncased implements StringRepresentable {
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

	enum WhenUnsupported implements StringRepresentable {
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

	enum EncasedRendering implements StringRepresentable {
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

	/**
	 * How the members are drawn inside a casing, and whether they show what they hold when they are the casing. Unset values,
	 * written as {@code "auto"}, are worked out from the block.
	 */
	record Rendering(Optional<EncasedRendering> whenEncased, Optional<Boolean> showsContents) {
		private static final Rendering AUTO = new Rendering(Optional.empty(), Optional.empty());
		private static final Codec<Rendering> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			autoFieldOf("when_encased", EncasedRendering.CODEC).forGetter(Rendering::whenEncased),
			autoFieldOf("shows_contents", Codec.BOOL).forGetter(Rendering::showsContents)
		).apply(instance, Rendering::new));
	}

	record Block(
		boolean replace,
		Map<EmbedRole, EmbedGrant> embeds,
		Map<EmbedRole, EmbedGrant> hosts,
		Optional<WhenEncased> whenEncased,
		Optional<WhenUnsupported> whenUnsupported,
		Rendering rendering,
		Optional<String> mixCount,
		Optional<Integer> openTopLayers
	) implements EmbedFamilyFile {
		private static final Block EMPTY = new Block(
			false, Map.of(), Map.of(), Optional.empty(), Optional.empty(), Rendering.AUTO, Optional.empty(), Optional.empty()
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
		private static final MapCodec<Block> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("replace", false).forGetter(Block::replace),
			ROLES.optionalFieldOf("embeds", Map.of()).forGetter(Block::embeds),
			ROLES.optionalFieldOf("hosts", Map.of()).forGetter(Block::hosts),
			WhenEncased.CODEC.optionalFieldOf("when_encased").forGetter(Block::whenEncased),
			autoFieldOf("when_unsupported", WhenUnsupported.CODEC).forGetter(Block::whenUnsupported),
			Rendering.CODEC.optionalFieldOf("rendering", Rendering.AUTO).forGetter(Block::rendering),
			Codec.STRING.fieldOf("count").codec().optionalFieldOf("mixes").forGetter(Block::mixCount),
			Codec.intRange(1, ResolvedEmbedRules.MAX_LAYERS).optionalFieldOf("open_top_layers").forGetter(Block::openTopLayers)
		).apply(instance, Block::new));

		public Block {
			embeds = Collections.unmodifiableMap(copy(embeds));
			hosts = Collections.unmodifiableMap(copy(hosts));
		}

		@Override
		public Type type() {
			return Type.BLOCK;
		}

		/**
		 * Drops what lower packs' files give this family.
		 */
		public Block replacing() {
			return new Block(
				true, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, this.rendering, this.mixCount, this.openTopLayers
			);
		}

		public Block embeds(EmbedRole role, EmbedEntry... hosts) {
			return this.withEmbeds(role, new EmbedGrant(false, List.of(hosts), List.of()));
		}

		public Block embedsInAnything(EmbedRole role) {
			return this.withEmbeds(role, EmbedGrant.ANY);
		}

		/**
		 * The members never embed in this role into these hosts, whatever other files grant.
		 */
		public Block neverEmbeds(EmbedRole role, EmbedEntry... hosts) {
			return this.withEmbeds(role, new EmbedGrant(false, List.of(), List.of(hosts)));
		}

		/**
		 * The members take embeds of this role from these blocks, even when those blocks' families don't name them.
		 */
		public Block hosts(EmbedRole role, EmbedEntry... embeds) {
			return this.withHosts(role, new EmbedGrant(false, List.of(embeds), List.of()));
		}

		public Block hostsAnything(EmbedRole role) {
			return this.withHosts(role, EmbedGrant.ANY);
		}

		public Block neverHosts(EmbedRole role, EmbedEntry... embeds) {
			return this.withHosts(role, new EmbedGrant(false, List.of(), List.of(embeds)));
		}

		public Block whenEncased(WhenEncased value) {
			return new Block(
				this.replace, this.embeds, this.hosts, Optional.of(value), this.whenUnsupported, this.rendering, this.mixCount, this.openTopLayers
			);
		}

		public Block whenUnsupported(WhenUnsupported value) {
			return new Block(
				this.replace, this.embeds, this.hosts, this.whenEncased, Optional.of(value), this.rendering, this.mixCount, this.openTopLayers
			);
		}

		public Block renderedWhenEncased(EncasedRendering value) {
			final Rendering rendering = new Rendering(Optional.of(value), this.rendering.showsContents());
			return new Block(
				this.replace, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, rendering, this.mixCount, this.openTopLayers
			);
		}

		public Block showsContents(boolean value) {
			final Rendering rendering = new Rendering(this.rendering.whenEncased(), Optional.of(value));
			return new Block(
				this.replace, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, rendering, this.mixCount, this.openTopLayers
			);
		}

		/**
		 * The members share one tile, counted by this property of the tile's block.
		 */
		public Block mixes(Property<Integer> count) {
			final Optional<String> mixCount = Optional.of(count.getName());
			return new Block(
				this.replace, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, this.rendering, mixCount, this.openTopLayers
			);
		}

		/**
		 * How many layers the members stack on an open top, such as a fence's, from 1 to 8.
		 */
		public Block openTopLayers(int layers) {
			return new Block(
				this.replace, this.embeds, this.hosts, this.whenEncased, this.whenUnsupported, this.rendering, this.mixCount, Optional.of(layers)
			);
		}

		private Block withEmbeds(EmbedRole role, EmbedGrant grant) {
			final Map<EmbedRole, EmbedGrant> embeds = copy(this.embeds);
			embeds.merge(role, grant, EmbedGrant::and);
			return new Block(
				this.replace, embeds, this.hosts, this.whenEncased, this.whenUnsupported, this.rendering, this.mixCount, this.openTopLayers
			);
		}

		private Block withHosts(EmbedRole role, EmbedGrant grant) {
			final Map<EmbedRole, EmbedGrant> hosts = copy(this.hosts);
			hosts.merge(role, grant, EmbedGrant::and);
			return new Block(
				this.replace, this.embeds, hosts, this.whenEncased, this.whenUnsupported, this.rendering, this.mixCount, this.openTopLayers
			);
		}

		private static Map<EmbedRole, EmbedGrant> copy(Map<EmbedRole, EmbedGrant> roles) {
			final Map<EmbedRole, EmbedGrant> copy = new EnumMap<>(EmbedRole.class);
			copy.putAll(roles);
			return copy;
		}
	}

	record Fluid(boolean replace, Embeds embeds, List<Identifier> embedsLike, EmbedGrant encases) implements EmbedFamilyFile {
		private static final Fluid EMPTY = new Fluid(false, Embeds.NONE, List.of(), EmbedGrant.NONE);
		private static final Codec<List<Identifier>> FAMILIES = FormatCodecs.listOrSingle(Identifier.CODEC);
		private static final MapCodec<Fluid> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("replace", false).forGetter(Fluid::replace),
			Embeds.CODEC.optionalFieldOf("embeds", Embeds.NONE).forGetter(Fluid::embeds),
			FAMILIES.optionalFieldOf("embeds_like", List.of()).forGetter(Fluid::embedsLike),
			EmbedGrant.object("native", Codec.BOOL).optionalFieldOf("encases", EmbedGrant.NONE).forGetter(Fluid::encases)
		).apply(instance, Fluid::new));

		public Fluid {
			embedsLike = List.copyOf(embedsLike);
		}

		@Override
		public Type type() {
			return Type.FLUID;
		}

		/**
		 * Drops what lower packs' files give this family.
		 */
		public Fluid replacing() {
			return new Fluid(true, this.embeds, this.embedsLike, this.encases);
		}

		public Fluid in(EmbedEntry... blocks) {
			return this.withEmbeds(new Embeds(Util.copyAndAdd(this.embeds.in(), blocks), this.embeds.flowsThrough(), this.embeds.deny()));
		}

		public Fluid flowsThrough(EmbedEntry... blocks) {
			return this.withEmbeds(new Embeds(this.embeds.in(), Util.copyAndAdd(this.embeds.flowsThrough(), blocks), this.embeds.deny()));
		}

		/**
		 * The fluid is never held in these blocks, whatever other files grant.
		 */
		public Fluid neverIn(EmbedEntry... blocks) {
			return this.withEmbeds(new Embeds(this.embeds.in(), this.embeds.flowsThrough(), Util.copyAndAdd(this.embeds.deny(), blocks)));
		}

		/**
		 * The fluid embeds wherever the fluids of these fluid families are held, the same way.
		 */
		public Fluid embedsLike(Identifier... families) {
			return new Fluid(this.replace, this.embeds, Util.copyAndAdd(this.embedsLike, families), this.encases);
		}

		/**
		 * Vanilla's conversions of this fluid also encase every block that holds it natively.
		 */
		public Fluid encasesNative() {
			return this.withEncases(EmbedGrant.ANY);
		}

		/**
		 * Vanilla's conversions of this fluid also encase these blocks when they hold it natively.
		 */
		public Fluid encasesNative(EmbedEntry... blocks) {
			return this.withEncases(new EmbedGrant(false, List.of(blocks), List.of()));
		}

		public Fluid neverEncases(EmbedEntry... blocks) {
			return this.withEncases(new EmbedGrant(false, List.of(), List.of(blocks)));
		}

		private Fluid withEmbeds(Embeds embeds) {
			return new Fluid(this.replace, embeds, this.embedsLike, this.encases);
		}

		private Fluid withEncases(EmbedGrant grant) {
			return new Fluid(this.replace, this.embeds, this.embedsLike, this.encases.and(grant));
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
}
