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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentEvents;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentKey;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.embedding.api.family.BlockEmbedFamily;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.embedding.api.family.EmbedGrant;
import net.frozenblock.lib.embedding.api.family.FluidEmbedFamily;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbedTypes;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidRules;
import net.frozenblock.lib.platform.ModLoader;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.frozenblock.lib.tag.api.FrozenLibEmbedBlockTags;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ApiStatus.Internal
@UtilityClass
public final class EmbedFamilyLoader {
	public static final Logger LOGGER = LoggerFactory.getLogger("Embed Family Loader (FrozenLib)");

	public record CompiledBlockFamily(
		ResourceKey<EmbedFamily> key,
		Map<EmbedRole, EmbedGrant> embeds,
		Map<EmbedRole, EmbedGrant> hosts,
		BlockEmbedFamily definition
	) {
		public static final BlockAttachmentKey<List<CompiledBlockFamily>> ATTACHMENT_KEY = BlockAttachmentKey.create(() -> "Compiled Block Family (FrozenLib)");
	}

	public record CompiledFluidFamily(
		ResourceKey<EmbedFamily> key,
		HolderSet<Fluid> members,
		// FIXME: what does "in" mean
		FluidEmbedFamily.Embeds embeds,
		EmbedGrant encases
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
			for (EmbedRole role : EmbedRole.values()) {
				embedGrants.put(role, new ArrayList<>());
				hostGrants.put(role, new ArrayList<>());
			}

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
			final Map<ResourceKey<EmbedFamily>, CompiledFluidFamily> fluidFamilies = new Reference2ObjectOpenHashMap<>();
			for (Holder<EmbedFamily> family : families) {
				if (!(family.value() instanceof FluidEmbedFamily fluidFamily)) continue;

				final ResourceKey<EmbedFamily> familyKey = family.unwrapKey().orElseThrow();

				final CompiledFluidFamily compiled = new CompiledFluidFamily(
					familyKey,
					fluidFamily.members(),
					fluidFamily.embeds(),
					fluidFamily.encases()
				);
				fluidFamilies.put(familyKey, compiled);
			}
			final List<Fluid> fluids = BuiltInRegistries.FLUID.stream().filter(fluid -> !fluid.defaultFluidState().isEmpty()).toList();

			// ATTACH RESOLVED FAMILIES
			final List<ResourceKey<EmbedFamily>> visited = new ArrayList<>();
			// This is used to effectively clear-out duplicated rules, so we won't have loads of rogue instances.
			final Map<ResolvedEmbedRules, ResolvedEmbedRules> interned = new HashMap<>(Map.of(ResolvedEmbedRules.DEFAULT, ResolvedEmbedRules.DEFAULT));
			for (Block block : BuiltInRegistries.BLOCK) {
				final List<BlockState> states = block.getStateDefinition().getPossibleStates();
				final List<CompiledBlockFamily> familiesForBlock = byBlock.computeIfAbsent(block, key -> List.of());
				final Map<BlockState, ResolvedEmbedRules> resolvedEmbedRules = new Reference2ObjectOpenHashMap<>();
				int capabilities = 0;

				for (BlockState state : states) {
					final ResolvedEmbedRules resolved = resolveInitial(
						state,
						familiesForBlock,
						embedGrants,
						hostGrants,
						fluidFamilies.values().stream().toList(),
						fluids,
						visited
					);
					resolvedEmbedRules.put(state, resolved);
					capabilities |= resolved.flags() & ResolvedEmbedRules.CAPABILITIES;
				}

				for (BlockState state : states) {
					final ResolvedEmbedRules originalRules = resolvedEmbedRules.get(state);
					ResolvedEmbedRules mutatedRules = capabilities == 0
						? originalRules
						: originalRules.withFlags(originalRules.flags() | ResolvedEmbedRules.FLAG_PART_CANDIDATE);
					if (state.is(FrozenLibEmbedBlockTags.DIVIDES_FLUIDS)) mutatedRules = mutatedRules.withDividesFluids(true);
					resolvedEmbedRules.put(state, interned.computeIfAbsent(mutatedRules, Function.identity()));
				}

				block.frozenLib$setAttached(ResolvedEmbedRules.ATTACHMENT_KEY, resolvedEmbedRules);
				block.frozenLib$setAttached(CompiledBlockFamily.ATTACHMENT_KEY, familiesForBlock);
			}

			EmbedRulesImpl.markMayHoldContent(Blocks.MOVING_PISTON.defaultBlockState());

			if (ModLoader.isClient()) {
				Minecraft.getInstance().levelExtractor.allChanged();
			}
		}));
	}

	private static ResolvedEmbedRules resolveInitial(
		BlockState state,
		List<CompiledBlockFamily> families,
		Map<EmbedRole, List<EmbedGrant>> embedGrants,
		Map<EmbedRole, List<EmbedGrant>> hostGrants,
		List<CompiledFluidFamily> fluidFamilies,
		List<Fluid> fluids,
		List<ResourceKey<EmbedFamily>> visited
	) {
		if (state.isAir() || state.is(FrozenLibEmbedBlockTags.CANNOT_SUPPORT_EMBEDDING)) return ResolvedEmbedRules.DEFAULT;

		final boolean blockEntity = state.hasBlockEntity();
		final boolean dry = state.getFluidState().isEmpty();
		final boolean inside = asEmbed(state, families, hostGrants, EmbedRole.INSIDE);
		final boolean layer = asEmbed(state, families, hostGrants, EmbedRole.LAYER);
		int flags = 0;

		if (inside && !layer) flags |= ResolvedEmbedRules.FLAG_SHARE;

		if (layer && !blockEntity) flags |= ResolvedEmbedRules.FLAG_STACK;

		if (dry && (asHost(state, families, embedGrants, EmbedRole.INSIDE) || asHost(state, families, embedGrants, EmbedRole.LAYER))) flags |= ResolvedEmbedRules.FLAG_HOST;

		if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && asEmbed(state, families, hostGrants, EmbedRole.ON_SIDE)) flags |= ResolvedEmbedRules.FLAG_ATTACH;

		if (asEmbed(state, families, hostGrants, EmbedRole.ON_TOP)) flags |= ResolvedEmbedRules.FLAG_REST;

		if (CellPartRules.isPost(state) && asHost(state, families, embedGrants, EmbedRole.ON_SIDE)) flags |= ResolvedEmbedRules.FLAG_ACCEPTS_ATTACHED;

		if (asHost(state, families, embedGrants, EmbedRole.ON_TOP) && (layer || !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty())
			&& (CellPartRules.hasSurface(state) || StepSurfaces.stepped(state))) {
			flags |= ResolvedEmbedRules.FLAG_ACCEPTS_RESTING;
		}

		if (CellPartRules.hangs(state) && asEmbed(state, families, hostGrants, EmbedRole.UNDER)) flags |= ResolvedEmbedRules.FLAG_HANG;

		if (asHost(state, families, embedGrants, EmbedRole.UNDER) && !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() && CellPartRules.hasUnderside(state)) {
			flags |= ResolvedEmbedRules.FLAG_ACCEPTS_HANGING;
		}

		List<ResolvedEmbedRules.ResolvedFluid> resolvedFluids = List.of();
		boolean passable = false;
		boolean shaped = false;
		for (final Fluid fluid : fluids) {
			final EmbedTypes.LogMode mode = fluidMode(state, fluid, fluidFamilies, visited);
			if (mode == EmbedTypes.LogMode.NONE) continue;
			if (resolvedFluids.isEmpty()) resolvedFluids = new ArrayList<>(2);
			resolvedFluids.add(new ResolvedEmbedRules.ResolvedFluid(fluid, mode));
			passable |= mode == EmbedTypes.LogMode.PASSABLE;
			shaped |= mode == EmbedTypes.LogMode.SHAPED;
		}

		final boolean full = shaped && LoggedFluidRules.isFull(state);
		if (passable || shaped) flags |= ResolvedEmbedRules.FLAG_FLUID_RULE;
		if (full) flags |= ResolvedEmbedRules.FLAG_FLUID_FULL;
		if (dry && (passable || shaped && !full)) flags |= ResolvedEmbedRules.FLAG_LOGGABLE;

		final boolean holdsNatively = state.hasProperty(BlockStateProperties.WATERLOGGED) || state.getBlock() instanceof LiquidBlockContainer;
		Set<Holder<Fluid>> nativeConversions = null;
		Set<Holder<Fluid>> deniedConversions = null;
		for (CompiledFluidFamily family : fluidFamilies) {
			if (!family.encases.test(state)) {
				if (deniedConversions == null) deniedConversions = new LinkedHashSet<>();
				for (Holder<Fluid> holder : family.members()) deniedConversions.add(holder);
			}

			// FIXME: what is encasesNative()?
			//if (holdsNatively && family.encasesNative().test(state)) {
			if (holdsNatively && family.encases.test(state)) {
				if (nativeConversions == null) nativeConversions = new LinkedHashSet<>();
				for (Holder<Fluid> holder : family.members()) nativeConversions.add(holder);
			}
		}

		if (nativeConversions != null && deniedConversions != null) nativeConversions.removeAll(deniedConversions);

		Optional<BlockEmbedFamily.WhenEncased> encased = Optional.empty();
		Optional<BlockEmbedFamily.WhenUnsupported> unsupported = Optional.empty();
		Optional<BlockEmbedFamily.EncasedRendering> draw = Optional.empty();
		Optional<Boolean> shows = Optional.empty();
		Optional<ResolvedEmbedRules.Mix> mix = Optional.empty();
		Optional<Integer> openTopLayers = Optional.empty();

		for (CompiledBlockFamily family : families) {
			if (openTopLayers.isEmpty()) openTopLayers = family.definition().openTopLayers();
			if (encased.isEmpty()) encased = family.definition().whenEncased();
			if (unsupported.isEmpty()) unsupported = family.definition().whenUnsupported();
			if (draw.isEmpty()) draw = family.definition().rendering().whenEncased();
			if (shows.isEmpty()) shows = family.definition().rendering().showsContents();
			if (mix.isEmpty()
				&& family.definition().mixCount().isPresent()
				&& state.getBlock().getStateDefinition().getProperty(family.definition().mixCount().get()) instanceof IntegerProperty count
			) {
				mix = Optional.of(new ResolvedEmbedRules.Mix(family.key, count));
			}
		}

		return new ResolvedEmbedRules(
			flags,
			false,
			List.copyOf(resolvedFluids),
			nativeConversions == null ? HolderSet.empty() : HolderSet.direct(nativeConversions.stream().toList()),
			deniedConversions == null ? HolderSet.empty() : HolderSet.direct(deniedConversions.stream().toList()),
			encased.orElse(BlockEmbedFamily.WhenEncased.KEEP) == BlockEmbedFamily.WhenEncased.BREAK,
			unsupported.map(value -> value == BlockEmbedFamily.WhenUnsupported.KEEP),
			draw.map(value -> value == BlockEmbedFamily.EncasedRendering.THROUGH_CASING ? EmbedTypes.EncasedRender.OVER : EmbedTypes.EncasedRender.UNDER),
			shows,
			state.is(FrozenLibEmbedBlockTags.SEES_THROUGH_CASING),
			tryGetBodyShape(state),
			mix,
			openTopLayers.orElse(ResolvedEmbedRules.MAX_LAYERS)
		);
	}

	private static boolean asEmbed(BlockState state, List<CompiledBlockFamily> families, Map<EmbedRole, List<EmbedGrant>> hostGrants, EmbedRole role) {
		for (CompiledBlockFamily family : families) if (family.embeds().containsKey(role)) return true;

		final List<EmbedGrant> grants = hostGrants.get(role);
		for (EmbedGrant grant : grants) if (grant.test(state)) return true;

		return false;
	}

	private static boolean asHost(BlockState state, List<CompiledBlockFamily> families, Map<EmbedRole, List<EmbedGrant>> embedGrants, EmbedRole role) {
		for (CompiledBlockFamily family : families) if (family.hosts().containsKey(role)) return true;

		final List<EmbedGrant> grants = embedGrants.get(role);
		for (EmbedGrant grant : grants) if (grant.test(state)) return true;

		return false;
	}

	private static EmbedTypes.LogMode fluidMode(
		BlockState state,
		Fluid fluid,
		List<CompiledFluidFamily> families,
		List<ResourceKey<EmbedFamily>> visited
	) {
		EmbedTypes.LogMode mode = EmbedTypes.LogMode.NONE;
		for (final CompiledFluidFamily family : families) {
			if (!family.members().contains(fluid.builtInRegistryHolder())) continue;

			if (state.is(family.embeds.deniedBlocks())) return EmbedTypes.LogMode.NONE;

			visited.clear();
			mode = strongest(mode, computeFluidFamilyMode(state, family, visited));
		}

		return mode;
	}

	private static EmbedTypes.LogMode computeFluidFamilyMode(
		BlockState state,
		CompiledFluidFamily family,
		List<ResourceKey<EmbedFamily>> visited
	) {
		if (visited.contains(family.key)) return EmbedTypes.LogMode.NONE;

		visited.add(family.key);
		if (!family.encases.test(state)) return EmbedTypes.LogMode.NONE;
		if (state.is(family.embeds.flowsThrough())) return EmbedTypes.LogMode.PASSABLE;

		return state.is(family.embeds.in()) ? EmbedTypes.LogMode.SHAPED : EmbedTypes.LogMode.NONE;
	}

	// TODO: could the significance of this please be explained?
	private static Optional<VoxelShape> tryGetBodyShape(BlockState state) {
		if (!(state.getBlock() instanceof BaseTorchBlock)) return Optional.empty();
		if (!state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return Optional.of(TorchBlock.SHAPE);
		return Optional.of(WallTorchBlock.SHAPES.get(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
	}

	private static EmbedTypes.LogMode strongest(EmbedTypes.LogMode first, EmbedTypes.LogMode second) {
		return first.ordinal() >= second.ordinal() ? first : second;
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
