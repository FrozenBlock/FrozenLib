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

package net.frozenblock.lib.embedding.mixin.client.model.overlay;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.HashSet;
import java.util.Set;
import net.frozenblock.lib.embedding.impl.client.BlockOverlays;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(SimpleModelWrapper.class)
public abstract class SimpleModelWrapperMixin implements BlockOverlays.ModelSourced {
	@Unique
	@Nullable private volatile Set<Identifier> frozenLib$models;

	@ModifyReturnValue(method = "bake", at = @At("RETURN"))
	private static BlockStateModelPart frozenLib$rememberModels(BlockStateModelPart part, ModelBaker modelBakery, Identifier location, ModelState state) {
		if (part == modelBakery.missingBlockModelPart() || !(part instanceof BlockOverlays.ModelSourced sourced)) return part;

		final Set<Identifier> models = new HashSet<>();
		models.add(location);
		for (ResolvedModel model = modelBakery.getModel(location); model != null; model = model.parent()) {
			final Identifier parsed = Identifier.tryParse(model.debugName());
			if (parsed != null) models.add(parsed);
		}

		sourced.frozenLib$addModels(models);
		return part;
	}

	@Unique
	@Override
	public @Nullable Set<Identifier> frozenLib$models() {
		return this.frozenLib$models;
	}

	@Unique
	@Override
	public synchronized void frozenLib$addModels(Set<Identifier> models) {
		final Set<Identifier> current = this.frozenLib$models;
		if (current == null) {
			this.frozenLib$models = Set.copyOf(models);
			return;
		}

		final Set<Identifier> merged = new HashSet<>(current);
		merged.addAll(models);
		this.frozenLib$models = Set.copyOf(merged);
	}
}
