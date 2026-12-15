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

package net.frozenblock.lib.embedding.impl;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.load.StateShapes;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.ResolvedEmbedRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class CellPartRules {
	private static final double SURFACE = 1.0E-3;
	private static final int MAX_FILLED = 4096;
	private static final Map<Contents, Boolean> FILLED = new ConcurrentHashMap<>();

	public static boolean isStackable(BlockState state) {
		return EmbedRulesImpl.hasFlag(state, ResolvedEmbedRules.FLAG_STACK);
	}

	public static boolean isHost(BlockState state) {
		return EmbedRulesImpl.hasFlag(state, ResolvedEmbedRules.FLAG_HOST);
	}

	public static boolean canShare(BlockState state) {
		return EmbedRulesImpl.hasFlag(state, ResolvedEmbedRules.FLAG_SHARE);
	}

	public static boolean canAttach(BlockState state) {
		return EmbedRulesImpl.hasFlag(state, ResolvedEmbedRules.FLAG_ATTACH);
	}

	public static boolean canAttachTo(BlockState host) {
		return EmbedRulesImpl.hasFlag(host, ResolvedEmbedRules.FLAG_ACCEPTS_ATTACHED);
	}

	public static boolean isPartCandidate(Block block) {
		return EmbedRulesImpl.hasFlag(block.defaultBlockState(), ResolvedEmbedRules.FLAG_PART_CANDIDATE);
	}

	public static boolean isFillerPart(Embed part) {
		return !part.layer() && part.offset().equals(Vec3.ZERO) && EmbeddedBlocksImpl.isFillerState(part.state());
	}

	public static boolean isLayer(Embed part) {
		return part.offset().equals(Vec3.ZERO) && part.layer();
	}

	public static boolean isResting(Embed part) {
		return part.isCentered() && part.offset().y > 0D;
	}

	public static boolean isRestingLayer(Embed part) {
		return isResting(part) && part.layer();
	}

	public static boolean isHanging(Embed part) {
		return part.isCentered() && part.offset().y < 0D;
	}

	public static boolean withinCell(Embed part) {
		return shape(part.state()).max(Direction.Axis.Y) + part.offset().y <= 1D + SURFACE;
	}

	public static boolean withinCell(BlockState host, Embed part) {
		if (!part.layer() || !part.isCentered() || part.offset().y <= 0D || StepSurfaces.layerAt(host, part.offset().y) == null) return withinCell(part);

		final double ceiling = StepSurfaces.ceiling(host, part.offset().y);
		if (ceiling < Double.POSITIVE_INFINITY) return shape(part.state()).max(Direction.Axis.Y) + part.offset().y <= ceiling + SURFACE;
		if (!StepSurfaces.stepped(host)) return withinCell(part);

		return StepSurfaces.coversTile(host) || !part.state().hasProperty(BlockStateProperties.LAYERS)
			|| part.state().getValue(BlockStateProperties.LAYERS) <= EmbedRulesImpl.getRules(part.state()).openTopLayers();
	}

	public static Embed withinOpenTop(BlockState host, Embed part) {
		if (!part.layer() || !part.state().hasProperty(BlockStateProperties.LAYERS) || !StepSurfaces.stepped(host) || StepSurfaces.coversTile(host)) return part;
		if (StepSurfaces.layerAt(host, part.offset().y) == null) return part;

		final int limit = EmbedRulesImpl.getRules(part.state()).openTopLayers();
		return part.state().getValue(BlockStateProperties.LAYERS) <= limit ? part : part.withState(part.state().setValue(BlockStateProperties.LAYERS, limit));
	}

	public static boolean heldByHost(Embed part) {
		return isResting(part) || isAttached(part);
	}

	public static Embed top(BlockState primary, List<Embed> parts) {
		Embed top = new Embed(primary);
		for (Embed part : parts) {
			if (isResting(part) && part.offset().y > top.offset().y) top = part;
		}
		return top;
	}

	public static boolean isTop(List<Embed> parts, int target) {
		int top = -1;
		double highest = 0D;
		for (int i = 0; i < parts.size(); i++) {
			final Embed part = parts.get(i);
			if (isResting(part) && part.offset().y > highest) {
				highest = part.offset().y;
				top = i;
			}
		}
		return top == target;
	}

	public static boolean kin(BlockState state, BlockState other) {
		return state.is(other.getBlock()) || (state.is(BlockTags.RAILS) && other.is(BlockTags.RAILS));
	}

	public static boolean isAttached(Embed part) {
		return !part.isCentered();
	}

	public static boolean canLayerInto(BlockState primary, BlockState layer) {
		if (!isHost(primary) || !isStackable(layer) || !EmbedRulesImpl.allows(layer, primary, EmbedRole.LAYER)) return false;
		return layerFits(primary, layer);
	}

	public static boolean layerFits(BlockState primary, BlockState layer) {
		if (!EmbedRulesImpl.holdsContent(primary) || isFull(layer) || coversFloor(primary, shape(primary))) return false;
		return standsInLayer(primary, Vec3.ZERO) || !Shapes.joinIsNotEmpty(shape(layer), shape(primary), BooleanOp.AND);
	}

	public static boolean canShareIn(BlockState primary, BlockState part) {
		return isHost(primary) && canShare(part) && EmbedRulesImpl.allows(part, primary, EmbedRole.INSIDE);
	}

	public static boolean canAttachOn(BlockState host, BlockState part) {
		return canAttach(part) && canAttachTo(host) && EmbedRulesImpl.allows(part, host, EmbedRole.ON_SIDE);
	}

	public static boolean standsInLayer(BlockState state, Vec3 offset) {
		if (!offset.equals(Vec3.ZERO)) return false;
		final VoxelShape shape = shape(state);
		return !shape.isEmpty() && shape.min(Direction.Axis.Y) <= SURFACE && !coversFloor(state, shape);
	}

	private static boolean coversFloor(BlockState state, VoxelShape shape) {
		return Block.isFaceFull(shape, Direction.DOWN) && Block.isFaceFull(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), Direction.DOWN);
	}

	public static boolean canRestOn(BlockState host, BlockState block) {
		return EmbedRulesImpl.hasFlag(host, ResolvedEmbedRules.FLAG_ACCEPTS_RESTING) && EmbedRulesImpl.hasFlag(block, ResolvedEmbedRules.FLAG_REST)
			&& EmbedRulesImpl.allows(block, host, EmbedRole.ON_TOP);
	}

	public static boolean canHangFrom(BlockState host) {
		return EmbedRulesImpl.hasFlag(host, ResolvedEmbedRules.FLAG_ACCEPTS_HANGING);
	}

	public static boolean canHangUnder(BlockState host, BlockState block) {
		return canHangFrom(host) && EmbedRulesImpl.hasFlag(block, ResolvedEmbedRules.FLAG_HANG) && EmbedRulesImpl.allows(block, host, EmbedRole.UNDER);
	}

	public static boolean hangsUnder(BlockState host, Embed part) {
		return canHangUnder(host, part.state()) && Math.abs(part.offset().y + 1D - underside(host)) <= SURFACE;
	}

	public static boolean hangs(BlockState state) {
		return !state.hasProperty(BlockStateProperties.HANGING) || state.getValue(BlockStateProperties.HANGING);
	}

	public static boolean isMixMarker(Embed part) {
		return !part.layer() && part.offset().equals(Vec3.ZERO) && EmbedRulesImpl.mix(part.state()).isPresent();
	}

	public static int promotion(Embed part) {
		if (isAttached(part) || isResting(part) || isHanging(part) || isMixMarker(part)) return -1;
		return part.offset().equals(Vec3.ZERO) ? 1 : 0;
	}

	public static EmbedTypes.PistonAction pistonAction(BlockState state, boolean encased) {
		return switch (state.getPistonPushReaction()) {
			case IMMOVEABLE -> EmbedTypes.PistonAction.IMMOVEABLE;
			case POPPED -> encased ? EmbedTypes.PistonAction.CARRY : EmbedTypes.PistonAction.POPPED;
			default -> EmbedTypes.PistonAction.CARRY;
		};
	}

	public static EmbedTypes.PartResponse hostChange(Embed part) {
		return isAttached(part) ? EmbedTypes.PartResponse.BLOCK : EmbedTypes.PartResponse.DESTROY;
	}

	public static boolean hasLowTop(BlockState state) {
		final VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		if (shape.isEmpty() || shape.max(Direction.Axis.Y) > 1D + SURFACE) return false;
		return Block.isFaceFull(shape, Direction.DOWN) && !Block.isFaceFull(shape.getFaceShape(Direction.UP), Direction.UP);
	}

	public static boolean clashes(BlockGetter level, BlockPos pos, BlockState primary, Embed part) {
		if (!isAttached(part)) return false;

		final VoxelShape host = primary.getShape(level, pos);
		final VoxelShape shape = part.shape(level, pos, CollisionContext.empty());
		if (Shapes.joinIsNotEmpty(shape, host, BooleanOp.AND)) return true;
		if (!part.state().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return false;

		final Direction back = part.state().getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
		return !Shapes.joinIsNotEmpty(shape.move(back.getStepX() / 16D, 0D, back.getStepZ() / 16D), host, BooleanOp.AND);
	}

	public static boolean connects(BlockState state, Direction direction) {
		final BooleanProperty cross = CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(direction);
		if (cross != null && state.hasProperty(cross)) return state.getValue(cross);

		final EnumProperty<WallSide> wall = WallBlock.PROPERTY_BY_DIRECTION.get(direction);
		return wall != null && state.hasProperty(wall) && state.getValue(wall) != WallSide.NONE;
	}

	public static @Nullable BlockState disconnect(BlockState state, Direction direction) {
		final BooleanProperty cross = CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(direction);
		if (cross != null && state.hasProperty(cross)) return state.setValue(cross, false);

		final EnumProperty<WallSide> wall = WallBlock.PROPERTY_BY_DIRECTION.get(direction);
		if (wall == null || !state.hasProperty(wall)) return null;

		final BlockState disconnected = state.setValue(wall, WallSide.NONE);
		return disconnected.hasProperty(WallBlock.UP) ? disconnected.setValue(WallBlock.UP, true) : disconnected;
	}

	public static EmbedTypes.PartResponse enter(BlockGetter level, BlockPos pos, Embed part, FluidState fluid) {
		if (isFillerPart(part) && !part.state().getFluidState().isEmpty()) return EmbedTypes.PartResponse.BLOCK;

		if (part.state().getBlock() instanceof LiquidBlockContainer container) {
			return container.canPlaceLiquid(null, level, pos, part.state(), fluid) ? EmbedTypes.PartResponse.KEEP : EmbedTypes.PartResponse.BLOCK;
		}

		return part.state().canBeReplaced(fluid.getType()) ? EmbedTypes.PartResponse.DESTROY : EmbedTypes.PartResponse.BLOCK;
	}

	public static boolean isCarried(EmbedTypes.PistonAction action) {
		return action != EmbedTypes.PistonAction.POPPED;
	}

	public static boolean hasSurface(BlockState host) {
		final VoxelShape shape = top(host);
		final double top = shape.max(Direction.Axis.Y);
		return top > 0D && top < 1D && !Shapes.joinIsNotEmpty(Shapes.box(0D, top - SURFACE, 0D, 1D, top, 1D), shape, BooleanOp.ONLY_FIRST);
	}

	public static boolean hasTop(BlockState host) {
		final double top = top(host).max(Direction.Axis.Y);
		return top > 0D && top < 1D;
	}

	public static boolean carries(BlockState host, BlockState part) {
		if (!hasTop(host)) return false;
		if (hasSurface(host)) return true;

		final VoxelShape shape = top(host);
		final double top = shape.max(Direction.Axis.Y);
		VoxelShape face = Shapes.empty();
		for (AABB box : shape.toAabbs()) {
			if (box.maxY >= top - SURFACE) face = Shapes.or(face, Shapes.box(box.minX, 0D, box.minZ, box.maxX, 1D, box.maxZ));
		}
		final VoxelShape base = base(part);
		return !base.isEmpty() && !Shapes.joinIsNotEmpty(base, face, BooleanOp.ONLY_FIRST);
	}

	public static boolean carries(StepSurfaces.Step step, BlockState part) {
		final VoxelShape base = base(part);
		return !base.isEmpty() && !Shapes.joinIsNotEmpty(base, step.footprint(), BooleanOp.ONLY_FIRST);
	}

	public static boolean carried(BlockState primary, List<Embed> parts, Embed part) {
		if (!isResting(part)) return true;

		final boolean stepped = StepSurfaces.stepped(primary);
		if (stepped && part.layer() && StepSurfaces.layerAt(primary, part.offset().y) != null) return true;

		Embed below = null;
		for (Embed other : parts) {
			if (other != part && isResting(other) && other.offset().y < part.offset().y && (below == null || other.offset().y > below.offset().y)) below = other;
		}
		if (below != null) return carries(below.state(), part.state());

		if (stepped) {
			final StepSurfaces.Step step = StepSurfaces.at(primary, part.offset().y);
			return step != null && !part.layer() && carries(step, part.state());
		}

		return carries(primary, part.state());
	}

	private static VoxelShape base(BlockState part) {
		final VoxelShape body = footprint(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, part);
		if (body.isEmpty()) return body;

		final double bottom = body.min(Direction.Axis.Y);
		VoxelShape base = Shapes.empty();
		for (AABB box : body.toAabbs()) {
			if (box.minY <= bottom + SURFACE) base = Shapes.or(base, Shapes.box(box.minX, 0D, box.minZ, box.maxX, 1D, box.maxZ));
		}

		return base;
	}

	public static boolean hasUnderside(BlockState host) {
		final VoxelShape shape = shape(host);
		final double bottom = shape.min(Direction.Axis.Y);
		return bottom > 0D && bottom < 1D && !Shapes.joinIsNotEmpty(Shapes.box(0D, bottom, 0D, 1D, bottom + SURFACE, 1D), shape, BooleanOp.ONLY_FIRST);
	}

	public static boolean isPost(BlockState state) {
		if (isFull(state)) return false;

		final VoxelShape collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		return !collision.isEmpty() && collision.min(Direction.Axis.Y) <= 0D && collision.max(Direction.Axis.Y) >= 1D;
	}

	public static boolean fits(BlockGetter level, BlockPos pos, BlockState primary, List<Embed> parts, Embed part) {
		if (isFillerPart(part)) {
			for (Embed existing : parts) if (isFillerPart(existing)) return false;
		}

		final VoxelShape shape = StepSurfaces.cut(primary, part, footprint(level, pos, part.state()).move(part.offset()));
		final boolean layer = isLayer(part);
		final boolean stands = standsInLayer(part.state(), part.offset());
		final VoxelShape host = isRestingLayer(part) && StepSurfaces.stepped(primary) ? StepSurfaces.surface(primary) : footprint(level, pos, primary);
		if (conflicts(shape, layer, stands, host, isStackable(primary), standsInLayer(primary, Vec3.ZERO))) return false;

		for (Embed existing : parts) {
			if (existing.equals(part)) return false;
			if (isMixMarker(existing)) continue;

			final VoxelShape other = StepSurfaces.cut(primary, existing, footprint(level, pos, existing.state()).move(existing.offset()));
			if (conflicts(shape, layer, stands, other, isLayer(existing), standsInLayer(existing.state(), existing.offset()))) return false;
		}

		return true;
	}

	public static VoxelShape footprint(BlockGetter level, BlockPos pos, BlockState state) {
		final VoxelShape filed = BlockShapeOverrideHelper.getAsArtificiallyPlaced(
			BlockShapeOverrideHelper.tryGetShapeGetter(state, StateShapes::bodyShape),
			state
		);
		if (filed != null) return filed;

		final Optional<VoxelShape> body = EmbedRulesImpl.getRules(state).body();
		if (body.isPresent()) return body.get();
		if (!(state.getBlock() instanceof RedstoneWireBlock)) return state.getShape(level, pos);

		BlockState flat = state;
		for (EnumProperty<RedstoneSide> side : RedstoneWireBlock.PROPERTY_BY_DIRECTION.values()) {
			if (flat.getValue(side) == RedstoneSide.UP) flat = flat.setValue(side, RedstoneSide.SIDE);
		}
		return flat.getShape(level, pos);
	}

	private static boolean conflicts(VoxelShape shape, boolean layer, boolean stands, VoxelShape other, boolean otherLayer, boolean otherStands) {
		if ((layer && otherStands) || (otherLayer && stands)) return false;
		return Shapes.joinIsNotEmpty(shape, other, BooleanOp.AND);
	}

	public static @Nullable BlockState otherHalf(BlockState state) {
		if (!(state.getBlock() instanceof SlabBlock)) return null;

		return switch (state.getValue(SlabBlock.TYPE)) {
			case BOTTOM -> state.setValue(SlabBlock.TYPE, SlabType.TOP);
			case TOP -> state.setValue(SlabBlock.TYPE, SlabType.BOTTOM);
			case DOUBLE -> null;
		};
	}

	public static BlockState dry(BlockState state) {
		return state.hasProperty(BlockStateProperties.WATERLOGGED) ? state.setValue(BlockStateProperties.WATERLOGGED, false) : state;
	}

	public static boolean rests(BlockState block) {
		final VoxelShape shape = shape(block);
		return shape.max(Direction.Axis.Y) < 1D && !Block.isFaceFull(shape, Direction.DOWN);
	}

	public static float surface(BlockState layer) {
		return (float) top(layer).max(Direction.Axis.Y);
	}

	public static float underside(BlockState host) {
		return (float) shape(host).min(Direction.Axis.Y);
	}

	public static boolean isFull(BlockState state) {
		return Block.isShapeFullBlock(shape(state));
	}

	private static VoxelShape shape(BlockState state) {
		return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	private static VoxelShape top(BlockState state) {
		return BlockShapeOverrideHelper.getSurface(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty(), shape(state));
	}

	public static boolean fillsCell(BlockState primary, @Nullable BlockState encased, List<Embed> parts) {
		if (primary.isSolidRender() || (encased == null && parts.isEmpty())) return false;

		if (FILLED.size() >= MAX_FILLED) FILLED.clear();
		return FILLED.computeIfAbsent(new Contents(primary, encased, List.copyOf(parts)), CellPartRules::isFilled);
	}

	public static BlockState occluder() {
		return Blocks.STONE.defaultBlockState();
	}

	private static boolean isFilled(Contents contents) {
		VoxelShape shape = occlusion(contents.primary());
		if (contents.encased() != null) shape = Shapes.or(shape, occlusion(contents.encased()));
		for (Embed part : contents.parts()) {
			if (part.offset().equals(Vec3.ZERO)) shape = Shapes.or(shape, occlusion(part.state()));
		}
		return !Shapes.joinIsNotEmpty(Shapes.block(), shape, BooleanOp.ONLY_FIRST);
	}

	private static VoxelShape occlusion(BlockState state) {
		return state.canOcclude() ? state.getOcclusionShape() : Shapes.empty();
	}

	public static @Nullable BlockState stack(BlockState layer, BlockState added) {
		if (!layer.hasProperty(BlockStateProperties.LAYERS) || !added.hasProperty(BlockStateProperties.LAYERS)) return null;

		final int layers = layer.getValue(BlockStateProperties.LAYERS) + added.getValue(BlockStateProperties.LAYERS);
		if (layers > BlockStateProperties.MAX_LEVEL_8) return null;

		return layer.setValue(BlockStateProperties.LAYERS, layers);
	}

	private record Contents(BlockState primary, @Nullable BlockState encased, List<Embed> parts) {}
}
