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

package net.frozenblock.lib.entity.client.impl.spottingicon;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.frozenblock.lib.entity.api.spottingicon.SpottingIcon;
import net.frozenblock.lib.entity.api.spottingicon.SpottingIcons;
import net.frozenblock.lib.platform.api.client.hud.HudElementRenderer;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

@ApiStatus.Internal
@ClientOnly
public final class SpottingIconHudElement implements HudElementRenderer {
	private static final float Y_OFFSET = 0.25F;
	private static final int ICON_SIZE = 16;
	private static final int ICON_HALF = ICON_SIZE / 2;
	private static final int ICON_SPACING = ICON_HALF / 4;
	private float partialTicks;

	@Override
	public void update(DeltaTracker deltaTracker) {
		this.partialTicks = deltaTracker.getGameTimeDeltaPartialTick(true);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		final Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) return;

		final Camera camera = minecraft.gameRenderer.mainCamera();
		final Vec3 cameraPos = camera.position();
		final Vector3fc forwardAs3fc = camera.forwardVector();
		final Vec3 cameraForward = new Vec3(forwardAs3fc.x(), forwardAs3fc.y(), forwardAs3fc.z());

		final long chunkFadeDuration = Util.toMillis(minecraft.options.chunkSectionFadeInTime().get());
		final List<Pair<Vec3, SpottingIcons>> spottingIcons = new ArrayList<>();
		minecraft.level.entitiesForRendering().forEach(entity -> {
			final @Nullable SpottingIcons icons = SpottingIcons.ATTACHMENT_TYPE.get(entity);
			if (icons == null || icons.isEmpty()) return;

			final BlockPos blockPos = entity.blockPosition();
			if (!(minecraft.level.isOutsideBuildHeight(blockPos.getY()) || minecraft.levelRenderer.isSectionCompiledAndVisible(blockPos, chunkFadeDuration))) return;

			final Vec3 iconPosition = entity.getPosition(this.partialTicks).add(0D, entity.getBbHeight() + Y_OFFSET, 0D);
			spottingIcons.add(Pair.of(iconPosition, icons));
		});
		if (spottingIcons.isEmpty()) return;

		spottingIcons.sort(Comparator.comparingDouble(positionAndIcons -> -positionAndIcons.getFirst().distanceTo(cameraPos)));
		for (Pair<Vec3, SpottingIcons> pairAndIcons : spottingIcons) {
			final Vec3 position = pairAndIcons.getFirst();
			final double distance = Math.sqrt(cameraPos.distanceToSqr(position));

			float startPos = 0F;
			float lastScale = 0F;

			for (SpottingIcon icon : pairAndIcons.getSecond()) {
				final float transparency = icon.attributes().calculateTransparency(distance);
				if (transparency <= 0F) continue;

				final float scale = icon.attributes().calculateScale(distance);
				if (scale <= 0F) continue;

				// Check if icon is in front of camera
				if (position.subtract(cameraPos).dot(cameraForward) <= 0D) continue;

				final Vec3 project = minecraft.gameRenderer.projectPointToScreen(position);
				if (project.z > 1D || project.x < -1D || project.x > 1D || project.y < -1D || project.y > 1D) continue;

				final float screenX = (float) ((project.x + 1D) / 2D * graphics.guiWidth());
				final float screenY = (float) ((1D - project.y) / 2D * graphics.guiHeight());
				final float scaleDifference = scale - lastScale;
				startPos += scaleDifference * ICON_HALF;
				startPos += ICON_SPACING;

				graphics.pose().pushMatrix();
				graphics.pose().translate(screenX, screenY - startPos);
				graphics.pose().pushMatrix();
				graphics.pose().scale(scale);
				graphics.pose().translate(-ICON_HALF, -ICON_HALF);
				graphics.blit(
					GuiPipeline.TEXTURED,
					icon.texture(),
					0, 0,
					0F, 0F,
					ICON_SIZE, ICON_SIZE,
					ICON_SIZE, ICON_SIZE,
					ARGB.colorFromFloat(transparency, 1F, 1F, 1F)
				);
				graphics.pose().popMatrix();
				graphics.pose().popMatrix();

				startPos += (scale * ICON_SIZE);
				lastScale = scale;
			}
		}
	}
}
