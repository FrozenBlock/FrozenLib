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

package net.frozenblock.lib.platform.client.platform;

import com.mojang.serialization.Lifecycle;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.platform.RegistryHelper;
import net.frozenblock.lib.platform.api.registry.DeferredRegister;
import net.frozenblock.lib.platform.registry.NeoDeferredRegister;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;

@UtilityClass
@ClientOnly
public final class ClientRegistryHelperImpl {
	private static final List<Registry<?>> PENDING_REGISTRIES = new ArrayList<>();

	public static <T> DeferredRegister<T> createDeferredRegister(ResourceKey<? extends Registry<T>> registryKey, String namespace) {
		return new NeoDeferredRegister<>(BuiltInClientRegistries.REGISTRY, registryKey, namespace);
	}

	public static <T> MappedRegistry<T> create(
		ResourceKey<? extends Registry<T>> key,
		Lifecycle lifecycle,
		@Nullable RegistryHelper.RegistryBootstrap<T> bootstrap
	) {
		var builder = new RegistryBuilder<>(key).disableRegistrationCheck();
		var registry = (MappedRegistry<T>) builder.create();
		if (bootstrap != null) bootstrap.run(registry);
		PENDING_REGISTRIES.add(registry);
		return registry;
	}

	public static void flushRegistries(NewRegistryEvent event) {
		for (Registry<?> registry : PENDING_REGISTRIES) event.register(registry);
		PENDING_REGISTRIES.clear();
	}
}
