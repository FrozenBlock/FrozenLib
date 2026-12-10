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

package net.frozenblock.lib.screenshake.api.client;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.screenshake.api.ScreenShake;
import net.frozenblock.lib.screenshake.api.ScreenShakes;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
@ClientOnly
public final class ClientScreenShaker {
	private static float prevYRot;
	private static float yRot;
	private static float prevXRot;
	private static float xRot;
	private static float prevZRot;
	private static float zRot;

	public static void tick(Minecraft minecraft, ClientLevel level) {
		prevYRot = yRot;
		prevXRot = xRot;
		prevZRot = zRot;

		if (minecraft.isPaused()) return;
		if (!level.tickRateManager().runsNormally()) {
			scaleBackCurrentRotations(0.25F);
			return;
		}

		final Vec3 cameraPos = minecraft.gameRenderer.mainCamera().position();
		final long gameTime = level.getGameTime();
		float highestIntensity = 0;
		float totalIntensity = 0;
		int count = 0;

		final List<ScreenShake> levelShakes = ScreenShakes.get(level).screenShakes();
		for (int i = 0; i < levelShakes.size(); i++) {
			final float shakeIntensity = levelShakes.get(i).calculateIntensityAt(cameraPos, gameTime);
			if (shakeIntensity <= 0) continue;
			totalIntensity += shakeIntensity;
			highestIntensity = Math.max(shakeIntensity, highestIntensity);
			count += 1;
		}

		for (Entity entity : level.entitiesForRendering()) {
			final List<ScreenShake> entityShakes = ScreenShakes.get(entity).screenShakes();
			for (int i = 0; i < entityShakes.size(); i++) {
				final float shakeIntensity = entityShakes.get(i).calculateIntensityAt(cameraPos, gameTime, entity);
				if (shakeIntensity <= 0) continue;
				totalIntensity += shakeIntensity;
				highestIntensity = Math.max(shakeIntensity, highestIntensity);
				count += 1;
			}
		}

		final RandomSource random = level.getRandom();
		final Window window = minecraft.getWindow();
		final float intensity = (count > 0 && totalIntensity != 0 && highestIntensity != 0)
			? (highestIntensity + ((totalIntensity / count) * 0.5F))
			: 0F;
		yRot += (Mth.nextFloat(random, -intensity, intensity) * ((float) window.getWidth() / (float) window.getHeight()) - yRot) * 0.65F;
		xRot += (Mth.nextFloat(random, -intensity, intensity) - xRot) * 0.65F;
		zRot += (Mth.nextFloat(random, -intensity, intensity) - zRot) * 0.65F;
	}

	public static void reset() {
		prevXRot = 0F;
		prevYRot = 0F;
		prevZRot = 0F;
		xRot = 0F;
		yRot = 0F;
		zRot = 0F;
	}

	public static void scaleBackCurrentRotations(float scalePerTick) {
		xRot += (0F - xRot) * scalePerTick;
		yRot += (0F - yRot) * scalePerTick;
		zRot += (0F - zRot) * scalePerTick;
	}

	public static void apply(PoseStack poseStack, float partialTicks) {
		poseStack.rotate(Axis.XP.rotationDegrees(Mth.lerp(partialTicks, prevYRot, yRot)));
		poseStack.rotate(Axis.YP.rotationDegrees(Mth.lerp(partialTicks, prevXRot, xRot)));
		poseStack.rotate(Axis.ZP.rotationDegrees(Mth.lerp(partialTicks, prevZRot, zRot)));
	}
}
