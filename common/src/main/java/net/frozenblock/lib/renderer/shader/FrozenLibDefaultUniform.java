package net.frozenblock.lib.renderer.shader;

import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;

/**
 * A helper Default Uniform interface, that takes {@link GameRenderState} as a parameter directly when updating.
 * <p>
 * Should be attached to the {@link GameRenderer}
 */
@ClientOnly
public interface FrozenLibDefaultUniform extends AutoCloseable {
	/**
	 * Updates the values of the uniform.
	 * @param gameRenderState The current {@link GameRenderState}.
	 */
	void update(GameRenderState gameRenderState);
}
