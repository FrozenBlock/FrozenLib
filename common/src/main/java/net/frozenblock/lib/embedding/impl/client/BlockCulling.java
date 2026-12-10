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

package net.frozenblock.lib.embedding.impl.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.platform.api.resource.FrozenLibResourceLoader;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class BlockCulling {
	private static final FileToIdConverter CULLING_LISTER = FileToIdConverter.json(FrozenLibConstants.MOD_ID + "/culling");
	private static final Codec<Merge> MERGE = Codec.STRING.comapFlatMap(Merge::parse, merge -> merge.name().toLowerCase(Locale.ROOT));
	private static final Codec<Edges> EDGES = Codec.STRING.comapFlatMap(Edges::parse, edges -> edges.name().toLowerCase(Locale.ROOT));
	private static final Codec<Rule> RULE = RecordCodecBuilder.<Rule>create(instance -> instance.group(
		BlockOverlays.blockSets().fieldOf("blocks").forGetter(Rule::blocks),
		MERGE.optionalFieldOf("merge").forGetter(Rule::merge),
		EDGES.optionalFieldOf("edges").forGetter(Rule::edges)
	).apply(instance, Rule::new)).validate(rule -> rule.merge().isPresent() || rule.edges().isPresent()
		? DataResult.success(rule) : DataResult.error(() -> "A culling file needs \"merge\" or \"edges\""));
	private static final Info NONE = new Info(-1, new long[0], false, false);
	private static volatile List<Rule> rules = List.of();

	public static void init() {
		FrozenLibResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(FrozenLibConstants.id("block_culling"), new Listener());
	}

	public static boolean merges(BlockState first, BlockState second) {
		final Info one = info(first.getBlock());
		if (!one.merges()) return false;
		if (one.sameBlock() && first.getBlock() == second.getBlock()) return true;

		final Info other = info(second.getBlock());
		final int length = Math.min(one.groups().length, other.groups().length);
		for (int i = 0; i < length; i++) {
			if ((one.groups()[i] & other.groups()[i]) != 0L) return true;
		}

		return false;
	}

	public static Info info(BlockState state) {
		return info(state.getBlock());
	}

	private static Info info(Block block) {
		final List<Rule> all = rules;
		if (all.isEmpty()) return NONE;

		final int generation = BlockOverlays.generation();
		final Cached cached = (Cached) block;
		final Info known = cached.frozenLib$culling();
		if (known != null && known.generation() == generation) return known;

		long[] groups = new long[0];
		boolean sameBlock = false;
		boolean keepsEdges = false;
		int group = 0;
		for (Rule rule : all) {
			final boolean member = rule.blocks().contains(block);
			if (rule.merge().orElse(null) == Merge.GROUP) {
				if (member) {
					if (groups.length <= group / 64) groups = Arrays.copyOf(groups, group / 64 + 1);
					groups[group / 64] |= 1L << (group % 64);
				}
				group++;
			}
			if (!member) continue;

			if (rule.merge().orElse(null) == Merge.SAME_BLOCK) sameBlock = true;
			if (rule.edges().orElse(null) == Edges.KEEP) keepsEdges = true;
		}

		final Info built = new Info(generation, groups, sameBlock, keepsEdges);
		cached.frozenLib$setCulling(built);
		return built;
	}

	public enum Merge {
		GROUP,
		SAME_BLOCK;

		private static DataResult<Merge> parse(String name) {
			for (Merge merge : values()) {
				if (merge.name().toLowerCase(Locale.ROOT).equals(name)) return DataResult.success(merge);
			}
			return DataResult.error(() -> "Unknown merge \"" + name + "\", expected group or same_block");
		}
	}

	public enum Edges {
		CULL,
		KEEP;

		private static DataResult<Edges> parse(String name) {
			for (Edges edges : values()) {
				if (edges.name().toLowerCase(Locale.ROOT).equals(name)) return DataResult.success(edges);
			}
			return DataResult.error(() -> "Unknown edges \"" + name + "\", expected cull or keep");
		}
	}

	/**
	 * A block's culling rules, valid while their generation is current.
	 *
	 * @param groups the merge groups the block is in, as bits
	 */
	public record Info(int generation, long[] groups, boolean sameBlock, boolean keepsEdges) {
		public boolean merges() {
			if (this.sameBlock) return true;
			for (long bits : this.groups) if (bits != 0L) return true;
			return false;
		}
	}

	public interface Cached {
		@Nullable Info frozenLib$culling();

		void frozenLib$setCulling(Info info);
	}

	private record Rule(BlockOverlays.BlockSet blocks, Optional<Merge> merge, Optional<Edges> edges) {}

	private static final class Listener extends SimplePreparableReloadListener<List<Rule>> {
		@Override
		protected List<Rule> prepare(ResourceManager manager, ProfilerFiller profiler) {
			final List<Rule> found = new ArrayList<>();
			for (Map.Entry<Identifier, List<Resource>> file : CULLING_LISTER.listMatchingResourceStacks(manager).entrySet()) {
				final Identifier id = CULLING_LISTER.fileToId(file.getKey());
				for (Resource resource : file.getValue()) {
					try (Reader reader = resource.openAsReader()) {
						final JsonElement json = JsonParser.parseReader(reader);
						RULE.parse(JsonOps.INSTANCE, json)
							.ifSuccess(found::add)
							.ifError(error -> FrozenLibConstants.LOGGER.error(
								"Could not read block culling {} from {}: {}", id, resource.sourcePackId(), error.message())
							);
					} catch (Exception exception) {
						FrozenLibConstants.LOGGER.error("Could not read block culling {} from {}", id, resource.sourcePackId(), exception);
					}
				}
			}
			return List.copyOf(found);
		}

		@Override
		protected void apply(List<Rule> found, ResourceManager manager, ProfilerFiller profiler) {
			rules = found;
			BlockOverlays.invalidate();
		}
	}
}
