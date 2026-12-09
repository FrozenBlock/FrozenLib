/*
 * Copyright (C) 2024-2026 FrozenBlock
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

package net.frozenblock.lib.particle.options;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.frozenblock.lib.particle.FrozenLibParticleTypes;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.Vec3;

public record WindParticleOptions(int lifespan, Vec3 velocity, ParticleLength length) implements ParticleOptions {
	public static final MapCodec<WindParticleOptions> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		Codec.INT.fieldOf("lifespan").forGetter(WindParticleOptions::lifespan),
		Vec3.CODEC.fieldOf("velocity").forGetter(WindParticleOptions::velocity),
		ParticleLength.CODEC.fieldOf("length").forGetter(WindParticleOptions::length)
	).apply(instance, WindParticleOptions::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, WindParticleOptions> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, WindParticleOptions::lifespan,
		Vec3.STREAM_CODEC, WindParticleOptions::velocity,
		ParticleLength.STREAM_CODEC, WindParticleOptions::length,
		WindParticleOptions::new
	);

	public WindParticleOptions(int lifespan, Vec3 velocity) {
		this(lifespan, velocity, ParticleLength.SMALL);
	}

	public WindParticleOptions(int lifespan, double xVel, double yVel, double zVel, ParticleLength length) {
		this(lifespan, new Vec3(xVel, yVel, zVel), length);
	}

	public WindParticleOptions(int lifespan, double xVel, double yVel, double zVel) {
		this(lifespan, new Vec3(xVel, yVel, zVel), ParticleLength.SMALL);
	}

	@Override
	public ParticleType<?> getType() {
		if (this.length == ParticleLength.MEDIUM) return FrozenLibParticleTypes.WIND_MEDIUM.get();
		return FrozenLibParticleTypes.WIND_SMALL.get();
	}

	public enum ParticleLength implements StringRepresentable {
		SMALL("small", 1D, 0.25F, 1F, 0),
		MEDIUM("medium", 1.2D, 0.1F, 3.2F, 1);
		public static final Codec<ParticleLength> CODEC = StringRepresentable.fromEnum(ParticleLength::values);
		public static final StreamCodec<ByteBuf, ParticleLength> STREAM_CODEC = ByteBufCodecs.enumCodec(ParticleLength.class, ParticleLength::id);

		private final String name;
		private final double windMovementScale;
		private final float rotationChangeAmount;
		private final float quadSizeScale;
		private final int id;

		ParticleLength(String name, double windMovementScale, float rotationChangeAmount, float quadSizeScale, int id) {
			this.name = name;
			this.windMovementScale = windMovementScale;
			this.rotationChangeAmount = rotationChangeAmount;
			this.quadSizeScale = quadSizeScale;
			this.id = id;
		}

		public double windMovementScale() {
			return this.windMovementScale;
		}

		public float rotationChangeAmount() {
			return this.rotationChangeAmount;
		}

		public float quadSizeScale() {
			return this.quadSizeScale;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}

		public int id() {
			return this.id;
		}
	}
}
