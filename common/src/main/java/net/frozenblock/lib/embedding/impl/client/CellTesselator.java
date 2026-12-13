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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.client.CellRendering;
import net.frozenblock.lib.embedding.impl.CellLines;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EncasedTile;
import net.frozenblock.lib.embedding.impl.MixedSlots;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class CellTesselator {
	private static final Direction[] DIRECTIONS = Direction.values();

	public static void tesselate(
		BlockAndTintGetter level,
		CellPartRenderView view,
		BlockPos pos,
		BlockState state,
		MemberDrawer members,
		PrimaryDrawer primary,
		Consumer<BlockEntity> blockEntities
	) {
		final CellLines.Reader lines = lineReader(level, view);
		final CellMemberModel.Lines primaryLines = lines(level, lines, pos, state, 0D);
		final List<Embed> liveParts = view.frozenLib$getParts(pos);
		final CellMemberModel.Lines[] partLines = new CellMemberModel.Lines[liveParts.size()];

		for (int i = 0; i < partLines.length; i++) {
			final Embed part = liveParts.get(i);
			if (part.isCentered()) partLines[i] = lines(level, lines, pos, part.state(), part.offset().y);
		}

		for (int i = 0; i < liveParts.size(); i++) {
			final Embed part = liveParts.get(i);
			if (!part.state().hasBlockEntity()) continue;

			final BlockEntity display = PartDisplays.tryGetBlockEntity(pos, part);
			if (display != null) blockEntities.accept(display);
		}

		final EncasedTile cell = view.frozenLib$getEncasedCell(pos);
		final boolean mixedTile = cell == null && MixedSlots.hasMarkers(liveParts);
		final boolean mixedPrimary = mixedTile && EmbedRulesImpl.mix(state).isPresent();
		final List<Embed> shownParts = mixedTile && !mixedPrimary ? MixedSlots.withoutMarkers(liveParts) : liveParts;
		final Embed mixedPart = mixedTile && !mixedPrimary ? MixedSlots.hostPart(state, liveParts) : null;
		final Drapes drapes = Drapes.at(level, view, pos, cell == null && shownParts.isEmpty() ? state : null);
		final Retextures textures = Retextures.forTile(level, view, pos, state, shownParts, cell);
		final EdgeCulling.Tile edges = cell == null ? EdgeCulling.forTile(level, contents(view), pos, state, shownParts) : null;
		final BuriedQuads.Tile buried = cell == null && !shownParts.isEmpty() && !mixedPrimary ? BuriedQuads.forTile(level, view, pos, state, shownParts) : null;

		CellMeshing.enter(pos);
		view.frozenLib$enter(pos);
		try {
			if (mixedPrimary) {
				final List<Embed> slotted = MixedSlots.withoutMarkers(liveParts);
				final Embed filler = filler(slotted);
				final CasingOverlay overlay = filler == null ? null : new CasingOverlay(drawnSides(level, pos, filler.state(), edges(edges, filler.state())));
				mixed(members, primary, state, liveParts, textures, overlay == null ? null : under(new Embed(state), pos, overlay));
				if (filler != null) drawFiller(members, state, filler, overlay, CasingClip.of(over(state, slotted)), textures, edges);
				return;
			}

			final Embed solid = cell == null ? solid(shownParts) : null;
			if (solid != null) {
				final CellMemberModel.Style style = CellMemberModel.Style.NONE.draped(drapes == null ? null : drapes.member(solid.state(), solid));
				member(members, state, solid.state(), Vec3.ZERO, style.retextured(retextures(textures, solid.state())).edged(edges(edges, solid.state())));
				return;
			}

			final boolean seeThrough = cell != null && EmbedRulesImpl.showsContents(state);
			final BlockState encased = cell != null && (seeThrough || EmbedRulesImpl.rendersOver(cell.state()))
				? cell.state()
				: null;
			final List<Embed> encasedParts = cell == null ? List.of() : drawnParts(cell.parts(), seeThrough);
			final List<Embed> parts = members(encasedParts, shownParts);
			final CellOcclusion.Filter[] filters = CellOcclusion.filters(state, cell != null, encased, parts);
			final Embed filler = cell == null
				? filler(shownParts)
				: null;
			final CasingOverlay overlay = seeThrough ? new CasingOverlay(drawnSides(level, pos, state, null))
				: filler != null
					? new CasingOverlay(drawnSides(level, pos, filler.state(), edges(edges, filler.state())))
					: null;
			final CasingClip clip = cell != null ? CasingClip.of(over(encased, encasedParts))
				: filler != null
					? CasingClip.of(over(state, shownParts))
					: null;
			int member = 1;
			if (seeThrough && cell.state().hasBlockEntity()) {
				final BlockEntity display = EncasedDisplays.tryGetBlockEntity(pos, cell);
				if (display != null) blockEntities.accept(display);
			}
			if (encased != null) {
				final CellMemberModel.Style style = inside(encased, pos, filter(filters, member++), seeThrough, overlay).stilled(true);
				member(members, state, encased, Vec3.ZERO, style.retextured(retextures(textures, encased)));
			}
			for (int i = 0; i < parts.size(); i++) {
				final Embed part = parts.get(i);
				final CellOcclusion.Filter filter = filter(filters, member++);
				if (part == filler) continue;

				final CellMemberModel.Style style = i >= encasedParts.size()
					? CellMemberModel.Style.filtered(filter)
						.stilled(false)
						.lined(partLines(liveParts, partLines, part))
						.underlaid(filler == null ? null : under(part, pos, overlay))
					: inside(part.state(), pos, filter, seeThrough, part.offset().equals(Vec3.ZERO) ? overlay : null)
						.stilled(true);

				final CellMemberModel.Style culled = (
					!part.offset().equals(Vec3.ZERO)
						? style.culled(culling(level, pos, part))
						: i >= encasedParts.size() && drapes != null
							? style.draped(drapes.member(part.state(), part))
							: style
				).retextured(retextures(textures, part.state()))
				.edged(i >= encasedParts.size() && part.offset().equals(Vec3.ZERO) ? edges(edges, part.state()) : null)
				.buried(buried(buried, part.state(), part.offset()));

				final List<float[]> footprints = footprints(state, part);
				if (part == mixedPart) {
					mixedPart(members, state, part, liveParts, culled, textures);
				} else if (footprints == null) {
					member(members, state, part.state(), part.offset(), culled);
				} else {
					for (float[] footprint : footprints) member(members, state, part.state(), part.offset(), culled.footprinted(footprint));
				}
			}

			final CellMemberModel.Style primaryStyle = filler == null
				? new CellMemberModel.Style(
					filter(filters, 0),
					null,
					overlay,
					clip,
					false,
					null,
					false,
					primaryLines
				)
				: new CellMemberModel.Style(
					filter(filters, 0),
					under(new Embed(state), pos, overlay),
					null,
					null,
					false,
					null,
					false,
					primaryLines
				);

			primary.draw(primaryStyle
				.draped(drapes == null ? null : drapes.member(state, null))
				.retextured(retextures(textures, state))
				.edged(edges(edges, state))
				.buried(buried == null || state.hasOffsetFunction() ? null : buried.primary()));
			if (filler != null) drawFiller(members, state, filler, overlay, clip, textures, edges);
		} finally {
			view.frozenLib$leave();
			CellMeshing.leave();
		}
	}

	public static BlockStateModel decorated(BlockAndTintGetter level, BlockPos pos, BlockState state, BlockStateModel model) {
		final boolean casts = Drapes.near(level, pos);
		final boolean textured = Retextures.retextures(state);
		final ModelFaces faces = ModelFaces.of(state, model);
		final boolean edged = EdgeCulling.tests(state, faces);
		if (!casts && !textured && !edged || hidden(level, pos, state, faces)) return model;

		final Drapes drapes = casts ? Drapes.at(level, null, pos, state) : null;
		final Retextures.Member textures = textured ? Retextures.forBlock(level, pos, state, faces.inner()) : null;
		final EdgeCulling.Member edges = edged ? EdgeCulling.forBlock(level, pos, state, model) : null;
		if (drapes == null && textures == null && edges == null) return model;
		return CellMemberModels.wrap(model, CellMemberModel.Style.NONE.draped(drapes == null ? null : drapes.member(state, null)).retextured(textures).edged(edges));
	}

	private static boolean hidden(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelFaces faces) {
		if (faces.inner() != 0) return false;

		final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		for (Direction side : DIRECTIONS) {
			if (Block.shouldRenderFace(state, level.getBlockState(neighbor.setWithOffset(pos, side)), side)) return false;
		}

		return true;
	}

	public static boolean movesVertices(Vec3 offset) {
		return !offset.equals(Vec3.ZERO) && CellMemberModels.movesVertices();
	}

	/**
	 * The whole tiles of {@code offset}; {@link CellMemberModel.Culling#shifted} moves vertices by the rest.
	 */
	public static Vec3 tiles(Vec3 offset) {
		return offset.equals(Vec3.ZERO) ? Vec3.ZERO : new Vec3(Mth.floor(offset.x + 1.0E-4D), Mth.floor(offset.y + 1.0E-4D), Mth.floor(offset.z + 1.0E-4D));
	}

	public static BlockPos litAt(BlockPos.MutableBlockPos scratch, BlockPos host, BlockState member, Vec3 tiles) {
		if (tiles.equals(Vec3.ZERO) || member.hasOffsetFunction()) return host;
		return scratch.setWithOffset(host, (int) tiles.x, (int) tiles.y, (int) tiles.z);
	}

	public static BlockStateModel model(BlockStateModel model, Vec3 offset, CellMemberModel.Style style) {
		return movesVertices(offset) ? CellMemberModels.moved(model, style, offset) : styled(model, style);
	}

	public static BlockStateModel styled(BlockStateModel model, CellMemberModel.Style style) {
		return style.changes() ? CellMemberModels.wrap(model, style) : model;
	}

	private static void drawFiller(
		MemberDrawer members,
		BlockState host,
		Embed filler,
		@Nullable CasingOverlay overlay,
		@Nullable CasingClip clip,
		@Nullable Retextures textures,
		@Nullable EdgeCulling.Tile edges
	) {
		final CellMemberModel.Style style = CellMemberModel.Style.NONE.stilled(false).cased(overlay, clip)
			.retextured(retextures(textures, filler.state()))
			.edged(edges(edges, filler.state()));
		member(members, host, filler.state(), Vec3.ZERO, style);
	}

	private static void mixed(MemberDrawer members, PrimaryDrawer primary, BlockState host, List<Embed> parts, @Nullable Retextures textures, @Nullable CasingOverlay under) {
		final List<BlockState> slots = MixedSlots.slotStates(host, parts);
		final float[] centers = centers(host);
		for (BlockState color : colors(slots)) {
			final CellMemberModel.Style style = CellMemberModel.Style.NONE.slotted(new CellMemberModel.Slots(centers, kept(slots, color)))
				.retextured(retextures(textures, color))
				.underlaid(under);
			if (color.equals(host)) {
				primary.draw(style);
			} else {
				member(members, host, color, Vec3.ZERO, style);
			}
		}
	}

	private static void mixedPart(MemberDrawer members, BlockState primary, Embed host, List<Embed> parts, CellMemberModel.Style style, @Nullable Retextures textures) {
		final List<BlockState> slots = MixedSlots.slotStates(host.state(), parts);
		final float[] centers = centers(host.state());
		for (BlockState color : colors(slots)) {
			member(members, primary, color, host.offset(), style.slotted(new CellMemberModel.Slots(centers, kept(slots, color))).retextured(retextures(textures, color)));
		}
	}

	private static float[] centers(BlockState host) {
		final List<Vec3> centers = MixedSlots.centers(host);
		final float[] packed = new float[centers.size() * 2];
		for (int i = 0; i < centers.size(); i++) {
			packed[i * 2] = (float) centers.get(i).x;
			packed[i * 2 + 1] = (float) centers.get(i).z;
		}
		return packed;
	}

	private static List<BlockState> colors(List<BlockState> slots) {
		final List<BlockState> colors = new ArrayList<>();
		for (BlockState slot : slots) {
			if (!colors.contains(slot)) colors.add(slot);
		}
		return colors;
	}

	private static int kept(List<BlockState> slots, BlockState color) {
		int kept = 0;
		for (int i = 0; i < slots.size(); i++) {
			if (slots.get(i).equals(color)) kept |= 1 << i;
		}
		return kept;
	}

	private static @Nullable Retextures.Member retextures(@Nullable Retextures textures, BlockState state) {
		return textures == null ? null : textures.member(state);
	}

	private static @Nullable EdgeCulling.Member edges(@Nullable EdgeCulling.Tile edges, BlockState state) {
		return edges == null ? null : edges.member(state);
	}

	private static EdgeCulling.Contents contents(CellPartRenderView view) {
		return new EdgeCulling.Contents() {
			@Override
			public List<Embed> parts(BlockPos pos) {
				return view.frozenLib$getParts(pos);
			}

			@Override
			public @Nullable BlockState encased(BlockPos pos) {
				return view.frozenLib$getEncased(pos);
			}
		};
	}

	private static void member(MemberDrawer members, BlockState host, BlockState state, Vec3 offset, CellMemberModel.Style style) {
		if (state.getRenderShape() != RenderShape.MODEL) return;

		CellRendering.beginPart(host, state);
		try {
			members.draw(state, offset, style);
		} finally {
			CellRendering.endPart(host, state);
		}
	}

	/**
	 * @return the areas a layer on a step is drawn in, as {minX, minZ, maxX, maxZ, drop}, the drop being how onReachesTooFar below the step
	 * a lower step joined to it rests
	 */
	private static @Nullable List<float[]> footprints(BlockState host, Embed part) {
		if (!part.layer() || part.offset().y <= 0D || !part.isCentered() || !StepSurfaces.stepped(host)) return null;
		final StepSurfaces.Step step = StepSurfaces.layerAt(host, part.offset().y);
		if (step == null) return null;
		final List<float[]> footprints = new ArrayList<>(step.footings().size());
		for (StepSurfaces.Footing footing : step.footings()) {
			footprints.add(new float[]{(float) footing.minX(), (float) footing.minZ(), (float) footing.maxX(), (float) footing.maxZ(), (float) (step.height() - footing.height())});
		}
		return footprints;
	}

	private static @Nullable BuriedQuads.Member buried(@Nullable BuriedQuads.Tile tile, BlockState state, Vec3 offset) {
		return tile == null || state.hasOffsetFunction() ? null : tile.member(offset);
	}

	private static @Nullable CellOcclusion.Filter filter(CellOcclusion.Filter @Nullable [] filters, int member) {
		return filters == null ? null : filters[member];
	}

	private static CellMemberModel.Style inside(BlockState state, BlockPos pos, @Nullable CellOcclusion.Filter filter, boolean seeThrough, @Nullable CasingOverlay overlay) {
		if (EmbedRulesImpl.rendersOver(state)) return new CellMemberModel.Style(filter, null, null, null, !seeThrough, null, false, null);
		return new CellMemberModel.Style(filter, state.getOffset(pos).equals(Vec3.ZERO) ? overlay : null, null, null, false, null, false, null);
	}

	private static @Nullable CellMemberModel.Lines partLines(List<Embed> parts, CellMemberModel.Lines[] lines, Embed part) {
		final int index = parts.indexOf(part);
		return index < 0 ? null : lines[index];
	}

	private static CellLines.Reader lineReader(BlockAndTintGetter level, CellPartRenderView view) {
		return new CellLines.Reader() {
			@Override
			public BlockState primary(BlockPos pos) {
				return level.getBlockState(pos);
			}

			@Override
			public List<Embed> parts(BlockPos pos, BlockState primary) {
				return view.frozenLib$getParts(pos);
			}
		};
	}

	private static @Nullable CellMemberModel.Lines lines(BlockAndTintGetter level, CellLines.Reader reader, BlockPos pos, BlockState state, double height) {
		if (state.is(Blocks.REDSTONE_WIRE)) {
			float[] risers = null;
			for (Direction direction : Direction.Plane.HORIZONTAL) {
				if (state.getValue(RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(direction)) != RedstoneSide.UP) continue;

				final double climb = CellLines.climb(reader, level, pos, pos.getY() + height, state, direction);
				if (!CellLines.isPartial(climb)) continue;

				if (risers == null) risers = CellMemberModel.Lines.noRisers();
				risers[direction.get2DDataValue()] = (float) climb;
			}
			return risers == null ? null : new CellMemberModel.Lines(risers, 1F);
		}
		if (!(state.getBlock() instanceof BaseRailBlock rail)) return null;

		final Direction up = CellLines.ascending(state.getValue(rail.getShapeProperty()));
		if (up == null) return null;

		final double climb = CellLines.climb(reader, level, pos, pos.getY() + height, state, up);
		return CellLines.isPartial(climb) ? new CellMemberModel.Lines(CellMemberModel.Lines.noRisers(), (float) climb) : null;
	}

	private static List<Embed> drawnParts(List<Embed> parts, boolean seeThrough) {
		if (seeThrough || parts.isEmpty()) return parts;

		final List<Embed> drawn = new ArrayList<>(parts.size());
		for (Embed part : parts) {
			if (part.offset().equals(Vec3.ZERO) && EmbedRulesImpl.rendersOver(part.state())) drawn.add(part);
		}
		return drawn;
	}

	private static List<BlockState> over(@Nullable BlockState encased, List<Embed> parts) {
		final List<BlockState> over = new ArrayList<>(parts.size() + 1);
		if (encased != null && EmbedRulesImpl.rendersOver(encased)) over.add(encased);
		for (Embed part : parts) {
			if (part.offset().equals(Vec3.ZERO) && EmbedRulesImpl.rendersOver(part.state())) over.add(part.state());
		}
		return over;
	}

	private static @Nullable Embed filler(List<Embed> parts) {
		for (Embed part : parts) {
			if (CellPartRules.isFillerPart(part) && part.state().getRenderShape() == RenderShape.MODEL && !part.state().isSolidRender()) return part;
		}
		return null;
	}

	private static @Nullable CasingOverlay under(Embed part, BlockPos pos, @Nullable CasingOverlay overlay) {
		if (overlay == null || !part.offset().equals(Vec3.ZERO) || EmbedRulesImpl.rendersOver(part.state())) return null;
		return part.state().getOffset(pos).equals(Vec3.ZERO) ? overlay : null;
	}

	private static @Nullable Embed solid(List<Embed> parts) {
		for (Embed part : parts) {
			if (part.offset().equals(Vec3.ZERO) && part.state().isSolidRender()) return part;
		}
		return null;
	}

	private static CellMemberModel.Culling culling(BlockAndTintGetter level, BlockPos pos, Embed part) {
		final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		final VoxelShape[] faces = new VoxelShape[DIRECTIONS.length];
		int skipped = 0;
		for (Direction direction : DIRECTIONS) {
			final BlockState other = level.getBlockState(neighbor.setWithOffset(pos, direction));
			faces[direction.ordinal()] = other.getFaceOcclusionShape(direction.getOpposite());
			if (part.state().skipRendering(other, direction)) skipped |= CellMemberModel.side(direction);
		}

		return new CellMemberModel.Culling(part.offset(), faces, skipped);
	}

	private static int drawnSides(BlockAndTintGetter level, BlockPos pos, BlockState casing, @Nullable EdgeCulling.Member edges) {
		final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		int sides = 0;
		for (Direction direction : DIRECTIONS) {
			if (!Block.shouldRenderFace(casing, level.getBlockState(neighbor.setWithOffset(pos, direction)), direction)) continue;
			if (edges != null && edges.culls(
				direction,
				side(direction, Direction.Axis.X, 0F), side(direction, Direction.Axis.Y, 0F), side(direction, Direction.Axis.Z, 0F),
				side(direction, Direction.Axis.X, 1F), side(direction, Direction.Axis.Y, 1F), side(direction, Direction.Axis.Z, 1F)
			)) {
				continue;
			}
			sides |= CellMemberModel.side(direction);
		}

		return sides;
	}

	private static float side(Direction face, Direction.Axis axis, float across) {
		return face.getAxis() == axis ? CasingOverlay.plane(face) : across;
	}

	private static List<Embed> members(List<Embed> encased, List<Embed> parts) {
		if (encased.isEmpty()) return parts;
		if (parts.isEmpty()) return encased;

		final List<Embed> members = new ArrayList<>(encased.size() + parts.size());
		members.addAll(encased);
		members.addAll(parts);
		return members;
	}

	public interface MemberDrawer {
		void draw(BlockState state, Vec3 offset, CellMemberModel.Style style);
	}

	public interface PrimaryDrawer {
		void draw(CellMemberModel.Style style);
	}
}
