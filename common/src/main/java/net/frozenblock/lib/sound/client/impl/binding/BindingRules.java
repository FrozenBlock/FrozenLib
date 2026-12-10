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

import net.frozenblock.lib.tag.api.FrozenLibEntityTypeTags;
import net.frozenblock.lib.tag.api.FrozenLibSoundEventTags;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
public interface BindingRules {
	BindingRules TAGS = new BindingRules() {
		@Override
		public boolean emits(Entity entity) {
			return entity.is(FrozenLibEntityTypeTags.EMITS_BOUND_SOUNDS);
		}

		@Override
		public boolean unbound(SoundEvent sound) {
			return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound).is(FrozenLibSoundEventTags.UNBOUND_SOUNDS);
		}
	};

	boolean emits(Entity entity);

	boolean unbound(SoundEvent sound);
}
