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

package net.frozenblock.lib.block.impl.shape;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public final class ShapeGetter {
	static final AABB BLOCK = new AABB(0D, 0D, 0D, 1D, 1D, 1D);
	static final AABB REACH = new AABB(-1D, -1D, -1D, 2D, 2D, 2D);
	private static final int OWN_BLOCK = 1 << bit(0, 0, 0);
	private static final ShapeGetter[] NO_PARTS = new ShapeGetter[0];
	private static final int MOVES = 256;
	private final Mode mode;
	private final Role role;
	@Nullable private final VoxelShape fixed;
	@Nullable private final VoxelShape fixedCell;
	private final ShapeGetter[] parts;
	@Nullable private final AABB region;
	private final boolean cutAtReach;
	private final boolean needsOwn;
	@Nullable private final Moved still;
	@Nullable private final AABB reachBounds;
	@Nullable private Cut reached;
	@Nullable private Cut cut;
	@Nullable private Joined joined;
	@Nullable private Moved[] moves;

	private ShapeGetter(Mode mode, Role role, @Nullable VoxelShape fixed, ShapeGetter[] parts, @Nullable AABB region, boolean cutAtReach) {
		this.mode = mode;
		this.role = role;
		this.fixed = fixed;
		this.fixedCell = fixed == null || role != Role.SELECTION ? fixed : within(fixed, BLOCK);
		this.parts = parts;
		this.region = region;
		this.cutAtReach = cutAtReach;
		boolean needsOwn = mode == Mode.OWN || mode == Mode.SELECTION;
		for (ShapeGetter part : parts) needsOwn |= part.needsOwn;
		this.needsOwn = needsOwn;
		this.still = mode == Mode.OFFSET ? new Moved(0D, 0D, 0D, fixed, this.fixedCell) : null;
		this.reachBounds = role == Role.OUTLINE ? null : this.bounds();
	}

	public static ShapeGetter fixed(VoxelShape shape, Role role, boolean cutAtReach) {
		if (role == Role.OUTLINE) return new ShapeGetter(Mode.FIXED, role, shape, NO_PARTS, null, false);

		final VoxelShape reaching = within(shape, REACH);
		return new ShapeGetter(Mode.FIXED, role, reaching, NO_PARTS, REACH, cutAtReach || reaching != shape);
	}

	static ShapeGetter vanilla(BlockShapeData.Kind kind) {
		return new ShapeGetter(mode(kind, Role.OUTLINE), Role.OUTLINE, null, NO_PARTS, null, false);
	}

	/**
	 * @param horizontal the most the random offset moves the block along x and z
	 * @param down the most it moves the block down; negative means up
	 * @return a getter for vanilla's selection or collision of one block state, measured with room for its random offset
	 */
	static ShapeGetter vanilla(BlockShapeData.Kind kind, Role role, BlockState state, double horizontal, double down) {
		final Mode mode = mode(kind, role);
		return new ShapeGetter(mode, role, null, NO_PARTS, measured(mode, role, state, horizontal, down), false);
	}

	static ShapeGetter animated(AABB region) {
		return new ShapeGetter(Mode.ANIMATED, Role.SELECTION, null, NO_PARTS, region, false);
	}

	private static Mode mode(BlockShapeData.Kind kind, Role role) {
		return switch (kind) {
			case COLLISION -> role == Role.COLLISION ? Mode.OWN : Mode.COLLISION;
			case INTERACTION -> Mode.INTERACTION;
			case SELECTION -> Mode.SELECTION;
			default -> role == Role.COLLISION ? Mode.OUTLINE : Mode.OWN;
		};
	}

	private static AABB measured(Mode mode, Role role, BlockState state, double horizontal, double down) {
		if (state.getBlock().hasDynamicShape()) return REACH;

		final VoxelShape shape = switch (mode) {
			case COLLISION -> BlockShapes.vanillaCollision(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			case INTERACTION -> state.getInteractionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			case OWN -> role == Role.COLLISION
				? BlockShapes.vanillaCollision(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty())
				: state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
			default -> state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
		};

		if (shape.isEmpty()) return BLOCK;

		final AABB bounds = shape.bounds().move(state.getOffset(BlockPos.ZERO).reverse());
		return new AABB(
			Math.min(bounds.minX - horizontal, 0D), Math.min(bounds.minY - Math.max(down, 0D), 0D), Math.min(bounds.minZ - horizontal, 0D),
			Math.max(bounds.maxX + horizontal, 1D), Math.max(bounds.maxY + Math.max(-down, 0D), 1D), Math.max(bounds.maxZ + horizontal, 1D)
		).intersect(REACH);
	}

	static ShapeGetter union(@Nullable VoxelShape fixed, List<ShapeGetter> parts, Role role, boolean cutAtReach) {
		return new ShapeGetter(Mode.UNION, role, fixed, parts.toArray(ShapeGetter[]::new), role == Role.OUTLINE ? null : REACH, cutAtReach);
	}

	/**
	 * @return a getter whose file boxes follow the block's random offset; vanilla's shapes are left as they are
	 */
	static ShapeGetter offset(ShapeGetter getter, double horizontal, double down) {
		return switch (getter.mode) {
			case FIXED -> getter.fixed.isEmpty() ? getter : moving(getter, getter.fixed, horizontal, down);
			case UNION -> {
				if (getter.fixed == null || getter.fixed.isEmpty()) yield getter;
				final ShapeGetter[] parts = new ShapeGetter[getter.parts.length + 1];
				parts[0] = moving(getter, getter.fixed, horizontal, down);
				System.arraycopy(getter.parts, 0, parts, 1, getter.parts.length);
				yield new ShapeGetter(Mode.UNION, getter.role, null, parts, getter.region, getter.cutAtReach);
			}
			default -> getter;
		};
	}

	private static ShapeGetter moving(ShapeGetter getter, VoxelShape fixed, double horizontal, double down) {
		AABB region = null;
		if (getter.region != null) {
			final AABB bounds = fixed.bounds();
			region = new AABB(
				bounds.minX - horizontal, bounds.minY - Math.max(down, 0D), bounds.minZ - horizontal,
				bounds.maxX + horizontal, bounds.maxY + Math.max(-down, 0D), bounds.maxZ + horizontal
			).intersect(getter.region);
		}
		return new ShapeGetter(Mode.OFFSET, getter.role, fixed, NO_PARTS, region, getter.cutAtReach);
	}

	public boolean isFixed() {
		return this.mode == Mode.FIXED;
	}

	public @Nullable VoxelShape fixedShape() {
		return this.mode == Mode.FIXED ? this.fixed : null;
	}

	boolean cutAtReach() {
		return this.cutAtReach;
	}

	boolean needsOwn() {
		return this.needsOwn;
	}

	/**
	 * @return a box around every shape the selection or collision gives, or null when it gives none
	 */
	@Nullable AABB reachBounds() {
		return this.reachBounds;
	}

	private @Nullable AABB bounds() {
		return switch (this.mode) {
			case FIXED -> this.fixed.isEmpty() ? null : this.fixed.bounds();
			case UNION -> {
				AABB bounds = this.fixed == null || this.fixed.isEmpty() ? null : this.fixed.bounds();
				for (ShapeGetter part : this.parts) {
					final AABB reach = part.reachBounds();
					if (reach != null) bounds = bounds == null ? reach : bounds.minmax(reach);
				}
				yield bounds;
			}
			default -> this.region == null ? REACH : this.region;
		};
	}

	/**
	 * @return the neighbors a shape within the bounds reaches, as {@link #bit} bits
	 */
	static int reach(@Nullable AABB bounds) {
		return bounds == null ? 0 : mask(bounds);
	}

	static int bit(int x, int y, int z) {
		return (x + 1) * 9 + (y + 1) * 3 + z + 1;
	}

	private static int mask(AABB bounds) {
		int mask = 0;
		for (int x = -1; x <= 1; x++) {
			if (bounds.minX >= x + 1 || bounds.maxX <= x) continue;

			for (int y = -1; y <= 1; y++) {
				if (bounds.minY >= y + 1 || bounds.maxY <= y) continue;

				for (int z = -1; z <= 1; z++) {
					if (bounds.minZ < z + 1 && bounds.maxZ > z) mask |= 1 << bit(x, y, z);
				}
			}
		}

		return mask & ~OWN_BLOCK;
	}

	/**
	 * @param own vanilla's shape of the getter's kind: the outline for outlines and selections, the collision for collisions
	 */
	public VoxelShape get(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape own) {
		return switch (this.mode) {
			case FIXED -> this.fixed;
			case OWN -> this.reached(own);
			case OUTLINE -> this.reached(state.getShape(level, pos, context));
			case COLLISION -> this.reached(BlockShapes.vanillaCollision(state, level, pos, context));
			case INTERACTION -> this.reached(state.getInteractionShape(level, pos));
			case SELECTION -> BlockShapes.getSelectionShape(state, level, pos, context, own);
			case UNION -> this.union(state, level, pos, context, own);
			case OFFSET -> this.moved(state.getOffset(pos)).full;
			case ANIMATED -> this.reached(AnimatedSelections.shape(state, level, pos, context));
		};
	}

	public VoxelShape cell(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape own) {
		return switch (this.mode) {
			case FIXED -> this.fixedCell;
			case OFFSET -> this.moved(state.getOffset(pos)).cell();
			default -> this.cut(this.get(state, level, pos, context, own));
		};
	}

	private Moved moved(Vec3 offset) {
		if (offset.x == 0D && offset.y == 0D && offset.z == 0D) return this.still;
		Moved[] moves = this.moves;
		if (moves == null) {
			moves = new Moved[MOVES];
			this.moves = moves;
		}
		long bits = Double.doubleToLongBits(offset.x) * 0x9E3779B97F4A7C15L ^ Double.doubleToLongBits(offset.y) * 0xC2B2AE3D27D4EB4FL ^ Double.doubleToLongBits(offset.z);
		bits ^= bits >>> 31;
		final int slot = (int) bits & MOVES - 1;
		final Moved known = moves[slot];
		if (known != null && known.x == offset.x && known.y == offset.y && known.z == offset.z) return known;

		VoxelShape shape = this.fixed.move(offset);
		if (this.region != null) shape = within(shape, this.region);
		final Moved moved = new Moved(offset.x, offset.y, offset.z, shape, this.role == Role.SELECTION ? null : shape);
		moves[slot] = moved;
		return moved;
	}

	private VoxelShape reached(VoxelShape shape) {
		final AABB region = this.region;
		if (region == null) return shape;

		final Cut reached = this.reached;
		if (reached != null && reached.from == shape) return reached.to;

		final VoxelShape limited = within(shape, region);
		this.reached = new Cut(shape, limited);
		return limited;
	}

	private VoxelShape cut(VoxelShape shape) {
		final Cut cut = this.cut;
		if (cut != null && cut.from == shape) return cut.to;

		final VoxelShape limited = within(shape, BLOCK);
		this.cut = new Cut(shape, limited);
		return limited;
	}

	private VoxelShape union(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape own) {
		final ShapeGetter[] parts = this.parts;
		final Joined joined = this.joined;
		int same = 0;
		VoxelShape changed = null;
		if (joined != null) {
			for (; same < parts.length; same++) {
				final VoxelShape part = parts[same].get(state, level, pos, context, own);
				if (part != joined.from[same]) {
					changed = part;
					break;
				}
			}

			if (changed == null) return joined.to;
		}

		final VoxelShape[] from = new VoxelShape[parts.length];
		if (joined != null) System.arraycopy(joined.from, 0, from, 0, same);

		int next = same;
		if (changed != null) from[next++] = changed;
		for (; next < parts.length; next++) from[next] = parts[next].get(state, level, pos, context, own);

		VoxelShape shape = this.fixed == null ? Shapes.empty() : this.fixed;
		for (VoxelShape part : from) shape = OrientedShape.or(shape, part);
		this.joined = new Joined(from, shape);

		return shape;
	}

	private static boolean inside(VoxelShape shape, AABB region) {
		return shape.min(Direction.Axis.X) >= region.minX && shape.max(Direction.Axis.X) <= region.maxX
			&& shape.min(Direction.Axis.Y) >= region.minY && shape.max(Direction.Axis.Y) <= region.maxY
			&& shape.min(Direction.Axis.Z) >= region.minZ && shape.max(Direction.Axis.Z) <= region.maxZ;
	}

	static VoxelShape within(VoxelShape shape, AABB region) {
		return shape.isEmpty() || inside(shape, region) ? shape : OrientedShape.limit(shape, region);
	}

	enum Role {
		OUTLINE,
		SELECTION,
		COLLISION
	}

	private record Cut(VoxelShape from, VoxelShape to) {}

	private static final class Moved {
		private final double x;
		private final double y;
		private final double z;
		private final VoxelShape full;
		@Nullable private VoxelShape cell;

		private Moved(double x, double y, double z, VoxelShape full, @Nullable VoxelShape cell) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.full = full;
			this.cell = cell;
		}

		private VoxelShape cell() {
			VoxelShape cell = this.cell;
			if (cell == null) {
				cell = within(this.full, BLOCK);
				this.cell = cell;
			}
			return cell;
		}
	}

	private record Joined(VoxelShape[] from, VoxelShape to) {}

	private enum Mode {
		FIXED,
		OWN,
		OUTLINE,
		COLLISION,
		INTERACTION,
		SELECTION,
		UNION,
		OFFSET,
		ANIMATED
	}
}
