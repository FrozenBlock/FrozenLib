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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.frozenblock.lib.block.impl.clipgroup.ClipGroupContext;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.ClipSections;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClipContext.class)
public abstract class ClipContextMixin implements ClipSections {
	@Shadow
	@Final
	private ClipContext.Block block;
	@Shadow
	@Final
	private CollisionContext collisionContext;
	@Shadow
	@Final
	private ClipContext.Fluid fluid;

	@Unique
	private long frozenLib$quietSection = ClipSections.NONE;
	@Unique
	private long frozenLib$busySection = ClipSections.NONE;

	@Unique
	@Override
	public long frozenLib$quietSection() {
		return this.frozenLib$quietSection;
	}

	@Unique
	@Override
	public void frozenLib$setQuietSection(long section) {
		this.frozenLib$quietSection = section;
	}

	@Unique
	@Override
	public long frozenLib$busySection() {
		return this.frozenLib$busySection;
	}

	@Unique
	@Override
	public void frozenLib$setBusySection(long section) {
		this.frozenLib$busySection = section;
	}

	@ModifyReturnValue(method = "getFluidShape", at = @At("RETURN"))
	private VoxelShape frozenLib$cutFluidToSides(
		VoxelShape original,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		if (original.isEmpty()) return original;

		final VoxelShape sides = DividedFluids.clipShape(level, pos, this.fluid);
		return sides == null ? original : sides;
	}

	@ModifyReturnValue(method = "getBlockShape", at = @At("RETURN"))
	private VoxelShape frozenLib$addPartShapes(
		VoxelShape original,
		@Local(argsOnly = true) BlockState state,
		@Local(argsOnly = true) BlockGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		if (!EmbedRulesImpl.mayHoldContent(state)) return original;

		final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
		if (parts.isEmpty()) return original;

		final ClipGroupContext groups = (ClipGroupContext) this;
		return EmbeddedBlocksImpl.withParts(original, parts, part -> CellPartRules.isFillerPart(part) && groups.frozenLib$passesThrough(part.state())
			? Shapes.empty()
			: StepSurfaces.cut(level, pos, part, this.frozenLib$memberShape(part.state(), level, pos).move(part.offset())));
	}

	@Unique
	private VoxelShape frozenLib$memberShape(BlockState state, BlockGetter level, BlockPos pos) {
		final VoxelShape shape = this.block.get(state, level, pos, this.collisionContext);
		return this.block == ClipContext.Block.OUTLINE
			? BlockShapeOverrideHelper.getBaseCell(state, level, pos, this.collisionContext, shape)
			: shape;
	}
}
