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

package net.frozenblock.lib.embedding.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.SortedSet;
import net.frozenblock.lib.block.client.impl.shape.BlockOutlines;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.frozenblock.lib.embedding.impl.client.CellPartsClient;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {

	@WrapOperation(
		method = "extractBlockOutline",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"
		)
	)
	private VoxelShape frozenLib$targetedPartOutline(
		BlockState state,
		BlockGetter level,
		BlockPos pos,
		CollisionContext context,
		Operation<VoxelShape> original,
		@Local(name = "blockHitResult") BlockHitResult blockHitResult
	) {
		final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
		final int target = EmbeddedBlocksImpl.target(level, pos, state, parts, blockHitResult.getLocation(), context);
		if (target < 0) return BlockOutlines.aimed(state, level, pos, context, original.call(state, level, pos, context));

		final Embed part = parts.get(target);
		return StepSurfaces.cut(
			level,
			pos,
			part,
			// TODO: please check if i've accidentally caused a bug here
			BlockShapeOverrideHelper.getBaseCell(
				part.state(),
				level,
				pos,
				context,
				part.state().getShape(level, pos, context)
			).move(part.offset())
		);
	}

	@Inject(method = "extractBlockDestroyAnimation", at = @At("HEAD"))
	private void frozenLib$clearCrumblingOverlayOffsets(Camera camera, LevelRenderState levelRenderState, CallbackInfo info) {
		CellPartsClient.clearCrumblingOverlayOffsets();
	}

	@WrapOperation(
		method = "extractBlockDestroyAnimation",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$addCrumblingOverlayOffsetForPart(
		ClientLevel level,
		BlockPos pos,
		Operation<BlockState> original,
		@Local(name = "progresses") SortedSet<BlockDestructionProgress> progresses
	) {
		final Embed part = CellPartsClient.breakingPart(level, progresses.last().getId(), pos);
		if (part == null) return original.call(level, pos);

		CellPartsClient.addCrumblingOverlayOffsetAt(pos, part.offset());
		return part.state();
	}
}
