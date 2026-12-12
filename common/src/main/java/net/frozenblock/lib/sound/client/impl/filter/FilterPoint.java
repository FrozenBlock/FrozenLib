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

package net.frozenblock.lib.sound.client.impl.filter;

import net.frozenblock.lib.block.api.waterlike.WaterLikeBlock;
import net.frozenblock.lib.block.impl.waterlike.WaterLikeType;
import net.frozenblock.lib.embedding.impl.fluid.DividedFluids;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.sound.api.filter.FilterCondition;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public final class FilterPoint {
	public static final double ENTER_DEPTH = 0.5D;
	public static final double LEAVE_DEPTH = 0.25D;
	private static final FluidState NO_FLUID = Fluids.EMPTY.defaultFluidState();
	private static final Direction[] OPEN_SIDES = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN};
	private static final int FLUID = 1;
	private static final int WATER_LIKE = 2;
	private static final int BLOCK = 4;
	private static final int BIOME = 8;
	private static final int PRECIPITATION = 16;
	private static final int SKY_LIGHT = 32;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
	@Nullable private Level level;
	private double x;
	private double y;
	private double z;
	private boolean listener;
	private boolean wasInFluid;
	private int sampled;
	private FluidState fluid = NO_FLUID;
	@Nullable
	private ResourceKey<WaterLikeType> waterLike;
	@Nullable private BlockState blockState;
	@Nullable private Holder<Biome> biome;
	private Biome.Precipitation precipitation = Biome.Precipitation.NONE;
	private int skyLight;

	public void atListener(Level level, BlockPos pos, Vec3 position) {
		this.place(level, position.x, position.y, position.z, true, false);
		this.pos.set(pos);
	}

	public void atSound(Level level, double x, double y, double z, boolean raise, boolean wasInFluid) {
		this.place(level, x, y, z, false, wasInFluid);
		this.pos.set(x, y, z);
		if (!raise) return;

		BlockState state = level.getBlockState(this.pos);
		if (closed(state)) {
			for (Direction side : OPEN_SIDES) {
				final BlockState next = level.getBlockState(this.above.setWithOffset(this.pos, side));
				if (closed(next)) continue;
				if (side.getStepX() != 0) this.x = this.pos.getX() + Math.max(side.getStepX(), 0);
				if (side.getStepY() != 0) this.y = this.pos.getY() + Math.max(side.getStepY(), 0);
				if (side.getStepZ() != 0) this.z = this.pos.getZ() + Math.max(side.getStepZ(), 0);
				this.pos.set(this.above);
				state = next;
				break;
			}
		}
		this.blockState = state;
		this.sampled = BLOCK;
	}

	private static boolean closed(BlockState state) {
		return state.canOcclude() && state.getFluidState().isEmpty();
	}

	private void place(Level level, double x, double y, double z, boolean listener, boolean wasInFluid) {
		this.level = level;
		this.x = x;
		this.y = y;
		this.z = z;
		this.listener = listener;
		this.wasInFluid = wasInFluid;
		this.sampled = 0;
	}

	public Level level() {
		return this.level;
	}

	public FluidState fluid() {
		if ((this.sampled & FLUID) == 0) {
			this.sampled |= FLUID;
			this.fluid = this.listener ? this.fluidAtCamera() : this.fluidAtSound();
		}
		return this.fluid;
	}

	private FluidState fluidAtCamera() {
		final FluidState fluid = DividedFluids.at(this.level, this.pos, this.level.getFluidState(this.pos), this.x, this.z);
		if (fluid.isEmpty() || this.y >= this.pos.getY() + fluid.getHeight(this.level, this.pos)) return NO_FLUID;
		return fluid;
	}

	private FluidState fluidAtSound() {
		final FluidState fluid = DividedFluids.at(this.level, this.pos, this.level.getFluidState(this.pos), this.x, this.z);
		if (fluid.isEmpty()) return NO_FLUID;
		if (this.level.getFluidState(this.above.setWithOffset(this.pos, Direction.UP)).is(fluid.getType())) return fluid;
		final double depth = this.pos.getY() + fluid.getOwnHeight() - this.y;
		return depth >= (this.wasInFluid ? LEAVE_DEPTH : ENTER_DEPTH) ? fluid : NO_FLUID;
	}

	public boolean inFluid() {
		return (this.sampled & FLUID) != 0 ? !this.fluid.isEmpty() : this.wasInFluid;
	}

	public @Nullable ResourceKey<WaterLikeType> waterLike() {
		if ((this.sampled & WATER_LIKE) == 0) {
			this.sampled |= WATER_LIKE;
			this.waterLike = !this.fluid().isEmpty()
				&& EmbeddedBlocksImpl.waterLikeState(this.level, this.pos, this.blockState()).getBlock() instanceof WaterLikeBlock waterLikeBlock
				? waterLikeBlock.myWaterLikeType()
				: null;
		}
		return this.waterLike;
	}

	public BlockState blockState() {
		if ((this.sampled & BLOCK) == 0) {
			this.sampled |= BLOCK;
			this.blockState = this.level.getBlockState(this.pos);
		}
		return this.blockState;
	}

	public Holder<Biome> biome() {
		if ((this.sampled & BIOME) == 0) {
			this.sampled |= BIOME;
			this.biome = this.level.getBiome(this.pos);
		}
		return this.biome;
	}

	public Biome.Precipitation precipitation() {
		if ((this.sampled & PRECIPITATION) == 0) {
			this.sampled |= PRECIPITATION;
			this.precipitation = this.level.precipitationAt(this.pos);
		}
		return this.precipitation;
	}

	public int skyLight() {
		if ((this.sampled & SKY_LIGHT) == 0) {
			this.sampled |= SKY_LIGHT;
			this.skyLight = this.level.getBrightness(LightLayer.SKY, this.pos);
		}
		return this.skyLight;
	}

	public boolean matches(FilterCondition condition) {
		return switch (condition) {
			case FilterCondition.FluidIs fluidIs -> {
				final FluidState state = this.fluid();
				yield !state.isEmpty() && fluidIs.fluid().map(tag -> state.is(tag), fluid -> state.is(fluid));
			}
			case FilterCondition.WaterLikeIs waterLikeIs -> waterLikeIs.type().equals(this.waterLike());
			case FilterCondition.BlockIs blockIs -> {
				final BlockState state = this.blockState();
				yield blockIs.block().map(tag -> state.is(tag), block -> state.is(block));
			}
			case FilterCondition.BiomeIs biomeIs -> {
				final Holder<Biome> biome = this.biome();
				yield biomeIs.biome().map(tag -> biome.is(tag), key -> biome.is(key));
			}
			case FilterCondition.DimensionIs dimensionIs -> dimensionIs.dimension().equals(this.level.dimension());
			case FilterCondition.Weather weather -> {
				if (weather.precipitation().isPresent() && this.precipitation() != weather.precipitation().get()) yield false;
				yield weather.thundering().isEmpty() || this.level.isThundering() == weather.thundering().get();
			}
			case FilterCondition.SkyLight light -> {
				final int skyLight = this.skyLight();
				yield skyLight >= light.min() && skyLight <= light.max();
			}
			case FilterCondition.AllOf all -> {
				for (FilterCondition term : all.terms()) {
					if (!this.matches(term)) yield false;
				}
				yield true;
			}
			case FilterCondition.AnyOf any -> {
				for (FilterCondition term : any.terms()) {
					if (this.matches(term)) yield true;
				}
				yield false;
			}
			case FilterCondition.Not not -> !this.matches(not.term());
		};
	}
}
