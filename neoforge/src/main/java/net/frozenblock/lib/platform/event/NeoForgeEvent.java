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

package net.frozenblock.lib.platform.event;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.frozenblock.lib.event.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * An {@link Event} backed by an array of its listeners, invoked like Fabric's array-backed events.
 *
 * @param <T> the listener callback type
 */
public class NeoForgeEvent<T> implements Event<T> {
	private final Class<T> listenerType;
	@Nullable
	private final T emptyInvoker;
	private final Function<T[], T> invokerFactory;
	private final List<T> listeners = new ArrayList<>();
	private volatile T invoker;

	public NeoForgeEvent(Class<T> listenerType, Function<T[], T> invokerFactory) {
		this(listenerType, null, invokerFactory);
	}

	public NeoForgeEvent(Class<T> listenerType, @Nullable T emptyInvoker, Function<T[], T> invokerFactory) {
		this.listenerType = listenerType;
		this.emptyInvoker = emptyInvoker;
		this.invokerFactory = invokerFactory;
		this.invoker = this.build();
	}

	@Override
	public synchronized void register(T listener) {
		this.listeners.add(listener);
		this.invoker = this.build();
	}

	@Override
	public synchronized void unregister(T listener) {
		if (this.listeners.remove(listener)) this.invoker = this.build();
	}

	@Override
	public synchronized boolean isRegistered(T listener) {
		return this.listeners.contains(listener);
	}

	@Override
	public synchronized void clearCallbacks() {
		this.listeners.clear();
		this.invoker = this.build();
	}

	@Override
	public T invoker() {
		return this.invoker;
	}

	@SuppressWarnings("unchecked")
	private T build() {
		if (this.listeners.isEmpty() && this.emptyInvoker != null) return this.emptyInvoker;
		return this.invokerFactory.apply(this.listeners.toArray((T[]) Array.newInstance(this.listenerType, this.listeners.size())));
	}
}
