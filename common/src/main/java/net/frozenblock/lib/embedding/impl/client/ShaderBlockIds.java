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

package net.frozenblock.lib.embedding.impl.client;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import lombok.experimental.UtilityClass;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Gives the quads of embeds and casts the block id a shader pack knows them by, when Iris draws the terrain.
 */
@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class ShaderBlockIds {
	public static final boolean PRESENT;
	@Nullable
	private static final Class<?> ENCODER;
	@Nullable
	private static final MethodHandle BEGIN;
	@Nullable
	private static final MethodHandle IDS;

	static {
		Class<?> encoder = null;
		MethodHandle begin = null;
		MethodHandle ids = null;
		try {
			final ClassLoader loader = ShaderBlockIds.class.getClassLoader();
			final MethodHandles.Lookup lookup = MethodHandles.publicLookup();
			final Class<?> found = Class.forName("net.irisshaders.iris.vertices.sodium.terrain.VertexEncoderInterface", false, loader);
			final MethodHandle foundBegin = lookup
				.findVirtual(found, "beginBlock", MethodType.methodType(void.class, int.class, byte.class, byte.class, int.class, int.class, int.class))
				.asType(MethodType.methodType(void.class, Object.class, int.class, byte.class, byte.class, int.class, int.class, int.class));
			final Class<?> settings = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings", false, loader);
			final Object instance = lookup.findStaticGetter(settings, "INSTANCE", settings).invoke();
			final MethodHandle foundIds = lookup.findVirtual(settings, "getBlockStateIds", MethodType.methodType(Object2IntMap.class)).bindTo(instance);
			encoder = found;
			begin = foundBegin;
			ids = foundIds;
		} catch (Throwable ignored) {}
		ENCODER = encoder;
		BEGIN = begin;
		IDS = ids;
		PRESENT = begin != null;
	}

	@SuppressWarnings("unchecked")
	@Nullable
	private static Object2IntMap<BlockState> ids() {
		if (IDS == null) return null;
		try {
			return (Object2IntMap<BlockState>) IDS.invokeExact();
		} catch (Throwable ignored) {
			return null;
		}
	}

	public static void begin(@Nullable Object renderer, BlockState state, BlockPos pos) {
		if (BEGIN == null || renderer == null || !ENCODER.isInstance(renderer)) return;
		final Object2IntMap<BlockState> ids = ids();
		if (ids == null) return;
		try {
			BEGIN.invokeExact(renderer, ids.getOrDefault(state, -1), (byte) 0, (byte) state.getLightEmission(), pos.getX(), pos.getY(), pos.getZ());
		} catch (Throwable ignored) {}
	}

	public static void begin(BlockAndTintGetter level, BlockState state, BlockPos pos) {
		if (PRESENT && level instanceof CellPartRenderView view) begin(view.frozenLib$shaderRenderer(), state, pos);
	}
}
