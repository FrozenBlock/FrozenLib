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

package net.frozenblock.lib.gravity.api;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.frozenblock.lib.entrypoint.api.CommonEventEntrypoint;
import net.frozenblock.lib.event.api.Event;
import net.frozenblock.lib.event.api.EventRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

public final class GravityAPI {
    public static final Vec3 DEFAULT_GRAVITY = new Vec3(0D, 1D, 0D);
	private static final GravityModification NO_MODIFICATIONS = context -> {};
    public static final Event<GravityModification> MODIFICATIONS = EventRegistry.createEnvironmentEvent(
		GravityModification.class, NO_MODIFICATIONS, callbacks -> context -> {
			for (GravityModification callback : callbacks) callback.modifyGravity(context);
		});
	@ApiStatus.Internal
    private static final Map<ResourceKey<Level>, List<GravityBelt<?>>> GRAVITY_BELTS = new HashMap<>();

    public static void register(ResourceKey<Level> dimension, GravityBelt<?> gravityBelt) {
		getAllBelts(dimension).add(gravityBelt);
    }

    public static List<GravityBelt<?>> getAllBelts(ResourceKey<Level> dimension) {
        return GRAVITY_BELTS.computeIfAbsent(dimension, dimension1 -> new ArrayList<>());
    }

    public static List<GravityBelt<?>> getAllBelts(Level level) {
        return getAllBelts(level.dimension());
    }

    public static Vec3 calculateGravity(ResourceKey<Level> dimension, double y) {
		final List<GravityBelt<?>> belts = GRAVITY_BELTS.get(dimension);
		final GravityModification modifications = MODIFICATIONS.invoker();
		if (modifications == NO_MODIFICATIONS && (belts == null || belts.isEmpty())) return DEFAULT_GRAVITY;
		return calculate(new GravityContext(dimension, y, null, null), belts, modifications);
    }

    public static Vec3 calculateGravity(Level level, double y) {
        return calculateGravity(level.dimension(), y);
    }

    public static Vec3 calculateGravity(Entity entity) {
		final ResourceKey<Level> dimension = entity.level().dimension();
		final List<GravityBelt<?>> belts = GRAVITY_BELTS.get(dimension);
		final GravityModification modifications = MODIFICATIONS.invoker();
		if (modifications == NO_MODIFICATIONS && (belts == null || belts.isEmpty())) return DEFAULT_GRAVITY;
		return calculate(new GravityContext(dimension, entity.getY(), entity, entity.getInBlockState()), belts, modifications);
    }

	private static Vec3 calculate(GravityContext context, @Nullable List<GravityBelt<?>> belts, GravityModification modifications) {
		if (belts != null) {
			for (int i = 0, size = belts.size(); i < size; i++) {
				final GravityBelt<?> belt = belts.get(i);
				if (belt.affectsPosition(context.y)) context.gravity = belt.getGravity(null, context.y);
			}
		}
		modifications.modifyGravity(context);
		return context.gravity;
	}

    public static List<GravityBelt<?>> getAffectingGravityBelts(List<GravityBelt<?>> belts, double y) {
		final List<GravityBelt<?>> gravityBelts = new ArrayList<>();
        for (GravityBelt<?> belt : belts) {
            if (belt.affectsPosition(y)) gravityBelts.add(belt);
        }
        return gravityBelts;
    }

    @FunctionalInterface
    public interface GravityModification extends CommonEventEntrypoint {
        void modifyGravity(GravityContext context);
    }
}
