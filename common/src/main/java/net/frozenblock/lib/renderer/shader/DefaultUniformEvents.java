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

package net.frozenblock.lib.renderer.shader;

import com.mojang.renderpearl.api.commands.RenderPass;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.entrypoint.api.ClientEventEntrypoint;
import net.frozenblock.lib.event.api.Event;
import net.frozenblock.lib.event.api.EventRegistry;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.GameRenderer;
import org.jetbrains.annotations.ApiStatus;
import java.util.ArrayList;
import java.util.List;

/**
 * Events pertaining to Default Uniforms (e.g., {@code Globals}).
 */
@ClientOnly
@UtilityClass
public final class DefaultUniformEvents {
	/**
	 * The event that is triggered when the {@link GameRenderer} is created.
	 * <p>
	 * Is used to register new {@link FrozenLibDefaultUniform}s to the {@link GameRenderer}.
	 */
	public static final Event<Register> REGISTER = EventRegistry.createEnvironmentEvent(Register.class,
		callbacks -> registry -> {
			for (var callback : callbacks) callback.register(registry);
		});

	/**
	 * The event that is triggered when {@link com.mojang.blaze3d.systems.RenderSystem#bindDefaultUniforms(RenderPass) bindDefaultUniforms} starts.
	 * <p>
	 * Should only be used for binding Default Uniforms.
	 */
	public static final Event<Bind> BIND = EventRegistry.createEnvironmentEvent(Bind.class,
		callbacks -> renderPass -> {
			for (var callback : callbacks) callback.bind(renderPass);
		});

	/**
	 * A functional interface representing a Register event.
	 */
	@FunctionalInterface
	public interface Register extends ClientEventEntrypoint {
		/**
		 * The event that is triggered when the {@link GameRenderer} is created.
		 * <p>
		 * Should only be used to register new {@link FrozenLibDefaultUniform}s to the {@link GameRenderer}.
		 */
		void register(Context registry);

		final class Context {
			@ApiStatus.Internal
			private final List<FrozenLibDefaultUniform> newDefaultUniforms = new ArrayList<>();

			@ApiStatus.Internal
			public Context() {}

			public void register(FrozenLibDefaultUniform defaultUniform) {
				this.newDefaultUniforms.add(defaultUniform);
			}

			@ApiStatus.Internal
			public List<FrozenLibDefaultUniform> newDefaultUniforms() {
				return List.copyOf(this.newDefaultUniforms);
			}
		}
	}

	/**
	 * A functional interface representing a Bind event.
	 */
	@FunctionalInterface
	public interface Bind extends ClientEventEntrypoint {
		/**
		 * Runs when {@link com.mojang.blaze3d.systems.RenderSystem#bindDefaultUniforms(RenderPass) bindDefaultUniforms} starts.
		 * <p>
		 * Should only be used for binding Default Uniforms.
		 */
		void bind(RenderPass renderPass);
	}
}
