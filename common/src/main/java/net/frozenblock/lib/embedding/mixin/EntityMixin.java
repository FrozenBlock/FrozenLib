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

package net.frozenblock.lib.embedding.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartContext;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.EntityStepSounds;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Entity.class)
public abstract class EntityMixin {
	@Shadow
	public Optional<BlockPos> mainSupportingBlockPos;

	@Unique
	private Level frozenLib$footingLevel;
	@Unique
	private BlockPos frozenLib$footingPos;
	@Unique
	private boolean frozenLib$outsidePrimary;
	@Unique
	@Nullable
	private FluidState frozenLib$touchedFluid;

	@Shadow
	public abstract boolean collidedWithShapeMovingFrom(Vec3 from, Vec3 to, List<AABB> aabbs);

	@Shadow
	protected abstract void onInsideBlock(BlockState state, BooleanSupplier centerInsideBlock);

	@Shadow
	protected abstract boolean shouldPlayAmethystStepSound(BlockState affectingState);

	@Shadow
	protected abstract void playAmethystStepSound();

	@WrapMethod(method = "walkingStepSound")
	private void frozenLib$stepOnCovering(BlockPos onPos, BlockState onState, Operation<Void> original) {
		final Entity entity = Entity.class.cast(this);
		final BlockState covering = entity instanceof Player && !entity.isInWater() ? EmbeddedBlocksImpl.covering(entity.level(), onPos, entity) : null;
		if (covering == null) {
			original.call(onPos, onState);
		} else if (covering.is(BlockTags.COMBINATION_STEP_SOUND_BLOCKS)) {
			((EntityStepSounds) entity).frozenLib$playCombination(covering, onPos, onState, onPos);
			if (this.shouldPlayAmethystStepSound(onState)) this.playAmethystStepSound();
		} else {
			original.call(onPos, covering);
		}
	}

	@ModifyReceiver(
		method = {
			"getOnPos(F)Lnet/minecraft/core/BlockPos;",
			"getPrimaryStepSoundBlockPos",
			"move",
			"spawnSprintParticle",
			"applyEffectsFromBlocks(Ljava/util/List;Z)V",
			"updateFallDistanceAndCheckFallDamageForClientControlledEntity",
			"applyMovementEmissionAndPlaySound",
			"getBlockStateOn",
			"lambda$checkFallDamage$0",
			"getBlockJumpFactor",
			"getBlockSpeedFactor"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private Level frozenLib$noteFooting(Level level, BlockPos pos) {
		this.frozenLib$footingLevel = level;
		this.frozenLib$footingPos = pos;
		return level;
	}

	@ModifyExpressionValue(
		method = "getOnPos(F)Lnet/minecraft/core/BlockPos;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$memberHolding(
		BlockState state,
		@Local(argsOnly = true) float offset
	) {
		return EmbeddedBlocksImpl.footing(this.frozenLib$footingLevel, this.frozenLib$footingPos, state, Entity.class.cast(this), offset);
	}

	@ModifyReturnValue(method = "getOnPos(F)Lnet/minecraft/core/BlockPos;", at = @At("RETURN"))
	private BlockPos frozenLib$tallMemberHolds(
		BlockPos original,
		@Local(argsOnly = true) float offset
	) {
		if (offset <= EmbeddedBlocksImpl.SUPPORT_DEPTH || this.mainSupportingBlockPos.isEmpty()) return original;

		final BlockPos support = this.mainSupportingBlockPos.get();
		if (original.equals(support) || original.getY() <= support.getY()) return original;

		final Entity entity = Entity.class.cast(this);
		return EmbeddedBlocksImpl.holdsAbove(entity.level(), support, entity, offset) ? support : original;
	}

	@ModifyExpressionValue(
		method = "getPrimaryStepSoundBlockPos",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$coveringAbove(BlockState state) {
		return EmbeddedBlocksImpl.stepCovering(this.frozenLib$footingLevel, this.frozenLib$footingPos, state);
	}

	@ModifyExpressionValue(
		method = {"move", "spawnSprintParticle", "applyEffectsFromBlocks(Ljava/util/List;Z)V", "updateFallDistanceAndCheckFallDamageForClientControlledEntity"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$memberUnderFeet(BlockState state) {
		return EmbeddedBlocksImpl.footing(this.frozenLib$footingLevel, this.frozenLib$footingPos, state, Entity.class.cast(this), EmbeddedBlocksImpl.EFFECT_DEPTH);
	}

	@ModifyExpressionValue(
		method = {"applyMovementEmissionAndPlaySound", "getBlockStateOn", "lambda$checkFallDamage$0"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$memberHoldingUp(BlockState state) {
		return EmbeddedBlocksImpl.footing(this.frozenLib$footingLevel, this.frozenLib$footingPos, state, Entity.class.cast(this), EmbeddedBlocksImpl.SUPPORT_DEPTH);
	}

	@ModifyExpressionValue(
		method = {"getBlockJumpFactor", "getBlockSpeedFactor"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
			ordinal = 0
		)
	)
	private BlockState frozenLib$memberHere(BlockState state) {
		return EmbeddedBlocksImpl.footing(this.frozenLib$footingLevel, this.frozenLib$footingPos, state, Entity.class.cast(this), EmbeddedBlocksImpl.SUPPORT_DEPTH);
	}

	@ModifyExpressionValue(
		method = {"getBlockJumpFactor", "getBlockSpeedFactor"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
			ordinal = 1
		)
	)
	private BlockState frozenLib$memberBelow(BlockState state) {
		return EmbeddedBlocksImpl.footing(this.frozenLib$footingLevel, this.frozenLib$footingPos, state, Entity.class.cast(this), EmbeddedBlocksImpl.MOVEMENT_DEPTH);
	}

	@WrapWithCondition(
		method = "applyEffectsFromBlocks(Ljava/util/List;Z)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;stepOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/Entity;)V"
		)
	)
	private boolean frozenLib$stepOnPart(Block block, Level level, BlockPos pos, BlockState state, Entity entity) {
		final Embed part = EmbeddedBlocksImpl.asPart(level, pos, state);
		if (part == null) return true;

		CellPartContext.run(level, pos, part, () -> block.stepOn(level, pos, state, entity));
		return false;
	}

	@WrapWithCondition(
		method = "checkFallDamage",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;fallOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;D)V"
		)
	)
	private boolean frozenLib$fallOnPart(Block block, Level level, BlockState state, BlockPos pos, Entity entity, double distance) {
		final Embed part = EmbeddedBlocksImpl.asPart(level, pos, state);
		if (part == null) return true;

		CellPartContext.run(level, pos, part, () -> block.fallOn(level, state, pos, entity, distance));
		return false;
	}

	@ModifyExpressionValue(
		method = "lambda$checkInsideBlocks$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getEntityInsideCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		)
	)
	private VoxelShape frozenLib$insideParts(
		VoxelShape original,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "state") BlockState state
	) {
		final Entity entity = Entity.class.cast(this);
		return EmbeddedBlocksImpl.insideShape(entity.level(), pos, state, original, entity);
	}

	@WrapWithCondition(
		method = "lambda$checkInsideBlocks$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;entityInside(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/InsideBlockEffectApplier;Z)V"
		)
	)
	private boolean frozenLib$insideEachMember(
		BlockState state,
		Level level,
		BlockPos pos,
		Entity entity,
		InsideBlockEffectApplier effects,
		boolean precise,
		@Local(argsOnly = true, ordinal = 0) Vec3 from,
		@Local(argsOnly = true, ordinal = 1) Vec3 to
	) {
		final List<Embed> parts = EmbedRulesImpl.mayHoldContent(state) ? EmbeddedBlocksImpl.get(level, pos) : List.of();
		if (parts.isEmpty()) {
			this.frozenLib$outsidePrimary = false;
			return true;
		}

		final boolean inside = this.frozenLib$touches(state.getEntityInsideCollisionShape(level, pos, entity), pos, from, to);
		if (inside) state.entityInside(level, pos, entity, effects, precise);
		for (Embed part : parts) {
			final VoxelShape partShape = StepSurfaces.cut(level, pos, part, part.state().getEntityInsideCollisionShape(level, pos, entity).move(part.offset()));
			if (!this.frozenLib$touches(partShape, pos, from, to)) continue;
			if (!EmbeddedBlocksImpl.get(level, pos).contains(part)) continue;

			CellPartContext.run(level, pos, part, () -> part.state().entityInside(level, pos, entity, effects, precise));
			this.onInsideBlock(part.state(), () -> partShape.clip(from, to, pos) != null);
		}

		this.frozenLib$outsidePrimary = !inside;
		return false;
	}

	@WrapWithCondition(
		method = "lambda$checkInsideBlocks$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;onInsideBlock(Lnet/minecraft/world/level/block/state/BlockState;Ljava/util/function/BooleanSupplier;)V"
		)
	)
	private boolean frozenLib$insidePrimaryOnly(Entity entity, BlockState state, BooleanSupplier centerInsideBlock) {
		final boolean outside = this.frozenLib$outsidePrimary;
		this.frozenLib$outsidePrimary = false;
		return !outside;
	}

	@Unique
	private boolean frozenLib$touches(VoxelShape shape, BlockPos pos, Vec3 from, Vec3 to) {
		if (shape.isEmpty()) return false;
		return shape == Shapes.block() || this.collidedWithShapeMovingFrom(from, to, shape.move(Vec3.atLowerCornerOf(pos)).toAabbs());
	}

	@ModifyExpressionValue(
		method = "lambda$checkInsideBlocks$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;",
			ordinal = 0
		)
	)
	private FluidState frozenLib$loggedFluidInside(
		FluidState original,
		@Local(argsOnly = true) BlockPos pos,
		@Local(name = "state") BlockState state
	) {
		return original.isEmpty() && EmbedRulesImpl.mayHoldContent(state)
			? Entity.class.cast(this).level().getFluidState(pos)
			: original;
	}

	@ModifyArg(
		method = "lambda$checkInsideBlocks$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;collidedWithFluid(Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Z"
		),
		index = 0
	)
	private FluidState frozenLib$touchSides(FluidState fluid, BlockPos pos, Vec3 from, Vec3 to) {
		final Entity entity = Entity.class.cast(this);
		this.frozenLib$touchedFluid = fluid.isEmpty() ? null : DividedFluids.collided(entity.level(), pos, entity, from, to);
		return fluid;
	}

	@ModifyExpressionValue(
		method = "lambda$checkInsideBlocks$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;collidedWithFluid(Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Z"
		)
	)
	private boolean frozenLib$collidedWithItsSide(boolean collided) {
		final FluidState touched = this.frozenLib$touchedFluid;
		return touched == null ? collided : !touched.isEmpty();
	}

	@ModifyReceiver(
		method = "lambda$checkInsideBlocks$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FluidState;getType()Lnet/minecraft/world/level/material/Fluid;"
		)
	)
	private FluidState frozenLib$loggedFluidVisited(
		FluidState fluid,
		@Local(argsOnly = true) BlockPos pos,
		@Local(argsOnly = true, ordinal = 0) Vec3 from,
		@Local(argsOnly = true, ordinal = 1) Vec3 to,
		@Local(name = "state") BlockState state
	) {
		return this.frozenLib$effectFluid(fluid, state, pos, from, to);
	}

	@ModifyReceiver(
		method = "lambda$checkInsideBlocks$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FluidState;entityInside(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/InsideBlockEffectApplier;)V"
		)
	)
	private FluidState frozenLib$loggedFluidEffect(
		FluidState fluid,
		Level level,
		BlockPos pos,
		Entity entity,
		InsideBlockEffectApplier effectApplier,
		@Local(name = "state") BlockState state,
		@Local(argsOnly = true) BlockPos argPos,
		@Local(argsOnly = true, ordinal = 0) Vec3 from,
		@Local(argsOnly = true, ordinal = 1) Vec3 to
	) {
		return this.frozenLib$effectFluid(fluid, state, argPos, from, to);
	}

	@Unique
	private FluidState frozenLib$effectFluid(FluidState fluid, BlockState state, BlockPos pos, Vec3 from, Vec3 to) {
		if (!state.getFluidState().isEmpty()) return fluid;
		final Entity entity = Entity.class.cast(this);
		final FluidState touched = DividedFluids.collided(entity.level(), pos, entity, from, to);
		return touched != null ? touched : entity.level().getFluidState(pos);
	}
}
