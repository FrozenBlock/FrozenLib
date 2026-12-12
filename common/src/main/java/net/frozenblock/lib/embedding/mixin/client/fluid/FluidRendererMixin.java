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

package net.frozenblock.lib.embedding.mixin.client.fluid;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.frozenblock.lib.embedding.impl.fluid.FluidSides;
import net.frozenblock.lib.embedding.impl.client.CellPartRenderView;
import net.frozenblock.lib.embedding.impl.client.DividedFluidRendering;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@ClientOnly
@Mixin(FluidRenderer.class)
public abstract class FluidRendererMixin implements DividedFluidRendering.Renderer {
	@Unique
	private final BlockPos.MutableBlockPos frozenLib$queried = new BlockPos.MutableBlockPos();
	@Unique
	private Fluid frozenLib$cornerType;
	@Unique
	private float frozenLib$cornerSelf;
	@Unique
	private int frozenLib$cornerX;
	@Unique
	private int frozenLib$cornerZ;

	@Shadow
	public abstract void tesselate(BlockAndTintGetter level, BlockPos pos, FluidRenderer.Output output, BlockState blockState, FluidState fluidState);

	@Shadow
	protected abstract float getHeight(BlockAndTintGetter level, Fluid fluidType, BlockPos pos);

	@Shadow
	protected abstract float calculateAverageHeight(
		BlockAndTintGetter level,
		Fluid type,
		float heightSelf,
		float height2,
		float height1,
		BlockPos cornerPos
	);

	@Shadow
	protected abstract void addFace(
		ChunkSectionLayer layer,
		FluidRenderer.Output output,
		float fx, float fy, float fz,
		Vector3fc x0, float u0, float v0,
		Vector3fc x1, float u1, float v1,
		Vector3fc x2, float u2, float v2,
		Vector3fc x3, float u3, float v3,
		int color, int brightness, int lightCoords, Direction faceDir, boolean addBackFace
	);

	@ModifyArg(
		method = {
			"tesselate",
			"getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;)F",
			"getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)F"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockPos frozenLib$rememberQueriedPos(BlockPos pos) {
		this.frozenLib$queried.set(pos);
		return pos;
	}

	@ModifyExpressionValue(
		method = {
			"tesselate",
			"getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;)F",
			"getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)F"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$hideQueried(BlockState original) {
		return DividedFluidRendering.hidden(this.frozenLib$queried) ? Blocks.AIR.defaultBlockState() : original;
	}

	@ModifyExpressionValue(
		method = "tesselate",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$addLoggedFluid(
		FluidState original,
		@Local(argsOnly = true) BlockAndTintGetter level
	) {
		if (!original.isEmpty() || level instanceof CellPartRenderView view && !view.frozenLib$hasFluids()) return original;

		final BlockPos pos = this.frozenLib$queried;
		return DividedFluidRendering.facing(level, pos, level.getFluidState(pos));
	}

	@ModifyExpressionValue(
		method = {
			"getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;)F",
			"getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)F"
		},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"
		)
	)
	private FluidState frozenLib$addLoggedFluidHeight(
		FluidState original,
		@Local(argsOnly = true) BlockAndTintGetter level
	) {
		if (!original.isEmpty() || level instanceof CellPartRenderView view && !view.frozenLib$hasFluids()) return original;

		final BlockPos pos = this.frozenLib$queried;
		return DividedFluidRendering.heightFacing(level, pos, level.getFluidState(pos));
	}

	@WrapOperation(
		method = "tesselate",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/FluidRenderer;calculateAverageHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;FFFLnet/minecraft/core/BlockPos;)F"
		)
	)
	private float frozenLib$rememberCorner(
		FluidRenderer instance,
		BlockAndTintGetter level,
		Fluid type,
		float heightSelf,
		float height2,
		float height1,
		BlockPos cornerPos,
		Operation<Float> original
	) {
		this.frozenLib$cornerType = type;
		this.frozenLib$cornerSelf = heightSelf;
		this.frozenLib$cornerX = cornerPos.getX();
		this.frozenLib$cornerZ = cornerPos.getZ();
		return original.call(instance, level, type, heightSelf, height2, height1, cornerPos);
	}

	@ModifyExpressionValue(
		method = "tesselate",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/FluidRenderer;calculateAverageHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;FFFLnet/minecraft/core/BlockPos;)F"
		)
	)
	private float frozenLib$sharedCorner(
		float original,
		@Local(argsOnly = true) BlockAndTintGetter level,
		@Local(argsOnly = true) BlockPos pos
	) {
		final int dx = this.frozenLib$cornerX - pos.getX();
		final int dz = this.frozenLib$cornerZ - pos.getZ();
		if (!DividedFluidRendering.sharesCorner(pos, dx, dz)) return original;
		return this.frozenLib$cornerHeight(level, pos, this.frozenLib$cornerType, this.frozenLib$cornerSelf, dx, dz);
	}

	@Unique
	private float frozenLib$cornerHeight(BlockAndTintGetter level, BlockPos pos, Fluid type, float self, int dx, int dz) {
		return DividedFluidRendering.corner(pos, dx, dz, self, (cornerX, cornerZ) -> this.calculateAverageHeight(
			level,
			type,
			self,
			this.getHeight(level, type, pos.offset(0, 0, cornerZ)),
			this.getHeight(level, type, pos.offset(cornerX, 0, 0)),
			pos.offset(cornerX, 0, cornerZ)
		));
	}

	@WrapWithCondition(
		method = "tesselate",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/FluidRenderer;addFace(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;Lnet/minecraft/client/renderer/block/FluidRenderer$Output;FFFLorg/joml/Vector3fc;FFLorg/joml/Vector3fc;FFLorg/joml/Vector3fc;FFLorg/joml/Vector3fc;FFIIILnet/minecraft/core/Direction;Z)V"
		)
	)
	private boolean frozenLib$cutToSide(
		FluidRenderer renderer,
		ChunkSectionLayer layer,
		FluidRenderer.Output output,
		float fx, float fy, float fz,
		Vector3fc x0, float u0, float v0,
		Vector3fc x1, float u1, float v1,
		Vector3fc x2, float u2, float v2,
		Vector3fc x3, float u3, float v3,
		int color, int brightness, int lightCoords, Direction faceDir, boolean addBackFace,
		@Local(argsOnly = true) BlockPos pos
	) {
		if (DividedFluidRendering.inner(pos)) {
			final float[] face = {
				x0.x(), x0.y(), x0.z(), u0, v0,
				x1.x(), x1.y(), x1.z(), u1, v1,
				x2.x(), x2.y(), x2.z(), u2, v2,
				x3.x(), x3.y(), x3.z(), u3, v3
			};
			for (float[] piece : DividedFluidRendering.innerFaces(pos, face)) {
				this.addFace(
					layer, output, fx, fy, fz,
					new Vector3f(piece[0], piece[1], piece[2]), piece[3], piece[4],
					new Vector3f(piece[5], piece[6], piece[7]), piece[8], piece[9],
					new Vector3f(piece[10], piece[11], piece[12]), piece[13], piece[14],
					new Vector3f(piece[15], piece[16], piece[17]), piece[18], piece[19],
					color, brightness, lightCoords, faceDir, addBackFace
				);
			}
			return false;
		}
		if (!DividedFluidRendering.cuts(pos)) return true;

		final List<float[]> pieces = DividedFluidRendering.clip(pos, new float[]{
			fx + x0.x(), fy + x0.y(), fz + x0.z(), u0, v0,
			fx + x1.x(), fy + x1.y(), fz + x1.z(), u1, v1,
			fx + x2.x(), fy + x2.y(), fz + x2.z(), u2, v2,
			fx + x3.x(), fy + x3.y(), fz + x3.z(), u3, v3
		});
		if (pieces == null) return true;

		for (float[] piece : pieces) {
			this.addFace(
				layer, output, fx, fy, fz,
				new Vector3f(piece[0] - fx, piece[1] - fy, piece[2] - fz), piece[3], piece[4],
				new Vector3f(piece[5] - fx, piece[6] - fy, piece[7] - fz), piece[8], piece[9],
				new Vector3f(piece[10] - fx, piece[11] - fy, piece[12] - fz), piece[13], piece[14],
				new Vector3f(piece[15] - fx, piece[16] - fy, piece[17] - fz), piece[18], piece[19],
				color, brightness, lightCoords, faceDir, addBackFace
			);
		}

		return false;
	}

	@Unique
	@Override
	public void frozenLib$tesselateSides(
		BlockAndTintGetter level,
		BlockPos pos,
		FluidRenderer.Output output,
		BlockState state,
		FluidState[] sides,
		FluidSides.Sides geometry,
		CellPartRenderView view
	) {
		for (int index = 0; index < sides.length; index++) {
			final FluidState fluid = sides[index];
			if (fluid.isEmpty()) continue;

			DividedFluidRendering.beginSide(pos, index, geometry, sides, view);
			try {
				this.tesselate(level, pos, output, state, fluid);
				if (DividedFluidRendering.needsInnerPass(state, geometry, index)) {
					DividedFluidRendering.beginInner();
					try {
						this.tesselate(level, pos, output, state, fluid);
					} finally {
						DividedFluidRendering.endInner();
					}
				}
			} finally {
				DividedFluidRendering.endSide();
			}
		}
	}
}
