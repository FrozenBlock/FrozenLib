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

package net.frozenblock.lib.embedding.impl.client.sodium;

import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderCache;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.frozenblock.lib.embedding.impl.client.CellMemberModel;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.CellTesselator;
import net.frozenblock.lib.embedding.impl.client.ShaderBlockIds;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public final class SodiumCellDrawer implements CellTesselator.MemberDrawer, CellTesselator.PrimaryDrawer, Consumer<BlockEntity> {
	private final BlockRenderer renderer;
	private BlockRenderCache cache;
	private BuiltSectionInfo.Builder renderData;
	private BlockStateModel model;
	private BlockState state;
	private BlockPos pos;
	private final BlockPos.MutableBlockPos litAt = new BlockPos.MutableBlockPos();
	private BlockPos origin;

	public SodiumCellDrawer(BlockRenderer renderer) {
		this.renderer = renderer;
	}

	public void section(BlockRenderCache cache, BuiltSectionInfo.Builder renderData) {
		this.cache = cache;
		this.renderData = renderData;
	}

	public void tile(BlockStateModel model, BlockState state, BlockPos pos, BlockPos origin, LevelSlice slice, CellPartRenderView view) {
		this.model = model;
		this.state = state;
		this.pos = pos;
		this.origin = origin;
		CellTesselator.tesselate(slice, view, pos, state, this, this, this);
	}

	@Override
	public void draw(BlockState member, Vec3 offset, CellMemberModel.Style style) {
		final SodiumMemberRenderer members = (SodiumMemberRenderer) this.renderer;
		final Vec3 tiles = CellTesselator.movesVertices(offset) ? Vec3.ZERO : CellTesselator.tiles(offset);
		final BlockPos light = CellTesselator.litAt(this.litAt, this.pos, member, tiles);
		members.frozenLib$beginMember(tiles, light == this.pos ? null : light);
		if (ShaderBlockIds.PRESENT) ShaderBlockIds.begin(this.renderer, member, this.pos);
		try {
			this.renderer.renderModel(CellTesselator.model(this.cache.getBlockModels().get(member), offset, style), member, this.pos, this.origin);
		} finally {
			members.frozenLib$endMember();
			if (ShaderBlockIds.PRESENT) ShaderBlockIds.begin(this.renderer, this.state, this.pos);
		}
	}

	@Override
	public void draw(CellMemberModel.Style style) {
		this.renderer.renderModel(CellTesselator.styled(this.model, style), this.state, this.pos, this.origin);
	}

	@Override
	public void accept(BlockEntity blockEntity) {
		final BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
		if (renderer != null) this.renderData.addBlockEntity(blockEntity, !renderer.shouldRenderOffScreen());
	}
}
