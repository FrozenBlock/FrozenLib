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

import com.mojang.serialization.MapCodec;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.family.BlockEmbedFamily;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.embedding.api.family.FluidEmbedFamily;
import net.frozenblock.lib.platform.api.registry.DeferredRegister;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class EmbedFamilyTypes {

	static {
		final DeferredRegister<MapCodec<? extends EmbedFamily>> register = DeferredRegister.create(
			FrozenLibRegistries.EMBED_FAMILY_TYPE,
			FrozenLibConstants.MOD_ID
		);

		register.register("block", () -> BlockEmbedFamily.MAP_CODEC);
		register.register("fluid", () -> FluidEmbedFamily.MAP_CODEC);

		register.register();
	}

	public static void init() {}
}
