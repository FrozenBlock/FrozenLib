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

package net.frozenblock.lib.particle.client.api;

import java.util.function.Supplier;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.platform.api.registry.DeferredSimpleParticleType;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.mehvahdjukaar.candlelight.api.PlatformImpl;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;

@ClientOnly
@UtilityClass
public class ParticleProviderRegistry {

	@PlatformImpl
	public static <T extends ParticleOptions> void register(Supplier<ParticleType<T>> type, ParticleProvider<T> provider) {
		throw new AssertionError();
	}

	public static void register(DeferredSimpleParticleType type, ParticleProvider<SimpleParticleType> provider) {
		register(type::get, provider);
	}

	@PlatformImpl
	public static <T extends ParticleOptions> void register(Supplier<ParticleType<T>> type, ParticleResources.SpriteParticleRegistration<T> provider) {
		throw new AssertionError();
	}

	public static <T extends ParticleOptions> void register(DeferredSimpleParticleType type, ParticleResources.SpriteParticleRegistration<SimpleParticleType> provider) {
		register(type::get, provider);
	}
}
