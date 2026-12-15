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

package net.frozenblock.lib.embedding.api;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentKey;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.embedding.impl.EmbedTypes;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The embed rules resolved for one block state.
 *
 * @param flags role, host and fluid bits
 * @param nativeConversions natively held fluids whose vanilla conversions may still encase this state
 * @param deniedConversions fluids whose conversions never encase this state
 * @param keepsWhenUnsupported whether this state stays when its support goes, if a family sets it
 * @param encasedRender how this state renders inside a casing, if a family sets it
 * @param showsContents whether this state shows its contents when used as a casing, if a family sets it
 * @param seesEncased whether this state sees the block inside a neighboring casing
 * @param body the space this state takes up as an embed, if it differs from its outline
 * @param mix the family this state mixes with and the property counting mixed members, if any
 * @param openTopLayers how many layers of this state lie on a top that leaves part of its tile open, such as a fence's
 */
public record ResolvedEmbedRules(
	int flags,
	boolean dividesFluids,
	List<ResolvedFluid> fluids,
	HolderSet<Fluid> nativeConversions,
	HolderSet<Fluid> deniedConversions,
	boolean breaksWhenEncased,
	Optional<Boolean> keepsWhenUnsupported,
	Optional<EmbedTypes.EncasedRender> encasedRender,
	Optional<Boolean> showsContents,
	boolean seesEncased,
	Optional<VoxelShape> body,
	Optional<Mix> mix,
	int openTopLayers
) {
	public static final int FLAG_SHARE = 1;
	public static final int FLAG_STACK = 1 << 1;
	public static final int FLAG_HOST = 1 << 2;
	public static final int FLAG_ATTACH = 1 << 3;
	public static final int FLAG_REST = 1 << 4;
	public static final int FLAG_ACCEPTS_ATTACHED = 1 << 5;
	public static final int FLAG_ACCEPTS_RESTING = 1 << 6;
	public static final int FLAG_PART_CANDIDATE = 1 << 7;
	public static final int FLAG_FLUID_RULE = 1 << 8;
	public static final int FLAG_LOGGABLE = 1 << 9;
	public static final int FLAG_FLUID_FULL = 1 << 10;
	public static final int FLAG_HANG = 1 << 11;
	public static final int FLAG_ACCEPTS_HANGING = 1 << 12;
	public static final int CAPABILITIES = FLAG_SHARE | FLAG_STACK | FLAG_HOST | FLAG_ATTACH | FLAG_REST | FLAG_HANG;
	public static final int HOLDS_CONTENT = FLAG_HOST | FLAG_ACCEPTS_ATTACHED | FLAG_ACCEPTS_RESTING | FLAG_ACCEPTS_HANGING | FLAG_LOGGABLE;
	public static final int MAX_LAYERS = 8;
	public static final BlockAttachmentKey<Map<BlockState, ResolvedEmbedRules>> ATTACHMENT_KEY = BlockAttachmentKey.create(() -> "Resolved Embed Rules (FrozenLib)");
	public static final ResolvedEmbedRules DEFAULT = new ResolvedEmbedRules(
		0,
		false,
		List.of(),
		HolderSet.empty(),
		HolderSet.empty(),
		false,
		Optional.empty(),
		Optional.empty(),
		Optional.empty(),
		false,
		Optional.empty(),
		Optional.empty(),
		MAX_LAYERS
	);

	public boolean hasFlag(int flag) {
		return (this.flags & flag) != 0;
	}

	public ResolvedEmbedRules withFlags(int flags) {
		return new ResolvedEmbedRules(
			flags,
			this.dividesFluids,
			this.fluids,
			this.nativeConversions,
			this.deniedConversions,
			this.breaksWhenEncased,
			this.keepsWhenUnsupported,
			this.encasedRender,
			this.showsContents,
			this.seesEncased,
			this.body,
			this.mix,
			this.openTopLayers
		);
	}

	public ResolvedEmbedRules withDividesFluids(boolean dividesFluids) {
		return new ResolvedEmbedRules(
			this.flags,
			dividesFluids,
			this.fluids,
			this.nativeConversions,
			this.deniedConversions,
			this.breaksWhenEncased,
			this.keepsWhenUnsupported,
			this.encasedRender,
			this.showsContents,
			this.seesEncased,
			this.body,
			this.mix,
			this.openTopLayers
		);
	}

	public boolean canShare() {
		return this.hasFlag(FLAG_SHARE);
	}

	public boolean canStack() {
		return this.hasFlag(FLAG_STACK);
	}

	public boolean canHost() {
		return this.hasFlag(FLAG_HOST);
	}

	public boolean canAttach() {
		return this.hasFlag(FLAG_ATTACH);
	}

	public boolean canRest() {
		return this.hasFlag(FLAG_REST);
	}

	public boolean canHang() {
		return this.hasFlag(FLAG_HANG);
	}

	public boolean acceptsAttached() {
		return this.hasFlag(FLAG_ACCEPTS_ATTACHED);
	}

	public boolean acceptsResting() {
		return this.hasFlag(FLAG_ACCEPTS_RESTING);
	}

	public boolean acceptsHanging() {
		return this.hasFlag(FLAG_ACCEPTS_HANGING);
	}

	/**
	 * @param isNative whether the state holds the fluid itself, as when waterlogged
	 * @return whether the conversion encases this state
	 */
	public boolean converts(Fluid fluid, boolean isNative) {
		if (this.deniedConversions.contains(fluid.builtInRegistryHolder())) return false;
		return !isNative || this.nativeConversions.contains(fluid.builtInRegistryHolder());
	}

	public boolean isLoggable() {
		return this.hasFlag(FLAG_LOGGABLE);
	}

	public EmbedTypes.LogMode log(Fluid fluid) {
		for (ResolvedFluid rule : this.fluids) if (rule.fluid() == fluid) return rule.log();
		return EmbedTypes.LogMode.NONE;
	}

	public record ResolvedFluid(Fluid fluid, EmbedTypes.LogMode log) {}

	public record Mix(ResourceKey<EmbedFamily> family, IntegerProperty count) {}
}
