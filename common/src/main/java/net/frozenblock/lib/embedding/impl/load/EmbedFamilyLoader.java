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

package net.frozenblock.lib.embedding.impl.load;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentEvents;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.family.BlockEmbedFamily;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.embedding.api.family.EmbedGrant;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.frozenblock.lib.tag.api.FrozenLibEmbedBlockTags;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.ApiStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ApiStatus.Internal
@UtilityClass
public final class EmbedFamilyLoader {
	public static final Logger LOGGER = LoggerFactory.getLogger("Embed Family Loader (FrozenLib)");

	private record CompiledBlockFamily(
		ResourceKey<EmbedFamily> key,
		Map<EmbedRole, EmbedGrant> embeds,
		Map<EmbedRole, EmbedGrant> hosts,
		BlockEmbedFamily definition
	) {}

	private record CompiledFluidFamily(
		ResourceKey<EmbedFamily> key,
		HolderSet<Fluid> members,
		// FIXME: what does "in" mean
		HolderSet<Block> in,
		HolderSet<Block> flowsThrough,
		HolderSet<Block> deny,
		// FIXME: what does "native" mean
		HolderSet<Block> encasesNative,
		HolderSet<Block> encasesDeny
	) {}

	public static void init() {
		BlockAttachmentEvents.REGISTER.register((registries -> {
			final Optional<Registry<EmbedFamily>> embedFamilies = registries.lookup(FrozenLibRegistries.EMBED_FAMILY);
			if (embedFamilies.isEmpty()) return;

			final List<Holder<EmbedFamily>> families = embedFamilies.get()
				.listElements()
				.map(holder -> (Holder<EmbedFamily>) holder)
				.toList();

			final HolderSet<Block> unsupportedBlocks = registries.lookupOrThrow(Registries.BLOCK).getOrThrow(FrozenLibEmbedBlockTags.CANNOT_SUPPORT_EMBEDDING);

			// SETUP BLOCK FAMILIES
			final Map<ResourceKey<EmbedFamily>, HolderSet<Block>> blockFamilies = new Reference2ObjectOpenHashMap<>();
			for (Holder<EmbedFamily> family : families) {
				if (!(family.value() instanceof BlockEmbedFamily blockFamily)) continue;

				final ResourceKey<EmbedFamily> familyKey = family.unwrapKey().orElseThrow();

				final HolderSet<Block> originalMembers = blockFamily.members();
				if (originalMembers.size() <= 0) {
					blockFamilies.put(familyKey, originalMembers);
					continue;
				}

				boolean foundUnsupportedBlock = false;
				final List<Holder<Block>> newMembers = new ArrayList<>();
				for (Holder<Block> member : originalMembers) {
					if (!unsupportedBlocks.contains(member)) {
						newMembers.add(member);
					} else {
						foundUnsupportedBlock = true;
						LOGGER.warn(
							"Found unsupported block \"{}\" while trying to compile block embed family \"{}\", will not be added to family.",
							member.unwrapKey().orElseThrow(),
							familyKey
						);
					}
				}

				if (!foundUnsupportedBlock) {
					blockFamilies.put(familyKey, originalMembers);
				} else {
					blockFamilies.put(familyKey, HolderSet.direct(newMembers));
				}
			}

			// SETUP COMPILED BLOCK FAMILIES
			final Map<Block, List<CompiledBlockFamily>> byBlock = new Reference2ObjectOpenHashMap<>();
			final Map<EmbedRole, List<EmbedGrant>> embedGrants = new EnumMap<>(EmbedRole.class);
			final Map<EmbedRole, List<EmbedGrant>> hostGrants = new EnumMap<>(EmbedRole.class);
			for (Holder<EmbedFamily> family : families) {
				if (!(family.value() instanceof BlockEmbedFamily blockFamily)) continue;

				final CompiledBlockFamily compiled = new CompiledBlockFamily(
					family.unwrapKey().orElseThrow(),
					blockFamily.embeds(),
					blockFamily.hosts(),
					blockFamily
				);
				compiled.embeds().forEach((role, grant) -> embedGrants.get(role).add(grant));
				compiled.hosts().forEach((role, grant) -> hostGrants.get(role).add(grant));

				for (Holder<Block> block : blockFamily.members()) byBlock.computeIfAbsent(block.value(), key -> new ArrayList<>()).add(compiled);
			}
			warnConflicts(byBlock);

			// SETUP COMPILED FLUID FAMILIES
			final List<CompiledFluidFamily> fluidFamilies = new ArrayList<>();
			final Map<Identifier, CompiledFluidFamily> fluidById = new HashMap<>();
			for (EmbedFamilyData.Family<EmbedFamilyFile.Fluid> family : sorted(families.fluids())) {
				final EmbedFamilyFile.Fluid definition = family.definition();
				final EmbedRulesImpl.CompiledFluidFamily compiled = new EmbedRulesImpl.CompiledFluidFamily(
					family.id(),
					definition.embedsLike(),
					fluidMembers(family.id()),
					compile(definition.embeds().in(), members),
					compile(definition.embeds().flowsThrough(), members),
					compile(definition.embeds().deny(), members),
					definition.encases().any() ? CompiledSet.ANY : compile(definition.encases().allow(), members),
					compile(definition.encases().deny(), members)
				);
				fluidFamilies.add(compiled);
				fluidById.put(family.id(), compiled);
			}
			final List<Fluid> fluids = BuiltInRegistries.FLUID.stream().filter(fluid -> !fluid.defaultFluidState().isEmpty()).toList();

		}));

		BlockAttachmentEvents.ON_SET.register(((block, key, value) -> {

		}));

		BlockAttachmentEvents.ON_REMOVE.register(((block, key, value) -> {

		}));
	}

	private static void warnConflicts(Map<Block, List<CompiledBlockFamily>> byBlock) {
		final Set<String> reported = new HashSet<>();
		byBlock.forEach((block, families) -> {
			for (CompiledBlockFamily family : families) {
				final Optional<String> count = family.definition().mixCount();
				if (count.isEmpty() || block.getStateDefinition().getProperty(count.get()) instanceof IntegerProperty) continue;
				final String message = BuiltInRegistries.BLOCK.getKey(block) + " is in "
					+ family.key.identifier() + ", whose mixes.count \"" + count.get() + "\" is not a number property of the block";
				LOGGER.warn(message);
			}
			if (families.size() <= 1) return;

			conflict(block, families, "when_encased", family -> family.definition().whenEncased(), reported);
			conflict(block, families, "when_unsupported", family -> family.definition().whenUnsupported(), reported);
			conflict(block, families, "rendering.when_encased", family -> family.definition().rendering().whenEncased(), reported);
			conflict(block, families, "rendering.shows_contents", family -> family.definition().rendering().showsContents(), reported);
			conflict(block, families, "open_top_layers", family -> family.definition().openTopLayers(), reported);
		});
	}

	private static void conflict(
		Block block,
		List<CompiledBlockFamily> families,
		String field,
		Function<CompiledBlockFamily, Optional<?>> value,
		Set<String> reported
	) {
		Object first = null;
		ResourceKey<EmbedFamily> firstKey = null;
		for (CompiledBlockFamily family : families) {
			final Optional<?> set = value.apply(family);
			if (set.isEmpty()) continue;
			if (first == null) {
				first = set.get();
				firstKey = family.key();
			} else if (!first.equals(set.get()) && reported.add(firstKey + " " + family.key.identifier() + " " + field)) {
				final String message = BuiltInRegistries.BLOCK.getKey(block) + " is in "
					+ firstKey + " and " + family.key.identifier()
					+ ", which set " + field + " differently; "
					+ firstKey + " wins";
				LOGGER.warn(message);
			}
		}
	}
}
