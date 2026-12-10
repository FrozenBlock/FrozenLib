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

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.SortedSet;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.DisplayedPart;
import net.frozenblock.lib.embedding.impl.EmbedBlockEntities;
import net.frozenblock.lib.renderer.FrozenLibRenderState;
import net.frozenblock.lib.renderer.RenderStateDataKey;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class PartDisplays {
	private static final RenderStateDataKey<Vec3> OFFSET = RenderStateDataKey.create(FrozenLibConstants.id("embedded_offset"));
	private static final Map<Block, Boolean> RENDERED = new ConcurrentHashMap<>();

	/**
	 * @return the embed's {@link BlockEntity}, if its block draws one
	 */
	public static @Nullable BlockEntity get(BlockPos pos, Embed part) {
		final Minecraft minecraft = Minecraft.getInstance();
		final ClientLevel level = minecraft.level;
		if (level == null) return null;
		final BlockEntity entity = EmbedBlockEntities.get(level, pos, part);
		if (entity == null) return null;
		final Block block = part.state().getBlock();
		Boolean rendered = RENDERED.get(block);
		if (rendered == null) {
			rendered = minecraft.getBlockEntityRenderDispatcher().getRenderer(entity) != null;
			RENDERED.put(block, rendered);
		}
		return rendered ? entity : null;
	}

	public static void clear() {
		RENDERED.clear();
	}

	public static @Nullable ModelFeatureRenderer.CrumblingOverlay crack(BlockEntity entity, ModelFeatureRenderer.CrumblingOverlay breakProgress) {
		if (!(entity.getLevel() instanceof ClientLevel level)) return breakProgress;

		final Embed shown = ((DisplayedPart) entity).frozenLib$getDisplayedPart();
		final BlockPos pos = entity.getBlockPos();
		final SortedSet<BlockDestructionProgress> progresses = level.destructionProgress().get(pos.asLong());
		final Embed breaking = progresses == null || progresses.isEmpty() ? null : CellPartsClient.breakingPart(level, progresses.last().getId(), pos);
		if (shown == null) return breaking == null ? breakProgress : null;
		if (!shown.equals(breaking)) return null;

		final PoseStack pose = new PoseStack();
		pose.last().set(breakProgress.cameraPose());
		pose.translate(shown.offset());
		return new ModelFeatureRenderer.CrumblingOverlay(breakProgress.progress(), pose.last());
	}

	public static void place(BlockEntity entity, BlockEntityRenderState state) {
		final Embed shown = ((DisplayedPart) entity).frozenLib$getDisplayedPart();
		if (shown != null && !shown.offset().equals(Vec3.ZERO)) ((FrozenLibRenderState) state).frozenLib$setData(OFFSET, shown.offset());
	}

	public static void move(PoseStack poseStack, BlockEntityRenderState state) {
		final Vec3 offset = ((FrozenLibRenderState) state).frozenLib$getData(OFFSET);
		if (offset != null) poseStack.translate(offset);
	}
}
