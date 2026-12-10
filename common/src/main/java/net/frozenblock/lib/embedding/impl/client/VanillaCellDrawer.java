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

import java.util.function.Consumer;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public final class VanillaCellDrawer implements CellTesselator.MemberDrawer, CellTesselator.PrimaryDrawer, Consumer<BlockEntity> {
	private final BlockQuadOutput quadOutput;
	private final BlockQuadOutput opaqueOutput;
	private final SectionCompiler.Results results;
	private final boolean cutoutLeaves;
	private final BlockStateModelSet models;
	@Nullable private final Object platform;
	private ModelBlockRenderer renderer;
	private BlockQuadOutput output;
	private float x;
	private float y;
	private float z;
	private BlockAndTintGetter level;
	private BlockPos pos;
	private final BlockPos.MutableBlockPos litAt = new BlockPos.MutableBlockPos();
	private BlockState state;
	private BlockStateModel model;
	private long seed;

	public VanillaCellDrawer(
		BlockQuadOutput quadOutput,
		BlockQuadOutput opaqueQuadOutput,
		SectionCompiler.Results results,
		boolean cutoutLeaves,
		BlockStateModelSet models,
		@Nullable Object platform
	) {
		this.quadOutput = quadOutput;
		this.opaqueOutput = (x, y, z, quad, instance) ->
			(quad.materialInfo().layer() == ChunkSectionLayer.TRANSLUCENT ? quadOutput : opaqueQuadOutput).put(x, y, z, quad, instance);
		this.results = results;
		this.cutoutLeaves = cutoutLeaves;
		this.models = models;
		this.platform = platform;
	}

	public void tile(
		ModelBlockRenderer renderer,
		BlockQuadOutput output,
		float x,
		float y,
		float z,
		BlockAndTintGetter level,
		BlockPos pos,
		BlockState state,
		BlockStateModel model,
		long seed,
		CellPartRenderView view
	) {
		this.renderer = renderer;
		this.output = output;
		this.x = x;
		this.y = y;
		this.z = z;
		this.level = level;
		this.pos = pos;
		this.state = state;
		this.model = model;
		this.seed = seed;
		CellTesselator.tesselate(level, view, pos, state, this, this, this);
	}

	@Override
	public void draw(BlockState member, Vec3 offset, CellMemberModel.Style style) {
		final boolean moved = CellTesselator.movesVertices(offset);
		final Vec3 tiles = moved ? Vec3.ZERO : CellTesselator.tiles(offset);
		MemberLighting.begin();
		try {
			CellBlockRenderer.tesselate(
				this.platform,
				this.renderer,
				ModelBlockRenderer.forceOpaque(this.cutoutLeaves, member) ? this.opaqueOutput : this.quadOutput,
				(float) (this.x + tiles.x),
				(float) (this.y + tiles.y),
				(float) (this.z + tiles.z),
				this.level,
				CellTesselator.litAt(this.litAt, this.pos, member, tiles),
				member,
				CellTesselator.model(this.models.get(member), offset, style),
				member.getSeed(this.pos)
			);
		} finally {
			MemberLighting.end();
		}
	}

	@Override
	public void draw(CellMemberModel.Style style) {
		CellBlockRenderer.tesselate(
			this.platform,
			this.renderer,
			this.output,
			this.x,
			this.y,
			this.z,
			this.level,
			this.pos,
			this.state,
			CellTesselator.styled(this.model, style),
			this.seed
		);
	}

	@Override
	public void accept(BlockEntity blockEntity) {
		this.results.blockEntities.add(blockEntity);
	}
}
