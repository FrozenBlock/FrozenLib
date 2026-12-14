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

package net.frozenblock.lib.embedding.impl.family;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.family_old.EmbedEntry;
import net.frozenblock.lib.embedding.api.family_old.EmbedFamilyFile;
import net.frozenblock.lib.embedding.api.family.EmbedGrant;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class EmbedFamilyData {
	/**
	 * Reads and stacks every pack's family files, dropping those with unresolved required entries and those below a loaded
	 * {@code replace: true} file.
	 *
	 * @param sources every pack's file, lowest pack first for each id
	 */
	public static Families load(List<Source> sources, ResolveCheck resolvable, Consumer<String> problems) {
		final Map<Identifier, List<Read>> byId = new LinkedHashMap<>();
		for (Source source : sources) {
			final EmbedFamilyFile family = read(source, problems);
			if (family == null) continue;

			final List<Read> stack = byId.computeIfAbsent(source.id(), id -> new ArrayList<>());
			if (!stack.isEmpty() && stack.getFirst().family().type() != family.type()) {
				problems.accept(source.describe() + ": its type differs from the lower packs' files for " + source.id() + ", so it is skipped");
				continue;
			}

			stack.add(new Read(source, family));
		}

		final Set<Identifier> blockIds = new HashSet<>();
		final Set<Identifier> fluidIds = new HashSet<>();
		byId.forEach((id, stack) -> (stack.getFirst().family() instanceof EmbedFamilyFile.Block ? blockIds : fluidIds).add(id));

		final Map<Identifier, Family<EmbedFamilyFile.Block>> blocks = new LinkedHashMap<>();
		final Map<Identifier, Family<EmbedFamilyFile.Fluid>> fluids = new LinkedHashMap<>();
		byId.forEach((id, stack) -> {
			final List<Read> loaded = new ArrayList<>(stack.size());
			for (Read read : stack) {
				final EmbedEntry missing = missing(read.family(), resolvable, blockIds);
				if (missing != null) {
					problems.accept(read.source().describe() + ": " + missing.describe() + " does not exist, so this file is skipped");
					continue;
				}

				if (read.family().replace()) loaded.clear();
				loaded.add(read);
			}

			EmbedFamilyFile.Block block = null;
			EmbedFamilyFile.Fluid fluid = null;
			final List<String> files = new ArrayList<>(loaded.size());
			for (Read read : loaded) {
				files.add(read.source().describe());
				switch (read.family()) {
					case EmbedFamilyFile.Block higher -> block = block == null ? higher : merge(block, higher);
					case EmbedFamilyFile.Fluid higher -> {
						for (Identifier like : higher.embedsLike()) {
							if (!fluidIds.contains(like)) problems.accept(read.source().describe() + ": embeds_like names " + like + ", which is not a fluid family");
						}
						fluid = fluid == null ? higher : merge(fluid, higher);
					}
				}
			}
			if (block != null) blocks.put(id, new Family<>(id, block, List.copyOf(files)));
			if (fluid != null) fluids.put(id, new Family<>(id, fluid, List.copyOf(files)));
		});
		return new Families(Map.copyOf(blocks), Map.copyOf(fluids));
	}

	@Nullable
	private static EmbedFamilyFile read(Source source, Consumer<String> problems) {
		final JsonElement json;
		try {
			json = JsonParser.parseString(source.json());
		} catch (JsonParseException exception) {
			problems.accept(source.describe() + ": " + exception.getMessage() + ", so this file is skipped");
			return null;
		}

		final DataResult<EmbedFamilyFile> family = EmbedFamilyFile.CODEC.parse(JsonOps.INSTANCE, json);
		family.ifError(error -> problems.accept(source.describe() + ": " + error.message() + ", so this file is skipped"));
		return family.result().orElse(null);
	}

	@Nullable
	private static EmbedEntry missing(EmbedFamilyFile family, ResolveCheck resolvable, Set<Identifier> blockFamilies) {
		final List<EmbedEntry> entries = new ArrayList<>();
		switch (family) {
			case EmbedFamilyFile.Block block -> {
				for (EmbedGrant grant : block.embeds().values()) {
					entries.addAll(grant.allow());
					entries.addAll(grant.deniedBlocks());
				}
				for (EmbedGrant grant : block.hosts().values()) {
					entries.addAll(grant.allow());
					entries.addAll(grant.deniedBlocks());
				}
			}
			case EmbedFamilyFile.Fluid fluid -> {
				entries.addAll(fluid.embeds().in());
				entries.addAll(fluid.embeds().flowsThrough());
				entries.addAll(fluid.embeds().deny());
				entries.addAll(fluid.encases().allow());
				entries.addAll(fluid.encases().deny());
			}
		}

		for (EmbedEntry entry : entries) {
			if (entry.required() && !resolvable.test(entry, blockFamilies)) return entry;
		}
		return null;
	}

	private static EmbedFamilyFile.Block merge(EmbedFamilyFile.Block lower, EmbedFamilyFile.Block higher) {
		return new EmbedFamilyFile.Block(
			lower.replace(),
			merge(lower.embeds(), higher.embeds()),
			merge(lower.hosts(), higher.hosts()),
			higher.whenEncased().or(lower::whenEncased),
			higher.whenUnsupported().or(lower::whenUnsupported),
			new EmbedFamilyFile.Rendering(
				higher.rendering().whenEncased().or(() -> lower.rendering().whenEncased()),
				higher.rendering().showsContents().or(() -> lower.rendering().showsContents())
			),
			higher.mixCount().or(lower::mixCount),
			higher.openTopLayers().or(lower::openTopLayers)
		);
	}

	private static EmbedFamilyFile.Fluid merge(EmbedFamilyFile.Fluid lower, EmbedFamilyFile.Fluid higher) {
		return new EmbedFamilyFile.Fluid(
			lower.replace(),
			new EmbedFamilyFile.Fluid.Embeds(
				Util.join(lower.embeds().in(), higher.embeds().in()),
				Util.join(lower.embeds().flowsThrough(), higher.embeds().flowsThrough()),
				Util.join(lower.embeds().deny(), higher.embeds().deny())
			),
			Util.join(lower.embedsLike(), higher.embedsLike()),
			lower.encases().and(higher.encases())
		);
	}

	private static Map<EmbedRole, EmbedGrant> merge(Map<EmbedRole, EmbedGrant> lower, Map<EmbedRole, EmbedGrant> higher) {
		final Map<EmbedRole, EmbedGrant> merged = new EnumMap<>(EmbedRole.class);
		merged.putAll(lower);
		higher.forEach((role, grant) -> merged.merge(role, grant, EmbedGrant::and));
		return merged;
	}

	public record Source(Identifier id, String pack, String json) {
		public static final StreamCodec<ByteBuf, Source> STREAM_CODEC = StreamCodec.composite(
			Identifier.STREAM_CODEC, Source::id,
			ByteBufCodecs.STRING_UTF8, Source::pack,
			ByteBufCodecs.stringUtf8(Integer.MAX_VALUE), Source::json,
			Source::new
		);

		public String describe() {
			return this.pack + " data/" + this.id.getNamespace() + "/frozenlib/embed_family/" + this.id.getPath() + ".json";
		}
	}

	public record Family<F extends EmbedFamilyFile>(Identifier id, F definition, List<String> files) {}

	public record Families(Map<Identifier, Family<EmbedFamilyFile.Block>> blocks, Map<Identifier, Family<EmbedFamilyFile.Fluid>> fluids) {
		public static final Families EMPTY = new Families(Map.of(), Map.of());
	}

	private record Read(Source source, EmbedFamilyFile family) {}

	@FunctionalInterface
	public interface ResolveCheck {
		boolean test(EmbedEntry entry, Set<Identifier> blockFamilies);
	}
}
