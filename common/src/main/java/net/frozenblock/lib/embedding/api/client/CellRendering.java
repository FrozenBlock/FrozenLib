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

package net.frozenblock.lib.embedding.api.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellLights;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.frozenblock.lib.embedding.impl.client.CellLightView;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.StillSprites;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@UtilityClass
public final class CellRendering {
	private static volatile List<Listener> listeners = List.of();
	private static volatile List<Listener> castListeners = List.of();
	private static volatile List<Consumer<BlockPos>> contentsListeners = List.of();
	private static volatile List<BiFunction<BlockState, BlockState, Boolean>> cullOverrides = List.of();
	private static volatile List<Function<TextureAtlasSprite, TextureAtlasSprite>> overlaysOf = List.of();
	private static volatile List<Function<TextureAtlasSprite, TextureAtlasSprite>> basesOf = List.of();
	private static volatile List<UnaryOperator<BakedQuad.MaterialInfo>> spriteMaterials = List.of();

	public static synchronized void registerPartListener(BiConsumer<BlockState, BlockState> begin, BiConsumer<BlockState, BlockState> end) {
		final List<Listener> updated = new ArrayList<>(listeners);
		updated.add(new Listener(begin, end));
		listeners = List.copyOf(updated);
	}

	/**
	 * Registers a listener called before and after the quads an overlay cast paints onto a block, with the painted and the casting block.
	 */
	public static synchronized void registerCastListener(BiConsumer<BlockState, BlockState> begin, BiConsumer<BlockState, BlockState> end) {
		final List<Listener> updated = new ArrayList<>(castListeners);
		updated.add(new Listener(begin, end));
		castListeners = List.copyOf(updated);
	}

	/**
	 * Registers a renderer's overlay sprites, such as emissive overlays, so retextured faces keep matching overlays.
	 * {@code overlayOf} maps a texture to its overlay and {@code baseOf} maps an overlay back to its texture; both return null when there is none.
	 */
	public static synchronized void registerSpriteOverlays(
		Function<TextureAtlasSprite, TextureAtlasSprite> overlayOf,
		Function<TextureAtlasSprite, TextureAtlasSprite> baseOf
	) {
		final List<Function<TextureAtlasSprite, TextureAtlasSprite>> overlays = new ArrayList<>(overlaysOf);
		overlays.add(overlayOf);
		overlaysOf = List.copyOf(overlays);
		final List<Function<TextureAtlasSprite, TextureAtlasSprite>> bases = new ArrayList<>(basesOf);
		bases.add(baseOf);
		basesOf = List.copyOf(bases);
	}

	/**
	 * Registers how a renderer bakes a quad's material from its sprite, such as emitted light, for the quads FrozenLib adds or retextures.
	 */
	public static synchronized void registerSpriteMaterial(UnaryOperator<BakedQuad.MaterialInfo> material) {
		final List<UnaryOperator<BakedQuad.MaterialInfo>> updated = new ArrayList<>(spriteMaterials);
		updated.add(material);
		spriteMaterials = List.copyOf(updated);
	}

	@ApiStatus.Internal
	public static boolean overlays() {
		return !overlaysOf.isEmpty();
	}

	@ApiStatus.Internal
	@Nullable
	public static TextureAtlasSprite overlayOf(TextureAtlasSprite sprite) {
		final List<Function<TextureAtlasSprite, TextureAtlasSprite>> found = overlaysOf;
		for (int i = 0; i < found.size(); i++) {
			final TextureAtlasSprite overlay = found.get(i).apply(sprite);
			if (overlay != null) return overlay;
		}
		return null;
	}

	@ApiStatus.Internal
	@Nullable
	public static TextureAtlasSprite baseOf(TextureAtlasSprite sprite) {
		final List<Function<TextureAtlasSprite, TextureAtlasSprite>> found = basesOf;
		for (int i = 0; i < found.size(); i++) {
			final TextureAtlasSprite base = found.get(i).apply(sprite);
			if (base != null) return base;
		}
		return null;
	}

	@ApiStatus.Internal
	public static BakedQuad.MaterialInfo material(BakedQuad.MaterialInfo info) {
		final List<UnaryOperator<BakedQuad.MaterialInfo>> materials = spriteMaterials;
		BakedQuad.MaterialInfo baked = info;
		for (int i = 0; i < materials.size(); i++) baked = materials.get(i).apply(baked);
		return baked;
	}

	/**
	 * @return the animated sprite that the given sprite is a still copy of, or null when it is not a still copy
	 */
	@ApiStatus.Internal
	@Nullable
	public static Identifier stillSource(Identifier sprite) {
		final StillSprites.Frame frame = StillSprites.frame(sprite);
		return frame == null ? null : frame.source();
	}

	/**
	 * @return which frame of its source sheet a still copy shows, or -1 when the sprite is not a still copy
	 */
	public static int stillFrame(Identifier sprite) {
		final StillSprites.Frame frame = StillSprites.frame(sprite);
		return frame == null ? -1 : frame.index();
	}

	public static boolean castListened() {
		return !castListeners.isEmpty();
	}

	@ApiStatus.Internal
	public static void beginCast(BlockState painted, BlockState caster) {
		final List<Listener> current = castListeners;
		for (int i = 0; i < current.size(); i++) current.get(i).begin().accept(painted, caster);
	}

	@ApiStatus.Internal
	public static void endCast(BlockState painted, BlockState caster) {
		final List<Listener> current = castListeners;
		for (int i = current.size() - 1; i >= 0; i--) current.get(i).end().accept(painted, caster);
	}

	/**
	 * Registers a listener called with a cell's position when its embeds, encased block or logged fluid change, and with a section's origin
	 * when a whole section arrives.
	 */
	public static synchronized void registerContentsListener(Consumer<BlockPos> listener) {
		final List<Consumer<BlockPos>> updated = new ArrayList<>(contentsListeners);
		updated.add(listener);
		contentsListeners = List.copyOf(updated);
	}

	/**
	 * Registers a check FrozenLib asks before culling a block's faces against a neighbor. It gets the drawn block and the neighbor and
	 * returns true to keep the faces on that side, false to cull them, or null to defer. The first non-null answer wins.
	 */
	public static synchronized void registerCullOverride(BiFunction<BlockState, BlockState, Boolean> override) {
		final List<BiFunction<BlockState, BlockState, Boolean>> updated = new ArrayList<>(cullOverrides);
		updated.add(override);
		cullOverrides = List.copyOf(updated);
	}

	@ApiStatus.Internal
	@Nullable
	public static Boolean cullOverride(BlockState state, BlockState neighbor) {
		final List<BiFunction<BlockState, BlockState, Boolean>> overrides = cullOverrides;
		for (int i = 0; i < overrides.size(); i++) {
			final Boolean decided = overrides.get(i).apply(state, neighbor);
			if (decided != null) return decided;
		}
		return null;
	}

	/**
	 * Passes each light source in the section that isn't in its block palette, such as embeds, encased blocks and logged fluids, to the
	 * consumer. Positions are section-relative and the same instance is reused between calls.
	 */
	public static void forEachLight(SectionCopy section, BiConsumer<BlockPos, BlockState> consumer) {
		((CellLightView) section).frozenLib$forEachLight(consumer);
	}

	/**
	 * Like {@link #forEachLight(SectionCopy, BiConsumer)}, for a section of a loaded chunk.
	 */
	public static void forEachLight(LevelChunkSection section, BiConsumer<BlockPos, BlockState> consumer) {
		CellLights.forEach(section, consumer);
	}

	@ApiStatus.Internal
	public static void contentsChanged(BlockPos pos) {
		final List<Consumer<BlockPos>> current = contentsListeners;
		for (int i = 0; i < current.size(); i++) current.get(i).accept(pos);
	}

	public static List<Embed> getParts(BlockGetter level, BlockPos pos) {
		return level instanceof CellPartRenderView view ? view.frozenLib$getParts(pos) : EmbeddedBlocksImpl.get(level, pos);
	}

	@Nullable
	public static BlockState getEncased(BlockGetter level, BlockPos pos) {
		return level instanceof CellPartRenderView view ? view.frozenLib$getEncased(pos) : EmbeddedBlocksImpl.encased(level, pos);
	}

	public static VoxelShape getContentsShape(BlockGetter level, BlockPos pos, Function<BlockState, VoxelShape> shape) {
		final List<Embed> parts = getParts(level, pos);
		final BlockState encased = getEncased(level, pos);
		if (parts.isEmpty() && encased == null) return Shapes.empty();

		VoxelShape contents = encased == null ? Shapes.empty() : shape.apply(encased);
		for (int i = 0; i < parts.size(); i++) {
			final Embed part = parts.get(i);
			final VoxelShape partShape = shape.apply(part.state());
			contents = Shapes.or(contents, part.offset().equals(Vec3.ZERO) ? partShape : StepSurfaces.cut(level, pos, part, partShape.move(part.offset())));
		}
		return contents;
	}

	@ApiStatus.Internal
	public static void beginPart(BlockState host, BlockState part) {
		final List<Listener> current = listeners;
		for (int i = 0; i < current.size(); i++) current.get(i).begin().accept(host, part);
	}

	@ApiStatus.Internal
	public static void endPart(BlockState host, BlockState part) {
		final List<Listener> current = listeners;
		for (int i = current.size() - 1; i >= 0; i--) current.get(i).end().accept(host, part);
	}

	private record Listener(BiConsumer<BlockState, BlockState> begin, BiConsumer<BlockState, BlockState> end) {}
}
