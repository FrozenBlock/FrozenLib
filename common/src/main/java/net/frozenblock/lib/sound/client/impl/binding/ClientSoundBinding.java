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

package net.frozenblock.lib.sound.client.impl.binding;

import java.util.Arrays;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.networking.api.ClientNetworkingHelper;
import net.frozenblock.lib.sound.impl.networking.SoundBindingPacket;
import net.frozenblock.lib.sound.mixin.client.binding.SoundEngineAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class ClientSoundBinding {
	public static final int TICKING_SOUND_CAP = 128;
	private static final double REACH = 0.5D;
	private static Entity[] emitters = new Entity[4];
	private static int depth;
	private static boolean packet;
	private static double packetX;
	private static double packetY;
	private static double packetZ;

	public static boolean enter(Entity entity) {
		if (!Minecraft.getInstance().isSameThread()) return false;
		if (depth == emitters.length) emitters = Arrays.copyOf(emitters, depth * 2);
		emitters[depth++] = entity;
		return true;
	}

	public static void exit() {
		emitters[--depth] = null;
	}

	public static boolean enterPacket(double x, double y, double z) {
		if (packet) return false;
		packet = true;
		packetX = x;
		packetY = y;
		packetZ = z;
		return true;
	}

	public static void exitPacket() {
		packet = false;
	}

	public static SoundInstance capped(SoundInstance instance) {
		return capped(instance, tickingSounds());
	}

	public static SoundInstance bind(SoundInstance instance, SoundEvent sound, float volume, float pitch, long seed) {
		final Minecraft minecraft = Minecraft.getInstance();
		if (!minecraft.isSameThread()) return instance;
		if (packet && instance.getX() == packetX && instance.getY() == packetY && instance.getZ() == packetZ) {
			return EmitterMatcher.bind(minecraft.level, instance, sound, volume, pitch, seed, tickingSounds());
		}
		final BindingRules rules = serverBindsSounds() ? BindingRules.TAGS : SoundBindingLoader.rules();
		return bind(instance, sound, volume, pitch, seed, depth == 0 ? null : emitters[depth - 1], minecraft.player, tickingSounds(), rules);
	}

	static boolean serverBindsSounds() {
		return ClientNetworkingHelper.canSendPlay(SoundBindingPacket.PACKET_TYPE);
	}

	static SoundInstance capped(SoundInstance instance, int tickingSounds) {
		return tickingSounds >= TICKING_SOUND_CAP && instance instanceof EmitterSoundInstance sound && sound.canPlaySound() ? sound.fixed() : instance;
	}

	static SoundInstance bind(
		SoundInstance instance,
		SoundEvent sound,
		float volume,
		float pitch,
		long seed,
		@Nullable Entity ticking,
		@Nullable Entity player,
		int tickingSounds,
		BindingRules rules
	) {
		if (tickingSounds >= TICKING_SOUND_CAP) return instance;
		final double x = instance.getX();
		final double y = instance.getY();
		final double z = instance.getZ();
		final Entity emitter = emitterAt(x, y, z, ticking, player, rules);
		if (emitter == null || rules.unbound(sound)) return instance;
		return new EmitterSoundInstance(sound, instance.getSource(), volume, pitch, emitter, seed, x, y, z);
	}

	@Nullable
	static Entity emitterAt(double x, double y, double z, @Nullable Entity ticking, @Nullable Entity player, BindingRules rules) {
		if (ticking != null && reaches(ticking.getBoundingBox(), x, y, z) && emits(ticking, rules)) return ticking;
		return player != null && player.getX() == x && player.getY() == y && player.getZ() == z && emits(player, rules) ? player : null;
	}

	static boolean reaches(AABB box, double x, double y, double z) {
		return x > box.minX - REACH && x < box.maxX + REACH
			&& y > box.minY - REACH && y < box.maxY + REACH
			&& z > box.minZ - REACH && z < box.maxZ + REACH;
	}

	static boolean emits(Entity entity, BindingRules rules) {
		return !entity.isRemoved() && rules.emits(entity);
	}

	private static int tickingSounds() {
		return ((SoundEngineAccessor) Minecraft.getInstance().getSoundManager().soundEngine).frozenLib$getTickingSounds().size();
	}
}
