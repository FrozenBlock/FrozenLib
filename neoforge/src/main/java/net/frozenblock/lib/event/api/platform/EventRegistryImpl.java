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

package net.frozenblock.lib.event.api.platform;

import java.util.function.Function;
import net.frozenblock.lib.entrypoint.impl.FrozenLibEntrypoints;
import net.frozenblock.lib.event.api.Event;
import net.frozenblock.lib.event.impl.EventType;
import net.frozenblock.lib.platform.event.NeoForgeEvent;

public final class EventRegistryImpl{

	@SuppressWarnings("unchecked")
	public static <T> Event<T> createEnvironmentEvent(Class<? super T> type, Function<T[], T> invokerFactory) {
		final NeoForgeEvent<T> event = new NeoForgeEvent<>((Class<T>) type, invokerFactory);
		autoRegister(event, type);
		return event;
	}

	public static <T> Event<T> createEnvironmentEvent(Class<T> type, T emptyInvoker, Function<T[], T> invokerFactory) {
		final NeoForgeEvent<T> event = new NeoForgeEvent<>(type, emptyInvoker, invokerFactory);
		autoRegister(event, type);
		return event;
	}

	@SuppressWarnings("unchecked")
	private static <T> void autoRegister(Event<T> event, Class<? super T> type) {
		for (var eventType : EventType.VALUES) {
			if (!eventType.listener().isAssignableFrom(type)) continue;
			FrozenLibEntrypoints.forEachDeclaredEntrypoint(eventType.entrypoint(), eventType.listener(), entrypoint -> {
				if (type.isAssignableFrom(entrypoint.getClass())) {
					event.register((T) entrypoint);
				}
			});
			break;
		}
	}
}
