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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.frozenblock.lib.embedding.api.family.EmbedGrant;
import net.frozenblock.lib.embedding.impl.load.EmbedFamilyLoader;
import net.frozenblock.lib.tag.api.FrozenLibEmbedBlockTags;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class EmbedRulesImpl {

	public static ResolvedEmbedRules getRules(BlockState state) {
		return state.getBlock()
			.frozenLib$getAttachedOrDefault(ResolvedEmbedRules.ATTACHMENT_KEY, Map.of())
			.getOrDefault(state, ResolvedEmbedRules.DEFAULT);
	}

	public static List<EmbedFamilyLoader.CompiledBlockFamily> getBlockFamilies(Block block) {
		return block.frozenLib$getAttachedOrDefault(EmbedFamilyLoader.CompiledBlockFamily.ATTACHMENT_KEY, List.of());
	}

	public static List<EmbedFamilyLoader.CompiledBlockFamily> getBlockFamilies(BlockState state) {
		return getBlockFamilies(state.getBlock());
	}

	public static boolean hasFlag(BlockState state, int flag) {
		final ResolvedEmbedRules embedRules = getRules(state);
		return embedRules.hasFlag(flag);
	}

	public static boolean dividesFluids(BlockState state) {
		return getRules(state).dividesFluids();
	}

	public static EmbedTypes.LogMode logMode(BlockState state, Fluid fluid) {
		final ResolvedEmbedRules embedRules = getRules(state);
		if ((embedRules.flags() & ResolvedEmbedRules.FLAG_FLUID_RULE) == 0) return EmbedTypes.LogMode.NONE;
		return embedRules.log(fluid);
	}

	public static boolean allows(BlockState embed, BlockState host, EmbedRole role) {
		boolean granted = false;

		for (EmbedFamilyLoader.CompiledBlockFamily family : getBlockFamilies(embed)) {
			final EmbedGrant grant = family.embeds().get(role);
			if (grant == null) continue;
			if (!grant.test(host)) return false;

			granted = true;
		}

		for (EmbedFamilyLoader.CompiledBlockFamily family : getBlockFamilies(host)) {
			final EmbedGrant grant = family.embeds().get(role);
			if (grant == null) continue;
			if (!grant.test(host)) return false;

			granted = true;
		}

		return granted;
	}

	public static boolean mayHoldContent(BlockState state) {
		return ((CellBehaviourState) state).frozenLib$mayHoldContent();
	}

	public static boolean holdsContent(BlockState state) {
		return hasFlag(state, ResolvedEmbedRules.HOLDS_CONTENT) || state.is(Blocks.MOVING_PISTON);
	}

	public static void markMayHoldContent(BlockState state) {
		if (state.isAir() || mayHoldContent(state)) return;
		for (BlockState possible : state.getBlock().getStateDefinition().getPossibleStates()) ((CellBehaviourState) possible).frozenLib$markMayHoldContent();
	}

	public static boolean converts(BlockState state, Fluid fluid, boolean isNative) {
		return getRules(state).converts(fluid, isNative);
	}

	public static boolean breaksWhenEncased(BlockState state) {
		return getRules(state).breaksWhenEncased();
	}

	public static Optional<Boolean> keepsWhenUnsupported(BlockState state) {
		return getRules(state).keepsWhenUnsupported();
	}

	public static Optional<ResolvedEmbedRules.Mix> mix(BlockState state) {
		return getRules(state).mix();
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
		return getRules(casing).showsContents().orElseGet(() -> !casing.isSolidRender());
	}

	public static boolean rendersOver(BlockState state) {
		return getRules(state)
			.encasedRender()
			.map(render -> render == EmbedTypes.EncasedRender.OVER)
			.orElseGet(() -> solidAtFaces(state));
	}

	public static List<String> describe(BlockState state) {
		final List<String> lines = new ArrayList<>();
		final List<EmbedFamilyLoader.CompiledBlockFamily> families = getBlockFamilies(state);
		if (state.is(FrozenLibEmbedBlockTags.CANNOT_SUPPORT_EMBEDDING)) lines.add("  in #" + FrozenLibEmbedBlockTags.CANNOT_SUPPORT_EMBEDDING.location() + ": takes no part");

		if (families.isEmpty()) {
			lines.add("  Families: none");
		} else {
			lines.add("  Families: " + String.join(", ", families.stream().map(family -> family.key().identifier().toString()).toList()));
		}

		final ResolvedEmbedRules rules = getRules(state);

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

		lines.add("  Can embed as: " + (roles.isEmpty() ? "none" : String.join(", ", roles)));
		lines.add("  Can host: " + (hosts.isEmpty() ? "none" : String.join(", ", hosts)));

		final List<String> fluids = new ArrayList<>();
		for (ResolvedEmbedRules.ResolvedFluid fluid : rules.fluids()) {
			fluids.add(
				BuiltInRegistries.FLUID.getKey(fluid.fluid())
				+ (fluid.log() == EmbedTypes.LogMode.PASSABLE ? " flows through" : " held around its shape")
			);
		}
		if (!fluids.isEmpty()) lines.add("  Fluids: " + String.join(", ", fluids));

		return lines;
	}

	public static String grant(BlockState embed, BlockState host, EmbedRole role) {
		final List<String> grants = new ArrayList<>();

		for (EmbedFamilyLoader.CompiledBlockFamily family : getBlockFamilies(embed)) {
			final EmbedGrant grant = family.embeds().get(role);
			if (grant == null) continue;

			if (!grant.test(host)) {
				return "denied by " + family.key().identifier() + " embeds." + role.getSerializedName() + ".deniedBlocks";
			} else {
				grants.add(family.key().identifier() + " embeds." + role.getSerializedName());
			}
		}

		for (EmbedFamilyLoader.CompiledBlockFamily family : getBlockFamilies(host)) {
			final EmbedGrant grant = family.hosts().get(role);
			if (grant == null) continue;

			if (!grant.test(host)) {
				return "denied by " + family.key().identifier() + " hosts." + role.getSerializedName() + ".deniedBlocks";
			} else {
				grants.add(family.key().identifier() + " hosts." + role.getSerializedName());
			}
		}

		return grants.isEmpty()
			? "no family grants this now (kept because a reload never removes placed content)"
			: "allowed by " + String.join(", ", grants);
	}

	private static boolean solidAtFaces(BlockState state) {
		if (state.getRenderShape() != RenderShape.MODEL || state.hasBlockEntity() || !state.canOcclude()) return false;
		for (Direction direction : Direction.values()) if (!state.getFaceOcclusionShape(direction).isEmpty()) return true;
		return false;
	}
}
