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

package net.frozenblock.lib.embedding.impl;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.BlockEmbedFamilies;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.EmbedSelectors;
import net.frozenblock.lib.embedding.api.FrozenLibEmbedBlockTags;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.embedding.api.family.EmbedEntry;
import net.frozenblock.lib.embedding.api.family.EmbedFamilyFile;
import net.frozenblock.lib.embedding.api.family.EmbedGrant;
import net.frozenblock.lib.embedding.impl.family.EmbedFamilyData;
import net.frozenblock.lib.embedding.impl.family.EmbedFamilyLoader;
import net.frozenblock.lib.embedding.mixin.StandingAndWallBlockItemAccessor;
import net.frozenblock.lib.event.api.events.CommonLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
// TODO: most of this is unreadable
public final class EmbedRulesImpl {
	private static final VoxelShape STANDING_TORCH = Block.box(7D, 0D, 7D, 9D, 10D, 9D);
	private static final VoxelShape STANDING_REDSTONE_TORCH = Block.box(6.5D, 0D, 6.5D, 9.5D, 10D, 9.5D);
	private static final Map<Direction, VoxelShape> WALL_TORCH = Shapes.rotateHorizontal(Block.box(7D, 3D, 11D, 9D, 13D, 16D));
	private static final Map<Direction, VoxelShape> WALL_REDSTONE_TORCH = Shapes.rotateHorizontal(Block.box(6.5D, 3D, 11D, 9.5D, 13D, 16D));
	private static final CompiledBlockFamily[] NO_FAMILIES = new CompiledBlockFamily[0];
	private static final int DIVIDES_FLUIDS = 1 << 30;
	private static volatile Table table = Table.EMPTY;
	private static WeakReference<RegistryAccess> registries = new WeakReference<>(null);
	private static boolean lastClient;
	private static int stateCount;

	public static void init() {
		EmbedFamilyLoader.init();
		CommonLifecycleEvents.TAGS_LOADED.register((access, client) -> {
			rebuild(access, client);
			if (!client) EmbedFamilyLoader.broadcast(table.problems().size());
		});
	}

	public static void receive(List<EmbedFamilyData.Source> sources, RegistryAccess access) {
		if (EmbedFamilyLoader.receive(sources)) rebuild(access, true);
	}

	public static ResolvedEmbedRules get(BlockState state) {
		final Table current = table;
		final int index = stateIndex(state);
		return index < current.rules().length ? current.rules()[index] : ResolvedEmbedRules.DEFAULT;
	}

	public static boolean has(BlockState state, int flag) {
		final Table current = table;
		final int index = stateIndex(state);
		return index < current.flags().length && (current.flags()[index] & flag) != 0;
	}

	public static boolean dividesFluids(BlockState state) {
		return has(state, DIVIDES_FLUIDS);
	}

	public static EmbedTypes.LogMode logMode(BlockState state, Fluid fluid) {
		final Table current = table;
		final int index = stateIndex(state);
		if (index >= current.flags().length || (current.flags()[index] & ResolvedEmbedRules.FLUID_RULE) == 0) return EmbedTypes.LogMode.NONE;
		return current.rules()[index].log(fluid);
	}

	public static boolean allows(BlockState embed, BlockState host, EmbedRole role) {
		final Table current = table;
		boolean granted = false;
		for (CompiledBlockFamily family : current.familiesOf(embed.getBlock())) {
			final CompiledGrant grant = family.embeds().get(role);
			if (grant == null) continue;
			if (grant.deny().test(host)) return false;

			granted |= grant.allow().test(host);
		}

		for (CompiledBlockFamily family : current.familiesOf(host.getBlock())) {
			final CompiledGrant grant = family.hosts().get(role);
			if (grant == null) continue;
			if (grant.deny().test(embed)) return false;

			granted |= grant.allow().test(embed);
		}

		return granted;
	}

	public static boolean mayHoldContent(BlockState state) {
		return ((CellBehaviourState) state).frozenLib$mayHoldContent();
	}

	public static boolean holdsContent(BlockState state) {
		return has(state, ResolvedEmbedRules.HOLDS_CONTENT) || state.is(Blocks.MOVING_PISTON);
	}

	public static void markMayHoldContent(BlockState state) {
		if (state.isAir() || mayHoldContent(state)) return;
		for (BlockState possible : state.getBlock().getStateDefinition().getPossibleStates()) ((CellBehaviourState) possible).frozenLib$markMayHoldContent();
	}

	public static boolean converts(BlockState state, Fluid fluid, boolean isNative) {
		return get(state).converts(fluid, isNative);
	}

	public static boolean breaksWhenEncased(BlockState state) {
		return get(state).breaksWhenEncased();
	}

	public static Optional<Boolean> keepsWhenUnsupported(BlockState state) {
		return get(state).keepsWhenUnsupported();
	}

	public static Optional<ResolvedEmbedRules.Mix> mix(BlockState state) {
		return get(state).mix();
	}

	public static boolean holdsMarker(BlockState host, BlockState marker) {
		return host.getBlock() == marker.getBlock() ? mix(host).isPresent() : mixes(host, marker);
	}

	public static boolean mixes(BlockState host, BlockState other) {
		if (host.getBlock() == other.getBlock()) return false;

		final Optional<ResolvedEmbedRules.Mix> hostMix = mix(host);
		final Optional<ResolvedEmbedRules.Mix> otherMix = mix(other);
		return hostMix.isPresent()
			&& otherMix.isPresent()
			&& hostMix.get().family().equals(otherMix.get().family())
			&& hostMix.get().count().getName().equals(otherMix.get().count().getName());
	}

	public static boolean showsContents(BlockState casing) {
		return get(casing).showsContents().orElseGet(() -> !casing.isSolidRender());
	}

	public static boolean rendersOver(BlockState state) {
		return get(state).encasedRender().map(render -> render == EmbedTypes.EncasedRender.OVER).orElseGet(() -> solidAtFaces(state));
	}

	public static List<Identifier> familiesOf(Block block) {
		final List<Identifier> ids = new ArrayList<>();
		for (CompiledBlockFamily family : table.familiesOf(block)) ids.add(family.id());
		return ids;
	}

	public static Optional<EmbedFamilyData.Family<EmbedFamilyFile.Block>> blockFamily(Identifier id) {
		return Optional.ofNullable(table.familyData().blocks().get(id));
	}

	public static List<String> problems() {
		return table.problems();
	}

	public static List<String> describe(BlockState state) {
		final Table current = table;
		final List<String> lines = new ArrayList<>();
		final List<Identifier> families = familiesOf(state.getBlock());
		if (state.is(FrozenLibEmbedBlockTags.NO_EMBEDDING)) lines.add("  in #frozenlib:no_embedding: takes no part");
		lines.add("  families: " + (families.isEmpty() ? "none" : families.toString()));
		for (CompiledBlockFamily family : current.familiesOf(state.getBlock())) {
			for (String file : family.files()) lines.add("    " + family.id() + " from " + file);
		}

		final ResolvedEmbedRules rules = get(state);

		final List<String> roles = new ArrayList<>();
		if (rules.canShare()) roles.add("inside");
		if (rules.canStack()) roles.add("layer");
		if (rules.canRest()) roles.add("on_top");
		if (rules.canAttach()) roles.add("on_side");
		if (rules.canHang()) roles.add("under");

		final List<String> hosts = new ArrayList<>();
		if (rules.canHost()) hosts.add("inside/layer");
		if (rules.acceptsResting()) hosts.add("on_top");
		if (rules.acceptsAttached()) hosts.add("on_side");
		if (rules.acceptsHanging()) hosts.add("under");

		lines.add(
			"  can embed as: " + (roles.isEmpty() ? "nothing" : String.join(", ", roles))
			+ "; can host: " + (hosts.isEmpty() ? "nothing" : String.join(", ", hosts))
		);

		final List<String> fluids = new ArrayList<>();
		for (ResolvedEmbedRules.ResolvedFluid fluid : rules.fluids()) {
			fluids.add(
				BuiltInRegistries.FLUID.getKey(fluid.fluid())
				+ (fluid.log() == EmbedTypes.LogMode.PASSABLE ? " flows through" : " held around its shape")
			);
		}
		if (!fluids.isEmpty()) lines.add("  fluids: " + String.join(", ", fluids));

		return lines;
	}

	public static String grant(BlockState embed, BlockState host, EmbedRole role) {
		final Table current = table;
		final List<String> grants = new ArrayList<>();
		for (CompiledBlockFamily family : current.familiesOf(embed.getBlock())) {
			final CompiledGrant grant = family.embeds().get(role);
			if (grant == null) continue;
			if (grant.deny().test(host)) return "denied by " + family.id() + " embeds." + role.getSerializedName() + ".deny";
			if (grant.allow().test(host)) grants.add(family.id() + " embeds." + role.getSerializedName());
		}

		for (CompiledBlockFamily family : current.familiesOf(host.getBlock())) {
			final CompiledGrant grant = family.hosts().get(role);
			if (grant == null) continue;
			if (grant.deny().test(embed)) return "denied by " + family.id() + " hosts." + role.getSerializedName() + ".deny";
			if (grant.allow().test(embed)) grants.add(family.id() + " hosts." + role.getSerializedName());
		}

		return grants.isEmpty()
			? "no family grants this now (kept because a reload never removes placed content)"
			: "allowed by " + String.join(", ", grants);
	}

	/**
	 * @return the block state's index in FrozenLib's tables of block states, 0 before the indices are assigned
	 */
	public static int stateIndex(BlockState state) {
		return ((CellBehaviourState) state).frozenLib$getCellIndex();
	}

	/**
	 * @return how long a table indexed by {@link #stateIndex} must be
	 */
	public static synchronized int stateCount() {
		return assignIndices();
	}

	public static void rebuild() {
		final RegistryAccess access = registries.get();
		if (access != null) rebuild(access, lastClient);
	}

	private static synchronized void rebuild(RegistryAccess access, boolean client) {
		registries = new WeakReference<>(access);
		lastClient = client;
		table = build(access, client);
	}

	private static Table build(RegistryAccess access, boolean client) {
		final List<String> problems = new ArrayList<>();
		final EmbedFamilyData.Families families = EmbedFamilyData.load(EmbedFamilyLoader.sources(client), EmbedRulesImpl::resolvable, problems::add);
		if (!client) {
			for (String problem : problems) FrozenLibConstants.LOGGER.warn("Embed families: {}", problem);
		}

		final Map<Identifier, Set<Block>> members = new HashMap<>();
		for (Identifier id : families.blocks().keySet()) members.put(id, members(id));

		final Map<Block, List<CompiledBlockFamily>> byBlock = new IdentityHashMap<>();
		final Map<EmbedRole, List<CompiledGrant>> embedGrants = new EnumMap<>(EmbedRole.class);
		final Map<EmbedRole, List<CompiledGrant>> hostGrants = new EnumMap<>(EmbedRole.class);
		for (EmbedRole role : EmbedRole.values()) {
			embedGrants.put(role, new ArrayList<>());
			hostGrants.put(role, new ArrayList<>());
		}
		for (EmbedFamilyData.Family<EmbedFamilyFile.Block> family : sorted(families.blocks())) {
			final EmbedFamilyFile.Block definition = family.definition();
			final CompiledBlockFamily compiled = new CompiledBlockFamily(
				family.id(), grants(definition.embeds(), members), grants(definition.hosts(), members), definition, family.files()
			);
			compiled.embeds().forEach((role, grant) -> embedGrants.get(role).add(grant));
			compiled.hosts().forEach((role, grant) -> hostGrants.get(role).add(grant));
			for (Block block : members.get(family.id())) byBlock.computeIfAbsent(block, key -> new ArrayList<>()).add(compiled);
		}
		if (!client) warnConflicts(byBlock, problems);

		final List<CompiledFluidFamily> fluidFamilies = new ArrayList<>();
		final Map<Identifier, CompiledFluidFamily> fluidById = new HashMap<>();
		for (EmbedFamilyData.Family<EmbedFamilyFile.Fluid> family : sorted(families.fluids())) {
			final EmbedFamilyFile.Fluid definition = family.definition();
			final CompiledFluidFamily compiled = new CompiledFluidFamily(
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

		final int count = assignIndices();
		final ResolvedEmbedRules[] rules = new ResolvedEmbedRules[count];
		Arrays.fill(rules, ResolvedEmbedRules.DEFAULT);
		final int[] flags = new int[count];
		final Map<ResolvedEmbedRules, ResolvedEmbedRules> interned = new HashMap<>(Map.of(ResolvedEmbedRules.DEFAULT, ResolvedEmbedRules.DEFAULT));
		final Map<Block, CompiledBlockFamily[]> familyArrays = new IdentityHashMap<>();
		final List<Identifier> visited = new ArrayList<>();
		byBlock.forEach((block, list) -> familyArrays.put(block, list.toArray(CompiledBlockFamily[]::new)));

		for (Block block : BuiltInRegistries.BLOCK) {
			final List<BlockState> states = block.getStateDefinition().getPossibleStates();
			final CompiledBlockFamily[] own = familyArrays.getOrDefault(block, NO_FAMILIES);
			final ResolvedEmbedRules[] resolved = new ResolvedEmbedRules[states.size()];
			int capabilities = 0;
			for (int i = 0; i < resolved.length; i++) {
				resolved[i] = resolve(states.get(i), own, embedGrants, hostGrants, fluidFamilies, fluidById, fluids, visited);
				capabilities |= resolved[i].flags() & ResolvedEmbedRules.CAPABILITIES;
			}
			for (int i = 0; i < resolved.length; i++) {
				final ResolvedEmbedRules rule = capabilities == 0 ? resolved[i] : resolved[i].withFlags(resolved[i].flags() | ResolvedEmbedRules.PART_CANDIDATE);
				final int index = stateIndex(states.get(i));
				rules[index] = interned.computeIfAbsent(rule, Function.identity());
				flags[index] = rule.flags() | (states.get(i).is(FrozenLibEmbedBlockTags.DIVIDES_FLUIDS) ? DIVIDES_FLUIDS : 0);
			}
		}
		markMayHoldContent(Blocks.MOVING_PISTON.defaultBlockState());
		return new Table(rules, flags, familyArrays, families, List.copyOf(problems));
	}

	private static boolean resolvable(EmbedEntry entry, Set<Identifier> blockFamilies) {
		return switch (entry.kind()) {
			case BLOCK -> BuiltInRegistries.BLOCK.containsKey(entry.id());
			case TAG -> BuiltInRegistries.BLOCK.get(TagKey.create(Registries.BLOCK, entry.id())).isPresent();
			case FAMILY -> blockFamilies.contains(entry.id());
			case SELECTOR -> EmbedSelectors.get(entry.value()).isPresent();
		};
	}

	private static Set<Block> members(Identifier family) {
		final Set<Block> blocks = Collections.newSetFromMap(new IdentityHashMap<>());
		BuiltInRegistries.BLOCK.get(BlockEmbedFamilies.blockMembers(family)).ifPresent(tag -> tag.forEach(holder -> blocks.add(holder.value())));
		for (Block block : List.copyOf(blocks)) {
			final Item item = block.asItem();
			if (item instanceof StandingAndWallBlockItem wallItem && wallItem.getBlock() == block) {
				blocks.add(((StandingAndWallBlockItemAccessor) wallItem).frozenLib$getWallBlock());
			}
		}
		blocks.removeIf(block -> block.defaultBlockState().is(FrozenLibEmbedBlockTags.NO_EMBEDDING));
		return blocks;
	}

	private static Set<Fluid> fluidMembers(Identifier family) {
		final Set<Fluid> fluids = Collections.newSetFromMap(new IdentityHashMap<>());
		BuiltInRegistries.FLUID.get(BlockEmbedFamilies.fluidMembers(family)).ifPresent(tag -> tag.forEach(holder -> fluids.add(holder.value())));
		return fluids;
	}

	private static <T> List<T> sorted(Map<Identifier, T> map) {
		final List<Identifier> ids = new ArrayList<>(map.keySet());
		ids.sort(Comparator.naturalOrder());
		final List<T> values = new ArrayList<>(ids.size());
		for (Identifier id : ids) values.add(map.get(id));
		return values;
	}

	private static Map<EmbedRole, CompiledGrant> grants(Map<EmbedRole, EmbedGrant> grants, Map<Identifier, Set<Block>> members) {
		final Map<EmbedRole, CompiledGrant> compiled = new EnumMap<>(EmbedRole.class);
		grants.forEach((role, grant) -> compiled.put(role, new CompiledGrant(
			grant.any() ? CompiledSet.ANY : compile(grant.allow(), members),
			compile(grant.deny(), members)
		)));
		return compiled;
	}

	private static CompiledSet compile(List<EmbedEntry> entries, Map<Identifier, Set<Block>> members) {
		if (entries.isEmpty()) return CompiledSet.NONE;
		final Set<Block> blocks = Collections.newSetFromMap(new IdentityHashMap<>());
		final List<Predicate<BlockState>> selectors = new ArrayList<>();
		for (EmbedEntry entry : entries) {
			switch (entry.kind()) {
				case BLOCK -> BuiltInRegistries.BLOCK.getOptional(entry.id()).ifPresent(blocks::add);
				case TAG -> BuiltInRegistries.BLOCK.get(TagKey.create(Registries.BLOCK, entry.id()))
					.ifPresent(tag -> tag.forEach(holder -> blocks.add(holder.value())));
				case FAMILY -> blocks.addAll(members.getOrDefault(entry.id(), Set.of()));
				case SELECTOR -> EmbedSelectors.get(entry.value()).ifPresent(selectors::add);
			}
		}
		return new CompiledSet(false, blocks, List.copyOf(selectors));
	}

	private static void warnConflicts(Map<Block, List<CompiledBlockFamily>> byBlock, List<String> problems) {
		final Set<String> reported = new HashSet<>();
		byBlock.forEach((block, families) -> {
			for (CompiledBlockFamily family : families) {
				final Optional<String> count = family.definition().mixCount();
				if (count.isEmpty() || block.getStateDefinition().getProperty(count.get()) instanceof IntegerProperty) continue;
				final String message = BuiltInRegistries.BLOCK.getKey(block) + " is in " + family.id() + ", whose mixes.count \"" + count.get()
					+ "\" is not a number property of the block";
				problems.add(message);
				FrozenLibConstants.LOGGER.warn("Embed families: {}", message);
			}
			if (families.size() < 2) return;
			conflict(block, families, "when_encased", family -> family.definition().whenEncased(), reported, problems);
			conflict(block, families, "when_unsupported", family -> family.definition().whenUnsupported(), reported, problems);
			conflict(block, families, "rendering.when_encased", family -> family.definition().rendering().whenEncased(), reported, problems);
			conflict(block, families, "rendering.shows_contents", family -> family.definition().rendering().showsContents(), reported, problems);
			conflict(block, families, "open_top_layers", family -> family.definition().openTopLayers(), reported, problems);
		});
	}

	private static void conflict(
		Block block,
		List<CompiledBlockFamily> families,
		String field,
		Function<CompiledBlockFamily, Optional<?>> value,
		Set<String> reported,
		List<String> problems
	) {
		Object first = null;
		Identifier firstId = null;
		for (CompiledBlockFamily family : families) {
			final Optional<?> set = value.apply(family);
			if (set.isEmpty()) continue;
			if (first == null) {
				first = set.get();
				firstId = family.id();
			} else if (!first.equals(set.get()) && reported.add(firstId + " " + family.id() + " " + field)) {
				final String message = BuiltInRegistries.BLOCK.getKey(block) + " is in " + firstId + " and " + family.id() + ", which set " + field + " differently; " + firstId + " wins";
				problems.add(message);
				FrozenLibConstants.LOGGER.warn("Embed families: {}", message);
			}
		}
	}

	private static ResolvedEmbedRules resolve(
		BlockState state,
		CompiledBlockFamily[] own,
		Map<EmbedRole, List<CompiledGrant>> embedGrants,
		Map<EmbedRole, List<CompiledGrant>> hostGrants,
		List<CompiledFluidFamily> fluidFamilies,
		Map<Identifier, CompiledFluidFamily> fluidById,
		List<Fluid> fluids,
		List<Identifier> visited
	) {
		if (state.isAir() || state.is(FrozenLibEmbedBlockTags.NO_EMBEDDING)) return ResolvedEmbedRules.DEFAULT;

		final boolean blockEntity = state.hasBlockEntity();
		final boolean dry = state.getFluidState().isEmpty();
		final boolean inside = asEmbed(state, own, hostGrants, EmbedRole.INSIDE);
		final boolean layer = asEmbed(state, own, hostGrants, EmbedRole.LAYER);
		int flags = 0;
		if (inside && !layer) flags |= ResolvedEmbedRules.SHARE;
		if (layer && !blockEntity) flags |= ResolvedEmbedRules.STACK;
		if (dry && (asHost(state, own, embedGrants, EmbedRole.INSIDE) || asHost(state, own, embedGrants, EmbedRole.LAYER))) flags |= ResolvedEmbedRules.HOST;
		if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && asEmbed(state, own, hostGrants, EmbedRole.ON_SIDE)) flags |= ResolvedEmbedRules.ATTACH;
		if (asEmbed(state, own, hostGrants, EmbedRole.ON_TOP)) flags |= ResolvedEmbedRules.REST;
		if (CellPartRules.isPost(state) && asHost(state, own, embedGrants, EmbedRole.ON_SIDE)) flags |= ResolvedEmbedRules.ACCEPTS_ATTACHED;
		if (asHost(state, own, embedGrants, EmbedRole.ON_TOP) && (layer || !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty())
			&& (CellPartRules.hasSurface(state) || StepSurfaces.stepped(state))) {
			flags |= ResolvedEmbedRules.ACCEPTS_RESTING;
		}
		if (CellPartRules.hangs(state) && asEmbed(state, own, hostGrants, EmbedRole.UNDER)) flags |= ResolvedEmbedRules.HANG;
		if (asHost(state, own, embedGrants, EmbedRole.UNDER) && !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() && CellPartRules.hasUnderside(state)) {
			flags |= ResolvedEmbedRules.ACCEPTS_HANGING;
		}

		List<ResolvedEmbedRules.ResolvedFluid> resolvedFluids = List.of();
		boolean passable = false;
		boolean shaped = false;
		for (final Fluid fluid : fluids) {
			final EmbedTypes.LogMode mode = fluidMode(state, fluid, fluidFamilies, fluidById, visited);
			if (mode == EmbedTypes.LogMode.NONE) continue;
			if (resolvedFluids.isEmpty()) resolvedFluids = new ArrayList<>(2);
			resolvedFluids.add(new ResolvedEmbedRules.ResolvedFluid(fluid, mode));
			passable |= mode == EmbedTypes.LogMode.PASSABLE;
			shaped |= mode == EmbedTypes.LogMode.SHAPED;
		}

		final boolean full = shaped && LoggedFluidRules.isFull(state);
		if (passable || shaped) flags |= ResolvedEmbedRules.FLUID_RULE;
		if (full) flags |= ResolvedEmbedRules.FLUID_FULL;
		if (dry && (passable || shaped && !full)) flags |= ResolvedEmbedRules.LOGGABLE;

		final boolean holdsNatively = state.hasProperty(BlockStateProperties.WATERLOGGED) || state.getBlock() instanceof LiquidBlockContainer;
		Set<Fluid> nativeConversions = null;
		Set<Fluid> deniedConversions = null;
		for (final CompiledFluidFamily family : fluidFamilies) {
			if (family.encasesDeny().test(state)) {
				if (deniedConversions == null) deniedConversions = new LinkedHashSet<>();
				deniedConversions.addAll(family.members());
			}
			if (holdsNatively && family.encasesNative().test(state)) {
				if (nativeConversions == null) nativeConversions = new LinkedHashSet<>();
				nativeConversions.addAll(family.members());
			}
		}

		if (nativeConversions != null && deniedConversions != null) nativeConversions.removeAll(deniedConversions);

		Optional<EmbedFamilyFile.WhenEncased> encased = Optional.empty();
		Optional<EmbedFamilyFile.WhenUnsupported> unsupported = Optional.empty();
		Optional<EmbedFamilyFile.EncasedRendering> draw = Optional.empty();
		Optional<Boolean> shows = Optional.empty();
		Optional<ResolvedEmbedRules.Mix> mix = Optional.empty();
		Optional<Integer> openTopLayers = Optional.empty();
		for (CompiledBlockFamily family : own) {
			if (openTopLayers.isEmpty()) openTopLayers = family.definition().openTopLayers();
			if (encased.isEmpty()) encased = family.definition().whenEncased();
			if (unsupported.isEmpty()) unsupported = family.definition().whenUnsupported();
			if (draw.isEmpty()) draw = family.definition().rendering().whenEncased();
			if (shows.isEmpty()) shows = family.definition().rendering().showsContents();
			if (mix.isEmpty() && family.definition().mixCount().isPresent()
				&& state.getBlock().getStateDefinition().getProperty(family.definition().mixCount().get()) instanceof IntegerProperty count) {
				mix = Optional.of(new ResolvedEmbedRules.Mix(family.id(), count));
			}
		}

		return new ResolvedEmbedRules(
			flags,
			List.copyOf(resolvedFluids),
			nativeConversions == null ? List.of() : List.copyOf(nativeConversions),
			deniedConversions == null ? List.of() : List.copyOf(deniedConversions),
			encased.orElse(EmbedFamilyFile.WhenEncased.KEEP) == EmbedFamilyFile.WhenEncased.BREAK,
			unsupported.map(value -> value == EmbedFamilyFile.WhenUnsupported.KEEP),
			draw.map(value -> value == EmbedFamilyFile.EncasedRendering.THROUGH_CASING ? EmbedTypes.EncasedRender.OVER : EmbedTypes.EncasedRender.UNDER),
			shows,
			state.is(FrozenLibEmbedBlockTags.SEES_THROUGH_CASING),
			body(state),
			mix,
			openTopLayers.orElse(ResolvedEmbedRules.MAX_LAYERS)
		);
	}

	private static boolean asEmbed(BlockState state, CompiledBlockFamily[] own, Map<EmbedRole, List<CompiledGrant>> hostGrants, EmbedRole role) {
		for (CompiledBlockFamily family : own) if (family.embeds().containsKey(role)) return true;

		final List<CompiledGrant> grants = hostGrants.get(role);
		for (CompiledGrant grant : grants) if (grant.allow().test(state)) return true;

		return false;
	}

	private static boolean asHost(BlockState state, CompiledBlockFamily[] own, Map<EmbedRole, List<CompiledGrant>> embedGrants, EmbedRole role) {
		for (CompiledBlockFamily family : own) if (family.hosts().containsKey(role)) return true;

		final List<CompiledGrant> grants = embedGrants.get(role);
		for (CompiledGrant grant : grants) if (grant.allow().test(state)) return true;

		return false;
	}

	private static EmbedTypes.LogMode fluidMode(
		BlockState state,
		Fluid fluid,
		List<CompiledFluidFamily> families,
		Map<Identifier, CompiledFluidFamily> byId,
		List<Identifier> visited
	) {
		EmbedTypes.LogMode mode = EmbedTypes.LogMode.NONE;
		for (final CompiledFluidFamily family : families) {
			if (!family.members().contains(fluid)) continue;

			if (family.deny().test(state)) return EmbedTypes.LogMode.NONE;

			visited.clear();
			mode = strongest(mode, familyMode(state, family, byId, visited));
		}

		return mode;
	}

	private static EmbedTypes.LogMode familyMode(
		BlockState state,
		CompiledFluidFamily family,
		Map<Identifier, CompiledFluidFamily> byId,
		List<Identifier> visited
	) {
		if (visited.contains(family.id())) return EmbedTypes.LogMode.NONE;

		visited.add(family.id());
		if (family.deny().test(state)) return EmbedTypes.LogMode.NONE;
		if (family.flowsThrough().test(state)) return EmbedTypes.LogMode.PASSABLE;

		EmbedTypes.LogMode mode = family.in().test(state) ? EmbedTypes.LogMode.SHAPED : EmbedTypes.LogMode.NONE;
		final List<Identifier> likes = family.embedsLike();
		for (Identifier like : likes) {
			final CompiledFluidFamily other = byId.get(like);
			if (other == null) continue;

			if (other.members().contains(Fluids.WATER) && state.hasProperty(BlockStateProperties.WATERLOGGED))
				mode = strongest(mode, EmbedTypes.LogMode.SHAPED);
			mode = strongest(mode, familyMode(state, other, byId, visited));
		}

		return mode;
	}

	private static EmbedTypes.LogMode strongest(EmbedTypes.LogMode first, EmbedTypes.LogMode second) {
		return first.ordinal() >= second.ordinal() ? first : second;
	}

	private static int assignIndices() {
		if (stateCount == 0) {
			int next = 1;
			for (Block block : BuiltInRegistries.BLOCK) {
				for (BlockState state : block.getStateDefinition().getPossibleStates()) ((CellBehaviourState) state).frozenLib$setCellIndex(next++);
			}
			stateCount = next;
		}
		return stateCount;
	}

	private static Optional<VoxelShape> body(BlockState state) {
		if (!(state.getBlock() instanceof BaseTorchBlock)) return Optional.empty();

		final boolean redstone = state.getBlock() instanceof RedstoneTorchBlock;
		if (!state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return Optional.of(redstone ? STANDING_REDSTONE_TORCH : STANDING_TORCH);

		return Optional.of((redstone ? WALL_REDSTONE_TORCH : WALL_TORCH).get(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
	}

	private static boolean solidAtFaces(BlockState state) {
		if (state.getRenderShape() != RenderShape.MODEL || state.hasBlockEntity() || !state.canOcclude()) return false;
		for (Direction direction : Direction.values()) if (!state.getFaceOcclusionShape(direction).isEmpty()) return true;
		return false;
	}

	private record CompiledSet(boolean any, Set<Block> blocks, List<Predicate<BlockState>> selectors) {
		private static final CompiledSet ANY = new CompiledSet(true, Set.of(), List.of());
		private static final CompiledSet NONE = new CompiledSet(false, Set.of(), List.of());

		private boolean test(BlockState state) {
			if (this.any || this.blocks.contains(state.getBlock())) return true;

			final List<Predicate<BlockState>> selectors = this.selectors;
			for (Predicate<BlockState> selector : selectors) if (selector.test(state)) return true;

			return false;
		}
	}

	private record CompiledGrant(CompiledSet allow, CompiledSet deny) {}

	private record CompiledBlockFamily(
		Identifier id,
		Map<EmbedRole, CompiledGrant> embeds,
		Map<EmbedRole, CompiledGrant> hosts,
		EmbedFamilyFile.Block definition,
		List<String> files
	) {}

	private record CompiledFluidFamily(
		Identifier id,
		List<Identifier> embedsLike,
		Set<Fluid> members,
		CompiledSet in,
		CompiledSet flowsThrough,
		CompiledSet deny,
		CompiledSet encasesNative,
		CompiledSet encasesDeny
	) {}

	private record Table(
		ResolvedEmbedRules[] rules,
		int[] flags,
		Map<Block, CompiledBlockFamily[]> byBlock,
		EmbedFamilyData.Families familyData,
		List<String> problems
	) {
		private static final Table EMPTY = new Table(new ResolvedEmbedRules[]{ResolvedEmbedRules.DEFAULT}, new int[1], Map.of(), EmbedFamilyData.Families.EMPTY, List.of());

		private CompiledBlockFamily[] familiesOf(Block block) {
			return this.byBlock.getOrDefault(block, NO_FAMILIES);
		}
	}
}
