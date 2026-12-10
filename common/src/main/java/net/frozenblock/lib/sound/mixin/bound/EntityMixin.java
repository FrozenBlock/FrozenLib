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

package net.frozenblock.lib.sound.mixin.bound;

import java.util.Map;
import net.frozenblock.lib.sound.impl.bound.BoundSoundHolder;
import net.frozenblock.lib.sound.impl.bound.BoundSoundServer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Entity.class)
public abstract class EntityMixin implements BoundSoundHolder {

	@Unique
	@Nullable
	private Map<Identifier, BoundSoundServer.Entry> frozenLib$boundSounds;

	@Unique
	@Override
	@Nullable
	public Map<Identifier, BoundSoundServer.Entry> frozenLib$boundSounds() {
		return this.frozenLib$boundSounds;
	}

	@Unique
	@Override
	public void frozenLib$setBoundSounds(@Nullable Map<Identifier, BoundSoundServer.Entry> sounds) {
		this.frozenLib$boundSounds = sounds;
	}
}
