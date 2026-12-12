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

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.mixin.client.model.overlay.SpriteContentsAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class StillSprites {
	private static final String PREFIX = FrozenLibConstants.MOD_ID + "_still/";
	private static volatile Map<Identifier, TextureAtlasSprite> stills = Map.of();
	private static final Map<Identifier, Frame> FRAMES = new ConcurrentHashMap<>();

	public static Identifier stillId(Identifier sprite) {
		return sprite.withPrefix(PREFIX);
	}

	public static List<SpriteContents> withStills(List<SpriteContents> sprites) {
		List<SpriteContents> all = null;
		for (SpriteContents contents : sprites) {
			if (!contents.isAnimated()) continue;
			final SpriteContents still = firstFrame(contents);
			if (still == null) continue;
			if (all == null) all = new ArrayList<>(sprites);
			all.add(still);
		}
		return all == null ? sprites : all;
	}

	public static void discard(List<SpriteContents> stills) {
		for (SpriteContents still : stills) {
			FRAMES.remove(still.name());
			still.close();
		}
	}

	private static @Nullable SpriteContents firstFrame(SpriteContents contents) {
		final NativeImage original = ((SpriteContentsAccessor) contents).frozenLib$getOriginalImage();
		final int width = contents.width();
		final int height = contents.height();
		final int perRow = original.getWidth() / width;
		if (perRow <= 0 || contents.getUniqueFrames().isEmpty()) return null;

		final int frame = contents.getUniqueFrames().getInt(0);
		final NativeImage image = new NativeImage(width, height, false);
		original.copyRect(image, frame % perRow * width, frame / perRow * height, 0, 0, width, height, false, false);
		final Identifier still = stillId(contents.name());
		FRAMES.put(still, new Frame(contents.name(), frame, width, height, original.getWidth()));
		return new SpriteContents(still, new FrameSize(width, height), image);
	}

	public static @Nullable Frame frame(Identifier still) {
		return still.getPath().startsWith(PREFIX) ? FRAMES.get(still) : null;
	}

	public static Identifier sourceFile(Identifier file) {
		final String prefix = "textures/" + PREFIX;
		final String path = file.getPath();
		return path.startsWith(prefix) ? file.withPath("textures/" + path.substring(prefix.length())) : file;
	}

	/**
	 * @return the still copy's frame cropped from {@code sheet}, or the sheet itself when it doesn't fit
	 */
	public static NativeImage crop(Frame frame, NativeImage sheet) {
		final int scale = sheet.getWidth() / frame.sheetWidth();
		if (scale <= 0 || sheet.getWidth() != frame.sheetWidth() * scale) return sheet;
		final int width = frame.width() * scale;
		final int height = frame.height() * scale;
		final int perRow = frame.sheetWidth() / frame.width();
		final int x = frame.index() % perRow * width;
		final int y = frame.index() / perRow * height;
		if (x + width > sheet.getWidth() || y + height > sheet.getHeight()) return sheet;
		final NativeImage cropped = new NativeImage(width, height, false);
		sheet.copyRect(cropped, x, y, 0, 0, width, height, false, false);
		return cropped;
	}

	public static void register(Map<Identifier, TextureAtlasSprite> regions) {
		final Map<Identifier, TextureAtlasSprite> found = new HashMap<>();
		for (TextureAtlasSprite sprite : regions.values()) {
			if (!sprite.contents().isAnimated()) continue;
			final TextureAtlasSprite still = regions.get(stillId(sprite.contents().name()));
			if (still == null) continue;
			found.put(sprite.contents().name(), still);
		}
		stills = Map.copyOf(found);
	}

	public static @Nullable TextureAtlasSprite still(TextureAtlasSprite sprite) {
		return sprite.contents().isAnimated() ? stills.get(sprite.contents().name()) : null;
	}

	public static float u(TextureAtlasSprite from, TextureAtlasSprite to, float u) {
		return to.getU0() + (u - from.getU0()) / (from.getU1() - from.getU0()) * (to.getU1() - to.getU0());
	}

	public static float v(TextureAtlasSprite from, TextureAtlasSprite to, float v) {
		return to.getV0() + (v - from.getV0()) / (from.getV1() - from.getV0()) * (to.getV1() - to.getV0());
	}

	public static BakedQuad still(BakedQuad quad) {
		final BakedQuad.MaterialInfo info = quad.materialInfo();
		final TextureAtlasSprite sprite = info.sprite();
		final TextureAtlasSprite still = still(sprite);
		if (still == null) return quad;

		return new BakedQuad(
			quad.position0(),
			quad.position1(),
			quad.position2(),
			quad.position3(),
			remap(sprite, still, quad.packedUV0()),
			remap(sprite, still, quad.packedUV1()),
			remap(sprite, still, quad.packedUV2()),
			remap(sprite, still, quad.packedUV3()),
			quad.direction(),
			new BakedQuad.MaterialInfo(
				still,
				info.layer(),
				info.itemRenderType(),
				info.itemGlintRenderType(),
				info.itemGlintSpecialRenderType(),
				info.tintIndex(),
				info.shadeDirectionOverride(),
				info.lightEmission()
			)
		);
	}

	private static long remap(TextureAtlasSprite from, TextureAtlasSprite to, long packed) {
		return UVPair.pack(u(from, to, UVPair.unpackU(packed)), v(from, to, UVPair.unpackV(packed)));
	}

	public record Frame(Identifier source, int index, int width, int height, int sheetWidth) {}
}
