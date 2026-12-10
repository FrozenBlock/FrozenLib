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
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.BlockEmbedFamilies;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.impl.family.EmbedFamilyData;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/**
 * Writes embed family files to {@code data/<namespace>/frozenlib/embed_family/}.
 * Blocks join a family through its member tag, {@link BlockEmbedFamilies#blockMembers}.
 */
public abstract class EmbedFamilyProvider extends FrozenLibJsonProvidewr<Object> {

	protected EmbedFamilyProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, PackOutput.Target.DATA_PACK, FrozenLibConstants.MOD_ID + "/embed_family", registries);
	}

	protected abstract void addFamilies(HolderLookup.Provider registries);

	protected final BlockFamily blockFamily(Identifier id) {
		return this.file(id, BlockFamily.class, BlockFamily::new);
	}

	protected final FluidFamily fluidFamily(Identifier id) {
		return this.file(id, FluidFamily.class, FluidFamily::new);
	}

	@Override
	public String getName() {
		return "Embed families";
	}

	@Override
	final void generate(HolderLookup.Provider registries) {
		this.addFamilies(registries);
	}

	@Override
	final JsonElement write(Object file) {
		return file instanceof BlockFamily block ? block.toJson() : ((FluidFamily) file).toJson();
	}

	@Override
	final List<String> check(Identifier id, JsonElement json) {
		return EmbedFamilyData.check(new EmbedFamilyData.Source(id, "datagen", json.toString()));
	}

	private static JsonArray entries(List<Entry> entries) {
		final JsonArray array = new JsonArray(entries.size());
		for (Entry entry : entries) array.add(entry.toJson());
		return array;
	}

	private static String name(Enum<?> value) {
		return value.name().toLowerCase(Locale.ROOT);
	}

	public static final class Entry {
		private final String value;
		private final boolean required;

		private Entry(String value, boolean required) {
			this.value = value;
			this.required = required;
		}

		public static Entry block(Block block) {
			return new Entry(BlockList.id(block), true);
		}

		public static Entry block(ResourceKey<Block> block) {
			return new Entry(block.identifier().toString(), true);
		}

		public static Entry tag(TagKey<Block> tag) {
			return new Entry("#" + tag.location(), true);
		}

		public static Entry family(Identifier family) {
			return new Entry("@" + family, true);
		}

		/**
		 * @param name a selector registered with {@link net.frozenblock.lib.embedding.api.EmbedSelectors}
		 */
		public static Entry selector(String name) {
			return new Entry("$" + name, true);
		}

		/**
		 * @return this entry, skipped without a problem when what it names doesn't exist
		 */
		public Entry optional() {
			return new Entry(this.value, false);
		}

		private JsonElement toJson() {
			if (this.required) return new JsonPrimitive(this.value);
			final JsonObject object = new JsonObject();
			object.addProperty("id", this.value);
			object.addProperty("required", false);
			return object;
		}
	}

	public enum WhenEncased {
		KEEP,
		BREAK
	}

	public enum WhenUnsupported {
		AUTO,
		KEEP,
		BREAK
	}

	public enum EncasedRendering {
		AUTO,
		THROUGH_CASING,
		INSIDE_CASING
	}

	public enum ShowsContents {
		AUTO,
		SHOWN,
		HIDDEN
	}

	public static final class BlockFamily {
		private final Map<EmbedRole, Grant> embeds = new EnumMap<>(EmbedRole.class);
		private final Map<EmbedRole, Grant> hosts = new EnumMap<>(EmbedRole.class);
		private boolean replace;
		@Nullable private WhenEncased whenEncased;
		@Nullable private WhenUnsupported whenUnsupported;
		@Nullable private EncasedRendering rendering;
		@Nullable private ShowsContents showsContents;
		@Nullable private String mixCount;
		@Nullable private Integer openTopLayers;

		private BlockFamily() {}

		/**
		 * Drops what lower packs' files give this family.
		 */
		public BlockFamily replace() {
			this.replace = true;
			return this;
		}

		public BlockFamily embeds(EmbedRole role, Entry... hosts) {
			this.embeds.computeIfAbsent(role, key -> new Grant()).allow(hosts);
			return this;
		}

		public BlockFamily embedsInAnything(EmbedRole role) {
			this.embeds.computeIfAbsent(role, key -> new Grant()).any = true;
			return this;
		}

		/**
		 * The members never embed in this role into these hosts, whatever other files grant.
		 */
		public BlockFamily neverEmbeds(EmbedRole role, Entry... hosts) {
			this.embeds.computeIfAbsent(role, key -> new Grant()).deny(hosts);
			return this;
		}

		/**
		 * The members take embeds of this role from these blocks, even when those blocks' families don't name them.
		 */
		public BlockFamily hosts(EmbedRole role, Entry... embeds) {
			this.hosts.computeIfAbsent(role, key -> new Grant()).allow(embeds);
			return this;
		}

		public BlockFamily hostsAnything(EmbedRole role) {
			this.hosts.computeIfAbsent(role, key -> new Grant()).any = true;
			return this;
		}

		public BlockFamily neverHosts(EmbedRole role, Entry... embeds) {
			this.hosts.computeIfAbsent(role, key -> new Grant()).deny(embeds);
			return this;
		}

		public BlockFamily whenEncased(WhenEncased value) {
			this.whenEncased = value;
			return this;
		}

		public BlockFamily whenUnsupported(WhenUnsupported value) {
			this.whenUnsupported = value;
			return this;
		}

		public BlockFamily renderedWhenEncased(EncasedRendering value) {
			this.rendering = value;
			return this;
		}

		public BlockFamily showsContents(ShowsContents value) {
			this.showsContents = value;
			return this;
		}

		/**
		 * The members share one tile, counted by this property of the tile's block.
		 */
		public BlockFamily mixes(Property<Integer> count) {
			this.mixCount = count.getName();
			return this;
		}

		/**
		 * How many layers the members stack on an open top, such as a fence's, from 1 to 8.
		 */
		public BlockFamily openTopLayers(int layers) {
			if (layers < 1 || layers > 8) throw new IllegalArgumentException("open_top_layers must be from 1 to 8, not " + layers);
			this.openTopLayers = layers;
			return this;
		}

		private JsonObject toJson() {
			final JsonObject json = new JsonObject();
			json.addProperty("type", "block");
			if (this.replace) json.addProperty("replace", true);
			if (!this.embeds.isEmpty()) json.add("embeds", grants(this.embeds));
			if (!this.hosts.isEmpty()) json.add("hosts", grants(this.hosts));
			if (this.whenEncased != null) json.addProperty("when_encased", name(this.whenEncased));
			if (this.whenUnsupported != null) json.addProperty("when_unsupported", name(this.whenUnsupported));
			if (this.rendering != null || this.showsContents != null) {
				final JsonObject rendering = new JsonObject();
				if (this.rendering != null) rendering.addProperty("when_encased", name(this.rendering));
				if (this.showsContents != null) {
					rendering.add("shows_contents", switch (this.showsContents) {
						case AUTO -> new JsonPrimitive("auto");
						case SHOWN -> new JsonPrimitive(true);
						case HIDDEN -> new JsonPrimitive(false);
					});
				}
				json.add("rendering", rendering);
			}
			if (this.mixCount != null) {
				final JsonObject mixes = new JsonObject();
				mixes.addProperty("count", this.mixCount);
				json.add("mixes", mixes);
			}
			if (this.openTopLayers != null) json.addProperty("open_top_layers", this.openTopLayers);
			return json;
		}

		private static JsonObject grants(Map<EmbedRole, Grant> grants) {
			final JsonObject json = new JsonObject();
			grants.forEach((role, grant) -> json.add(role.getSerializedName(), grant.toJson()));
			return json;
		}
	}

	public static final class FluidFamily {
		private final List<Entry> in = new ArrayList<>();
		private final List<Entry> flowsThrough = new ArrayList<>();
		private final List<Entry> deny = new ArrayList<>();
		private final List<Identifier> embedsLike = new ArrayList<>();
		private final List<Entry> encasesNative = new ArrayList<>();
		private final List<Entry> encasesDeny = new ArrayList<>();
		private boolean replace;
		private boolean encasesAllNative;

		private FluidFamily() {}

		/**
		 * Drops what lower packs' files give this family.
		 */
		public FluidFamily replace() {
			this.replace = true;
			return this;
		}

		public FluidFamily in(Entry... blocks) {
			Collections.addAll(this.in, blocks);
			return this;
		}

		public FluidFamily flowsThrough(Entry... blocks) {
			Collections.addAll(this.flowsThrough, blocks);
			return this;
		}

		/**
		 * The fluid is never held in these blocks, whatever other files grant.
		 */
		public FluidFamily neverIn(Entry... blocks) {
			Collections.addAll(this.deny, blocks);
			return this;
		}

		/**
		 * The fluid embeds wherever the fluids of these fluid families are held, the same way.
		 */
		public FluidFamily embedsLike(Identifier... families) {
			Collections.addAll(this.embedsLike, families);
			return this;
		}

		/**
		 * Vanilla's conversions of this fluid also encase every block that holds it natively.
		 */
		public FluidFamily encasesNative() {
			this.encasesAllNative = true;
			return this;
		}

		/**
		 * Vanilla's conversions of this fluid also encase these blocks when they hold it natively.
		 */
		public FluidFamily encasesNative(Entry... blocks) {
			Collections.addAll(this.encasesNative, blocks);
			return this;
		}

		public FluidFamily neverEncases(Entry... blocks) {
			Collections.addAll(this.encasesDeny, blocks);
			return this;
		}

		private JsonObject toJson() {
			if (this.encasesAllNative && !this.encasesNative.isEmpty()) {
				throw new IllegalStateException("encases every native holder and a list of them at once");
			}

			final JsonObject json = new JsonObject();
			json.addProperty("type", "fluid");
			if (this.replace) json.addProperty("replace", true);
			if (!this.in.isEmpty() || !this.flowsThrough.isEmpty() || !this.deny.isEmpty()) {
				final JsonObject embeds = new JsonObject();
				if (!this.in.isEmpty()) embeds.add("in", entries(this.in));
				if (!this.flowsThrough.isEmpty()) embeds.add("flows_through", entries(this.flowsThrough));
				if (!this.deny.isEmpty()) embeds.add("deny", entries(this.deny));
				json.add("embeds", embeds);
			}
			if (!this.embedsLike.isEmpty()) json.add("embeds_like", ids(this.embedsLike));
			if (this.encasesAllNative || !this.encasesNative.isEmpty() || !this.encasesDeny.isEmpty()) {
				final JsonObject encases = new JsonObject();
				if (this.encasesAllNative) {
					encases.addProperty("native", true);
				} else if (!this.encasesNative.isEmpty()) {
					encases.add("native", entries(this.encasesNative));
				}
				if (!this.encasesDeny.isEmpty()) encases.add("deny", entries(this.encasesDeny));
				json.add("encases", encases);
			}
			return json;
		}
	}

	private static final class Grant {
		private final List<Entry> allow = new ArrayList<>();
		private final List<Entry> deny = new ArrayList<>();
		private boolean any;

		private void allow(Entry[] entries) {
			Collections.addAll(this.allow, entries);
		}

		private void deny(Entry[] entries) {
			Collections.addAll(this.deny, entries);
		}

		private JsonElement toJson() {
			if (this.deny.isEmpty()) return this.any ? new JsonPrimitive(true) : entries(this.allow);

			final JsonObject json = new JsonObject();
			if (this.any) {
				json.addProperty("allow", true);
			} else if (!this.allow.isEmpty()) {
				json.add("allow", entries(this.allow));
			}
			json.add("deny", entries(this.deny));
			return json;
		}
	}
}
