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

import it.unimi.dsi.fastutil.objects.Object2ByteLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class CellOcclusion {
	private static final double DEPTH = 1.0E-3;
	private static final double FLAT = 1.0E-4;
	private static final int MAX_CELLS = 4096;
	private static final int MAX_CACHED = 2048;
	private static final byte UNKNOWN = 0;
	private static final byte YES = 1;
	private static final byte NO = 2;
	private static final Object UNCOVERED = new Object();
	private static final Map<Composition, Cell> CELLS = new ConcurrentHashMap<>();
	private static final EmbedThreadLocal<Lookups> LOOKUPS = EmbedThreadLocal.withInitial(Lookups::new);

	public static Filter @Nullable [] filters(BlockState primary, @Nullable BlockState encased, List<Embed> parts) {
		return filters(primary, encased != null, encased, parts);
	}

	public static Filter @Nullable [] filters(BlockState primary, boolean casing, @Nullable BlockState encased, List<Embed> parts) {
		if (parts.isEmpty() && encased == null) return null;
		return cell(primary, casing, encased, parts).filters();
	}

	public static VoxelShape face(BlockState primary, @Nullable BlockState encased, List<Embed> parts, Direction direction) {
		return cell(primary, encased != null, encased, parts).faces()[direction.ordinal()];
	}

	public static boolean hidden(Filter filter, Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
		final Lookups lookups = LOOKUPS.get();
		final Quad quad = lookups.quad.set(filter, face, minX, minY, minZ, maxX, maxY, maxZ);
		final byte cached = lookups.hidden.getAndMoveToFirst(quad);
		if (cached != UNKNOWN) return cached == YES;

		final boolean hidden = filter.hides(face, minX, minY, minZ, maxX, maxY, maxZ);
		if (lookups.hidden.size() >= MAX_CACHED) lookups.hidden.removeLastByte();
		lookups.hidden.putAndMoveToFirst(quad.copy(), hidden ? YES : NO);
		return hidden;
	}

	/**
	 * @return the uncovered parts of the face: null when nothing covers it, empty when all of it is covered; shared between calls for
	 * the same quad
	 */
	@SuppressWarnings("unchecked")
	public static @Nullable List<float[]> visible(Filter filter, Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
		final Lookups lookups = LOOKUPS.get();
		final Quad quad = lookups.quad.set(filter, face, minX, minY, minZ, maxX, maxY, maxZ);
		final Object cached = lookups.visible.getAndMoveToFirst(quad);
		if (cached != null) return cached == UNCOVERED ? null : (List<float[]>) cached;

		final List<float[]> visible = filter.visible(face, minX, minY, minZ, maxX, maxY, maxZ);
		if (lookups.visible.size() >= MAX_CACHED) lookups.visible.removeLast();
		lookups.visible.putAndMoveToFirst(quad.copy(), visible == null ? UNCOVERED : visible);
		return visible;
	}

	public static boolean showsAgainst(VoxelShape face, VoxelShape occluder) {
		final Lookups lookups = LOOKUPS.get();
		final FacePair pair = lookups.pair.set(face, occluder);
		final byte cached = lookups.faces.getAndMoveToFirst(pair);
		if (cached != UNKNOWN) return cached == YES;

		final boolean shows = Shapes.joinIsNotEmpty(face, occluder, BooleanOp.ONLY_FIRST);
		if (lookups.faces.size() >= MAX_CACHED) lookups.faces.removeLastByte();
		lookups.faces.putAndMoveToFirst(new FacePair().set(face, occluder), shows ? YES : NO);
		return shows;
	}

	private static Cell cell(BlockState primary, boolean casing, @Nullable BlockState encased, List<Embed> parts) {
		if (CELLS.size() >= MAX_CELLS) CELLS.clear();
		return CELLS.computeIfAbsent(new Composition(primary, casing, encased, parts), CellOcclusion::build);
	}

	private static Cell build(Composition composition) {
		final List<BlockState> states = new ArrayList<>(composition.parts().size() + 2);
		final List<Vec3> offsets = new ArrayList<>(composition.parts().size() + 2);
		final List<Embed> members = new ArrayList<>(composition.parts().size() + 2);
		states.add(composition.primary());
		offsets.add(Vec3.ZERO);
		members.add(null);
		if (composition.encased() != null) {
			states.add(composition.encased());
			offsets.add(Vec3.ZERO);
			members.add(null);
		}
		for (Embed part : composition.parts()) {
			states.add(part.state());
			offsets.add(part.offset());
			members.add(part);
		}

		final boolean casing = composition.casing();
		final int count = states.size();
		final VoxelShape[] occlusion = new VoxelShape[count];
		for (int i = 0; i < count; i++) {
			occlusion[i] = !(casing && i == 0) && isOccluder(states.get(i))
				? cut(composition.primary(), members.get(i), states.get(i).getOcclusionShape().move(offsets.get(i)))
				: Shapes.empty();
		}

		final Filter[] filters = new Filter[count];
		for (int i = 0; i < count; i++) {
			final BlockState state = states.get(i);
			if ((casing && i == 0) || state.getRenderShape() != RenderShape.MODEL || state.hasOffsetFunction()) continue;

			final Vec3 back = offsets.get(i).reverse();
			final VoxelShape shape = cut(composition.primary(), members.get(i), state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).move(offsets.get(i)));
			VoxelShape others = Shapes.empty();
			final List<Overlap> overlaps = new ArrayList<>();
			for (int j = 0; j < count; j++) {
				if (j == i || occlusion[j].isEmpty()) continue;

				others = Shapes.or(others, occlusion[j]);
				if (Shapes.joinIsNotEmpty(occlusion[j], shape, BooleanOp.AND)) overlaps.add(new Overlap(occlusion[j].move(back), j < i));
			}
			if (!others.isEmpty()) filters[i] = new Filter(others.move(back), List.copyOf(overlaps), shape.move(back));
		}

		return new Cell(filters, faces(composition));
	}

	private static VoxelShape[] faces(Composition composition) {
		final VoxelShape[] faces = new VoxelShape[Direction.values().length];
		for (Direction direction : Direction.values()) {
			VoxelShape face = composition.primary().getFaceOcclusionShape(direction);
			if (composition.encased() != null) face = Shapes.or(face, composition.encased().getFaceOcclusionShape(direction));
			for (Embed part : composition.parts()) {
				if (part.offset().equals(Vec3.ZERO)) face = Shapes.or(face, part.state().getFaceOcclusionShape(direction));
			}
			faces[direction.ordinal()] = Shapes.joinIsNotEmpty(Shapes.block(), face, BooleanOp.ONLY_FIRST) ? face : Shapes.block();
		}
		return faces;
	}

	private static VoxelShape cut(BlockState primary, @Nullable Embed member, VoxelShape shape) {
		return member == null ? shape : StepSurfaces.cut(primary, member, shape);
	}

	private static boolean isOccluder(BlockState state) {
		return state.getRenderShape() == RenderShape.MODEL && state.canOcclude() && !state.hasOffsetFunction();
	}

	private static VoxelShape slab(Direction.Axis axis, double from, double to, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		final double min = Math.min(from, to);
		final double max = Math.max(from, to);
		return switch (axis) {
			case X -> Shapes.box(min, minY, minZ, max, maxY, maxZ);
			case Y -> Shapes.box(minX, min, minZ, maxX, max, maxZ);
			case Z -> Shapes.box(minX, minY, min, maxX, maxY, max);
		};
	}

	public static final class Filter {
		private final VoxelShape others;
		private final List<Overlap> overlaps;
		private final VoxelShape own;

		private Filter(VoxelShape others, List<Overlap> overlaps, VoxelShape own) {
			this.others = others;
			this.overlaps = overlaps;
			this.own = own;
		}

		private @Nullable List<float[]> visible(Direction face, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
			if (!this.overlaps.isEmpty()) return null;
			final Direction.Axis axis = face.getAxis();
			if (axis.choose(maxX - minX, maxY - minY, maxZ - minZ) > FLAT) return null;
			if ((axis != Direction.Axis.X && maxX - minX < FLAT)
				|| (axis != Direction.Axis.Y && maxY - minY < FLAT)
				|| (axis != Direction.Axis.Z && maxZ - minZ < FLAT)
			) {
				return null;
			}

			final double plane = (axis.choose(minX, minY, minZ) + axis.choose(maxX, maxY, maxZ)) / 2D;
			final double depth = face.getAxisDirection().getStep() * DEPTH;
			final VoxelShape slab = slab(axis, plane, plane + depth, minX, minY, minZ, maxX, maxY, maxZ);
			if (!Shapes.joinIsNotEmpty(slab, this.others, BooleanOp.AND)) return null;

			final List<float[]> visible = new ArrayList<>();
			for (AABB box : Shapes.join(slab, this.others, BooleanOp.ONLY_FIRST).toAabbs()) {
				visible.add(new float[]{
					axis == Direction.Axis.X ? (float) plane : (float) box.minX,
					axis == Direction.Axis.Y ? (float) plane : (float) box.minY,
					axis == Direction.Axis.Z ? (float) plane : (float) box.minZ,
					axis == Direction.Axis.X ? (float) plane : (float) box.maxX,
					axis == Direction.Axis.Y ? (float) plane : (float) box.maxY,
					axis == Direction.Axis.Z ? (float) plane : (float) box.maxZ
				});
			}

			return visible;
		}

		private boolean hides(Direction face, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
			final Direction.Axis axis = face.getAxis();
			if (axis.choose(maxX - minX, maxY - minY, maxZ - minZ) > FLAT) return false;
			if ((axis != Direction.Axis.X && maxX - minX < FLAT)
				|| (axis != Direction.Axis.Y && maxY - minY < FLAT)
				|| (axis != Direction.Axis.Z && maxZ - minZ < FLAT)
			) {
				return false;
			}

			final double plane = (axis.choose(minX, minY, minZ) + axis.choose(maxX, maxY, maxZ)) / 2D;
			final double depth = face.getAxisDirection().getStep() * DEPTH;
			if (!Shapes.joinIsNotEmpty(slab(axis, plane, plane + depth, minX, minY, minZ, maxX, maxY, maxZ), this.others, BooleanOp.ONLY_FIRST)) return true;
			if (this.overlaps.isEmpty()) return false;

			final VoxelShape behind = slab(axis, plane - depth, plane, minX, minY, minZ, maxX, maxY, maxZ);
			for (Overlap overlap : this.overlaps) {
				if (Shapes.joinIsNotEmpty(behind, overlap.shape(), BooleanOp.ONLY_FIRST)) continue;
				if (overlap.before()) return true;

				final VoxelShape section = Shapes.join(overlap.shape(), slab(axis, plane - depth, plane, -1D, -1D, -1D, 2D, 2D, 2D), BooleanOp.AND);
				if (Shapes.joinIsNotEmpty(section, this.own, BooleanOp.ONLY_FIRST)) return true;
			}

			return false;
		}
	}

	private record Cell(Filter[] filters, VoxelShape[] faces) {}

	private record Overlap(VoxelShape shape, boolean before) {}

	private record Composition(BlockState primary, boolean casing, @Nullable BlockState encased, List<Embed> parts) {}

	private static final class Lookups {
		private final Quad quad = new Quad();
		private final FacePair pair = new FacePair();
		private final Object2ByteLinkedOpenHashMap<Quad> hidden = new Object2ByteLinkedOpenHashMap<>(MAX_CACHED, 0.25F) {
			@Override
			protected void rehash(int newN) {}
		};
		private final Object2ObjectLinkedOpenHashMap<Quad, Object> visible = new Object2ObjectLinkedOpenHashMap<>(MAX_CACHED, 0.25F) {
			@Override
			protected void rehash(int newN) {}
		};
		private final Object2ByteLinkedOpenHashMap<FacePair> faces = new Object2ByteLinkedOpenHashMap<>(MAX_CACHED, 0.25F) {
			@Override
			protected void rehash(int newN) {}
		};
	}

	private static final class Quad {
		private Filter filter;
		private Direction face;
		private float minX;
		private float minY;
		private float minZ;
		private float maxX;
		private float maxY;
		private float maxZ;

		private Quad set(Filter filter, Direction face, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
			this.filter = filter;
			this.face = face;
			this.minX = minX;
			this.minY = minY;
			this.minZ = minZ;
			this.maxX = maxX;
			this.maxY = maxY;
			this.maxZ = maxZ;
			return this;
		}

		private Quad copy() {
			return new Quad().set(this.filter, this.face, this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Quad quad && quad.filter == this.filter && quad.face == this.face
				&& Float.floatToIntBits(quad.minX) == Float.floatToIntBits(this.minX) && Float.floatToIntBits(quad.minY) == Float.floatToIntBits(this.minY)
				&& Float.floatToIntBits(quad.minZ) == Float.floatToIntBits(this.minZ) && Float.floatToIntBits(quad.maxX) == Float.floatToIntBits(this.maxX)
				&& Float.floatToIntBits(quad.maxY) == Float.floatToIntBits(this.maxY) && Float.floatToIntBits(quad.maxZ) == Float.floatToIntBits(this.maxZ);
		}

		@Override
		public int hashCode() {
			int hash = System.identityHashCode(this.filter) * 31 + this.face.ordinal();
			hash = hash * 31 + Float.floatToIntBits(this.minX);
			hash = hash * 31 + Float.floatToIntBits(this.minY);
			hash = hash * 31 + Float.floatToIntBits(this.minZ);
			hash = hash * 31 + Float.floatToIntBits(this.maxX);
			hash = hash * 31 + Float.floatToIntBits(this.maxY);
			return hash * 31 + Float.floatToIntBits(this.maxZ);
		}
	}

	private static final class FacePair {
		private VoxelShape face;
		private VoxelShape occluder;

		private FacePair set(VoxelShape face, VoxelShape occluder) {
			this.face = face;
			this.occluder = occluder;
			return this;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof FacePair pair && pair.face == this.face && pair.occluder == this.occluder;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(this.face) * 31 + System.identityHashCode(this.occluder);
		}
	}
}
