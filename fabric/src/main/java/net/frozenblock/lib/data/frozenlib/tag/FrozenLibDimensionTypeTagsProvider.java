/*
 * Copyright (C) 2024-2026 FrozenBlock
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

package net.frozenblock.lib.data.frozenlib.tag;

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.frozenblock.lib.tag.api.FrozenLibDimensionTypeTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class FrozenLibDimensionTypeTagsProvider extends FabricTagsProvider<DimensionType> {

	public FrozenLibDimensionTypeTagsProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.DIMENSION_TYPE, registries);
	}

	@Override
	protected void addTags(HolderLookup.Provider arg) {
		this.tag(FrozenLibDimensionTypeTags.OVERWORLD)
			.add(BuiltinDimensionTypes.OVERWORLD)
			.add(BuiltinDimensionTypes.OVERWORLD_CAVES);

		this.tag(FrozenLibDimensionTypeTags.THE_NETHER)
			.add(BuiltinDimensionTypes.NETHER);

		this.tag(FrozenLibDimensionTypeTags.THE_SIFT)
			.addOptional(ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.withDefaultNamespace("the_sift")));

		this.tag(FrozenLibDimensionTypeTags.THE_END)
			.add(BuiltinDimensionTypes.END);
	}
}
