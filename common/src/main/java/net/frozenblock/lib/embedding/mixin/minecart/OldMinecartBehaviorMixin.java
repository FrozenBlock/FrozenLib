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

package net.frozenblock.lib.embedding.mixin.minecart;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.lib.embedding.impl.view.RailView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(OldMinecartBehavior.class)
public abstract class OldMinecartBehaviorMixin extends MinecartBehavior {

	protected OldMinecartBehaviorMixin(AbstractMinecart minecart) {
		super(minecart);
	}

	@WrapOperation(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;getCurrentBlockPosOrRailBelow()Lnet/minecraft/core/BlockPos;"
		)
	)
	private BlockPos frozenLib$findRaisedRail(AbstractMinecart minecart, Operation<BlockPos> original) {
		return RailView.call(() -> original.call(minecart));
	}

	@WrapOperation(
		method = "tick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private BlockState frozenLib$seeRaisedRail(Level level, BlockPos pos, Operation<BlockState> original) {
		return RailView.call(() -> original.call(level, pos));
	}

	@WrapMethod(method = "moveAlongTrack")
	private void frozenLib$rideRaisedRail(ServerLevel level, Operation<Void> original) {
		RailView.run(() -> original.call(level));
	}

	@WrapOperation(
		method = "moveAlongTrack",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
		)
	)
	private void frozenLib$moveOutsideRailView(AbstractMinecart minecart, MoverType type, Vec3 movement, Operation<Void> original) {
		RailView.outside(() -> original.call(minecart, type, movement));
	}

	// TODO: use WrapOperation with @Slice
	@ModifyArg(
		method = "moveAlongTrack",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/vehicle/minecart/OldMinecartBehavior;setPos(DDD)V",
			ordinal = 0
		),
		index = 1
	)
	private double frozenLib$raiseOntoRail(
		double y,
		@Local(name = "pos") BlockPos pos
	) {
		return y + RailView.raise(this.level(), pos) - (1D - RailView.rise(this.level(), pos));
	}

	@ModifyArg(
		method = "moveAlongTrack",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/vehicle/minecart/OldMinecartBehavior;setPos(DDD)V",
			ordinal = 1
		),
		index = 1
	)
	private double frozenLib$leavePartialRampBack(
		double y,
		@Local(name = "pos") BlockPos pos
	) {
		return y + 1D - RailView.rise(this.level(), pos);
	}

	@ModifyArg(
		method = "moveAlongTrack",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/vehicle/minecart/OldMinecartBehavior;setPos(DDD)V",
			ordinal = 2
		),
		index = 1
	)
	private double frozenLib$leavePartialRampForward(
		double y,
		@Local(name = "pos") BlockPos pos
	) {
		return y + 1D - RailView.rise(this.level(), pos);
	}

	@WrapMethod(method = "getPos")
	private @Nullable Vec3 frozenLib$findRaisedRailPos(double x, double y, double z, Operation<Vec3> original) {
		return RailView.call(() -> original.call(x, y, z));
	}

	@WrapMethod(method = "getPosOffs")
	private @Nullable Vec3 frozenLib$findRaisedRailOffset(double x, double y, double z, double offset, Operation<Vec3> original) {
		return RailView.call(() -> original.call(x, y, z, offset));
	}

	@ModifyExpressionValue(
		method = "moveAlongTrack",
		at = @At(
			value = "CONSTANT",
			args = "doubleValue=0.0078125"
		)
	)
	private double frozenLib$gentlerPartialSlopes(
		double slide,
		@Local(name = "pos") BlockPos pos
	) {
		return slide * RailView.rise(this.level(), pos);
	}

	@ModifyReturnValue(method = "getPos", at = @At("RETURN"))
	private @Nullable Vec3 frozenLib$raisedRailPos(
		@Nullable Vec3 original,
		@Local(argsOnly = true, ordinal = 0) double x,
		@Local(argsOnly = true, ordinal = 1) double y,
		@Local(argsOnly = true, ordinal = 2) double z
	) {
		if (original == null) return original;

		final Level level = this.level();
		BlockPos rail = BlockPos.containing(x, y, z);
		if (level.getBlockState(rail.below()).is(BlockTags.RAILS)) rail = rail.below();
		final double raise = RailView.raise(level, rail);
		final double rise = RailView.rise(level, rail);
		if (raise == 0D && rise >= 1D) return original;

		final double base = rail.getY() + 0.0625D;
		return new Vec3(original.x, base + raise + (original.y - base) * rise, original.z);
	}
}
