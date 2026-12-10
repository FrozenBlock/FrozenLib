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
import java.util.Optional;
import net.frozenblock.lib.embedding.impl.EmbedTypes;
import net.minecraft.resources.Identifier;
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
	List<ResolvedFluid> fluids,
	List<Fluid> nativeConversions,
	List<Fluid> deniedConversions,
	boolean breaksWhenEncased,
	Optional<Boolean> keepsWhenUnsupported,
	Optional<EmbedTypes.EncasedRender> encasedRender,
	Optional<Boolean> showsContents,
	boolean seesEncased,
	Optional<VoxelShape> body,
	Optional<Mix> mix,
	int openTopLayers
) {
	public static final int SHARE = 1;
	public static final int STACK = 1 << 1;
	public static final int HOST = 1 << 2;
	public static final int ATTACH = 1 << 3;
	public static final int REST = 1 << 4;
	public static final int ACCEPTS_ATTACHED = 1 << 5;
	public static final int ACCEPTS_RESTING = 1 << 6;
	public static final int PART_CANDIDATE = 1 << 7;
	public static final int FLUID_RULE = 1 << 8;
	public static final int LOGGABLE = 1 << 9;
	public static final int FLUID_FULL = 1 << 10;
	public static final int HANG = 1 << 11;
	public static final int ACCEPTS_HANGING = 1 << 12;
	public static final int CAPABILITIES = SHARE | STACK | HOST | ATTACH | REST | HANG;
	public static final int HOLDS_CONTENT = HOST | ACCEPTS_ATTACHED | ACCEPTS_RESTING | ACCEPTS_HANGING | LOGGABLE;
	public static final int MAX_LAYERS = 8;
	public static final ResolvedEmbedRules DEFAULT = new ResolvedEmbedRules(
		0,
		List.of(),
		List.of(),
		List.of(),
		false,
		Optional.empty(),
		Optional.empty(),
		Optional.empty(),
		false,
		Optional.empty(),
		Optional.empty(),
		MAX_LAYERS
	);

	public boolean has(int flag) {
		return (this.flags & flag) != 0;
	}

	public ResolvedEmbedRules withFlags(int flags) {
		return new ResolvedEmbedRules(
			flags,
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
		return this.has(SHARE);
	}

	public boolean canStack() {
		return this.has(STACK);
	}

	public boolean canHost() {
		return this.has(HOST);
	}

	public boolean canAttach() {
		return this.has(ATTACH);
	}

	public boolean canRest() {
		return this.has(REST);
	}

	public boolean canHang() {
		return this.has(HANG);
	}

	public boolean acceptsAttached() {
		return this.has(ACCEPTS_ATTACHED);
	}

	public boolean acceptsResting() {
		return this.has(ACCEPTS_RESTING);
	}

	public boolean acceptsHanging() {
		return this.has(ACCEPTS_HANGING);
	}

	/**
	 * @param isNative whether the state holds the fluid itself, as when waterlogged
	 * @return whether the conversion encases this state
	 */
	public boolean converts(Fluid fluid, boolean isNative) {
		if (this.deniedConversions.contains(fluid)) return false;
		return !isNative || this.nativeConversions.contains(fluid);
	}

	public boolean isLoggable() {
		return this.has(LOGGABLE);
	}

	public EmbedTypes.LogMode log(Fluid fluid) {
		for (ResolvedFluid rule : this.fluids) {
			if (rule.fluid() == fluid) return rule.log();
		}
		return EmbedTypes.LogMode.NONE;
	}

	public record ResolvedFluid(Fluid fluid, EmbedTypes.LogMode log) {}

	public record Mix(Identifier family, IntegerProperty count) {}
}
