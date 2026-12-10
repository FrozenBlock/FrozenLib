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

package net.frozenblock.lib.embedding.impl.client.platform;

import java.util.List;
import net.frozenblock.lib.embedding.impl.client.CellMemberModel;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public final class CellMemberModelsImpl {

	public static BlockStateModel wrap(BlockStateModel model, CellMemberModel.Style style) {
		return new NeoForgeCellMemberModel(model, style);
	}

	public static BlockStateModel moved(BlockStateModel model, CellMemberModel.Style style, Vec3 offset) {
		return style.changes() ? wrap(model, style) : model;
	}

	public static boolean movesVertices() {
		return false;
	}

	private static final class NeoForgeCellMemberModel extends CellMemberModel {
		private NeoForgeCellMemberModel(BlockStateModel model, Style style) {
			super(model, style);
		}

		@Override
		public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
			final int start = parts.size();
			this.model.collectParts(level, pos, state, random, parts);
			this.wrapParts(parts, start);
		}

		@Override
		public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
			return this.model.particleMaterial(level, pos, state);
		}

		@Override
		public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state) {
			return this.model.materialFlags(level, pos, state);
		}

		@Override
		protected BlockStateModelPart part(BlockStateModelPart part) {
			return new NeoForgePart(part, this);
		}

		private static final class NeoForgePart extends Part {
			private NeoForgePart(BlockStateModelPart part, CellMemberModel model) {
				super(part, model);
			}

			@Override
			public TriState ambientOcclusion() {
				return this.part.ambientOcclusion();
			}
		}
	}
}
