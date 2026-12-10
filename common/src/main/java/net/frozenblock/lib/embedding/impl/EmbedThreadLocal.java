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

package net.frozenblock.lib.embedding.impl;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.frozenblock.lib.event.api.events.LifecycleEvents;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * A per-thread value with fast fields for the server and client threads and one shared {@link ThreadLocal} entry for all other threads.
 */
@ApiStatus.Internal
public final class EmbedThreadLocal<T> {
	@Nullable
	private static volatile ThreadLocal<Object[]> shared;
	private static final AtomicInteger COUNT = new AtomicInteger();
	private static volatile Bound[] bound = new Bound[0];
	private final int index;
	@Nullable
	private final Supplier<? extends T> initial;

	private EmbedThreadLocal(@Nullable Supplier<? extends T> initial) {
		this.index = COUNT.getAndIncrement();
		this.initial = initial;
	}

	public static <T> EmbedThreadLocal<T> create() {
		return new EmbedThreadLocal<>(null);
	}

	public static <T> EmbedThreadLocal<T> withInitial(Supplier<? extends T> initial) {
		return new EmbedThreadLocal<>(initial);
	}

	public static void init() {
		LifecycleEvents.SERVER_STARTING.register(server -> bind(server.getRunningThread()));
		LifecycleEvents.SERVER_STOPPED.register(server -> unbind(server.getRunningThread()));
	}

	public static synchronized void bind(Thread thread) {
		for (Bound entry : bound) {
			if (entry.thread == thread) return;
		}
		final Bound added = new Bound(thread);
		final ThreadLocal<Object[]> local = shared;
		if (local != null && Thread.currentThread() == thread) {
			final Object[] existing = local.get();
			if (existing != null) added.slots = existing;
			local.remove();
		}
		final Bound[] grown = Arrays.copyOf(bound, bound.length + 1);
		grown[bound.length] = added;
		bound = grown;
	}

	public static synchronized void unbind(Thread thread) {
		bound = Arrays.stream(bound).filter(entry -> entry.thread != thread).toArray(Bound[]::new);
	}

	@SuppressWarnings("unchecked")
	public T get() {
		final Object[] slots = this.slots();
		Object value = slots[this.index];
		if (value == null && this.initial != null) {
			value = this.initial.get();
			slots[this.index] = value;
		}
		return (T) value;
	}

	public void set(@Nullable T value) {
		this.slots()[this.index] = value;
	}

	public void remove() {
		final Bound entry = boundTo(Thread.currentThread());
		final ThreadLocal<Object[]> local = shared;
		final Object[] slots = entry != null ? entry.slots : local == null ? null : local.get();
		if (slots != null && this.index < slots.length) slots[this.index] = null;
	}

	private Object[] slots() {
		final Bound entry = boundTo(Thread.currentThread());
		if (entry != null) {
			if (this.index >= entry.slots.length) entry.slots = Arrays.copyOf(entry.slots, Math.max(COUNT.get(), this.index + 1));
			return entry.slots;
		}
		final ThreadLocal<Object[]> local = shared();
		final Object[] slots = local.get();
		if (slots != null && this.index < slots.length) return slots;
		final int length = Math.max(COUNT.get(), this.index + 1);
		final Object[] grown = slots == null ? new Object[length] : Arrays.copyOf(slots, length);
		local.set(grown);
		return grown;
	}

	private static ThreadLocal<Object[]> shared() {
		final ThreadLocal<Object[]> local = shared;
		if (local != null) return local;
		synchronized (EmbedThreadLocal.class) {
			if (shared == null) shared = new ThreadLocal<>();
			return shared;
		}
	}

	@Nullable
	private static Bound boundTo(Thread thread) {
		for (Bound entry : bound) {
			if (entry.thread == thread) return entry;
		}
		return null;
	}

	private static final class Bound {
		private final Thread thread;
		private Object[] slots = new Object[0];

		private Bound(Thread thread) {
			this.thread = thread;
		}
	}
}
