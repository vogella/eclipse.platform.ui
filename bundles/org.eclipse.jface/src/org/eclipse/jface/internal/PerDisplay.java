/*******************************************************************************
 * Copyright (c) 2026 vogella GmbH and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     vogella GmbH - initial API and implementation
 *******************************************************************************/
package org.eclipse.jface.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.eclipse.swt.SWTException;
import org.eclipse.swt.widgets.Display;

/**
 * State that JFace keeps once per {@link Display} instead of once per process,
 * so that several Displays in one JVM, each with its own UI thread (one per
 * user session of a server that renders SWT for browsers), do not share
 * registries, singletons and settings.
 * <p>
 * The Display of a call is the Display of the calling UI thread. A thread
 * without a Display uses the only Display alive, if it has used JFace, so a
 * desktop application with one Display behaves as with a static field, also
 * from background threads. While several Displays are alive, such a thread
 * gets no Display's state, whether or not they have used JFace.
 * While no Display is alive the value lives in a process-wide slot; the first
 * Display adopts a value created there, so nothing set up before the Display
 * existed is lost.
 * </p>
 * <p>
 * A process that hosts several Displays, such as a worker of user sessions,
 * may set the system property <code>org.eclipse.jface.multiDisplay</code> to
 * <code>true</code>: then a thread without a Display never uses a Display, also
 * while only one is alive, and nothing created before the first Display is
 * adopted.
 * </p>
 * <p>
 * Two kinds exist:
 * </p>
 * <ul>
 * <li>{@link #lazy(Function)}: an object created on first use for each Display,
 * such as a registry or a singleton. A thread without a Display while several
 * Displays are alive, or in a process with several Displays, gets an
 * {@link IllegalStateException}, because picking one would hand it another
 * user's state.</li>
 * <li>{@link #setting(Object)}: a value set per Display with a process-wide
 * default. A Display without its own value, and a thread without a Display
 * while several Displays are alive, read the default. Such a thread may set the
 * default only while no Display uses JFace, in a process with several
 * Displays; otherwise it gets an {@link IllegalStateException}.</li>
 * </ul>
 * <p>
 * The value of a Display is dropped when the Display is disposed. This class
 * is thread safe; a lazy value is created exactly once per Display.
 * </p>
 *
 * @param <T> the type of the value
 */
public final class PerDisplay<T> {

	/** The system property that declares a process with several Displays. */
	public static final String MULTI_DISPLAY = "org.eclipse.jface.multiDisplay"; //$NON-NLS-1$

	/** The live Displays any scope has seen; changed only under its own lock, read without. */
	private static final Set<Display> known = ConcurrentHashMap.newKeySet();

	/** Every scope, to drop the values of a disposed Display; guarded by {@link #known}. */
	private static final List<PerDisplay<?>> scopes = new ArrayList<>();

	private final Function<Display, T> factory;
	private final Map<Display, T> values = new HashMap<>();
	/** The value outside any Display: the default of a setting, or the pre-Display value of a lazy scope. */
	private T shared;
	/** Whether a lazy scope's pre-Display value was taken over by a Display. */
	private boolean adopted;

	private PerDisplay(Function<Display, T> factory, T shared) {
		this.factory = factory;
		this.shared = shared;
		synchronized (known) {
			scopes.add(this);
		}
	}

	/**
	 * Returns a scope that creates its value per Display on first use.
	 *
	 * @param factory creates the value of a Display; it gets <code>null</code>
	 *                while no Display is alive
	 * @return the new scope
	 */
	public static <T> PerDisplay<T> lazy(Function<Display, T> factory) {
		if (factory == null) {
			throw new IllegalArgumentException("factory"); //$NON-NLS-1$
		}
		return new PerDisplay<>(factory, null);
	}

	/**
	 * Returns a scope that holds a value per Display with a process-wide
	 * default.
	 *
	 * @param processDefault the value of every Display that has none of its own
	 * @return the new scope
	 */
	public static <T> PerDisplay<T> setting(T processDefault) {
		return new PerDisplay<>(null, processDefault);
	}

	/**
	 * Returns the Display of the calling thread, else the only Display alive
	 * that has used JFace (not in a process with several Displays), else
	 * <code>null</code>.
	 *
	 * @return the Display the calling thread works for, or <code>null</code>
	 */
	public static Display currentDisplay() {
		Display display = Display.getCurrent();
		if (display != null || multiDisplay()) {
			return display;
		}
		prune();
		Display only;
		synchronized (known) {
			if (known.size() != 1) {
				return null;
			}
			only = known.iterator().next();
		}
		return otherAlive(only) ? null : only;
	}

	private static boolean multiDisplay() {
		return Boolean.getBoolean(MULTI_DISPLAY);
	}

	private static boolean severalAlive() {
		prune();
		Display first;
		synchronized (known) {
			if (known.size() > 1) {
				return true;
			}
			first = known.isEmpty() ? null : known.iterator().next();
		}
		return first != null ? otherAlive(first) : aliveDisplays(2).size() > 1;
	}

	/** Whether a Display other than the given one is alive, also one that has not used JFace. */
	private static boolean otherAlive(Display display) {
		Set<Display> alive = aliveDisplays(2);
		alive.remove(display);
		return !alive.isEmpty();
	}

	/** Up to {@code max} Displays alive, found through the threads they run on. */
	private static Set<Display> aliveDisplays(int max) {
		ThreadGroup root = Thread.currentThread().getThreadGroup();
		while (root.getParent() != null) {
			root = root.getParent();
		}
		Thread[] threads;
		int count;
		do {
			threads = new Thread[root.activeCount() + 16];
			count = root.enumerate(threads, true);
		} while (count == threads.length);
		Set<Display> found = new HashSet<>();
		for (int i = 0; i < count && found.size() < max; i++) {
			Display each = Display.findDisplay(threads[i]);
			if (each != null && !each.isDisposed()) {
				found.add(each);
			}
		}
		return found;
	}

	private static int alive() {
		prune();
		return known.size();
	}

	/** Drops the values of every Display that was disposed without its dispose hook running. */
	private static void prune() {
		List<Display> disposed = new ArrayList<>();
		List<PerDisplay<?>> all;
		synchronized (known) {
			for (Display each : known) {
				if (each.isDisposed()) {
					disposed.add(each);
				}
			}
			if (disposed.isEmpty()) {
				return;
			}
			known.removeAll(disposed);
			all = new ArrayList<>(scopes);
		}
		for (PerDisplay<?> scope : all) {
			for (Display each : disposed) {
				scope.forget(each);
			}
		}
	}

	private static IllegalStateException noDisplay() {
		return new IllegalStateException("No Display for thread " + Thread.currentThread().getName() //$NON-NLS-1$
				+ ": with several Displays, JFace state can only be reached from a UI thread"); //$NON-NLS-1$
	}

	/**
	 * Returns the value for the Display of the calling thread (see the class
	 * comment for threads without a Display).
	 *
	 * @return the value
	 * @throws IllegalStateException for a lazy scope, on a thread without a
	 *                               Display while several Displays are alive or
	 *                               in a process with several Displays
	 */
	public T get() {
		Display display = currentDisplay();
		if (display != null) {
			return get(display);
		}
		if (factory != null && (multiDisplay() || severalAlive())) {
			throw noDisplay();
		}
		synchronized (this) {
			if (factory != null && shared == null) {
				shared = factory.apply(null);
			}
			return shared;
		}
	}

	/**
	 * Returns the value of the given Display, creating it for a lazy scope.
	 *
	 * @param display the Display, not <code>null</code>
	 * @return the value
	 */
	public T get(Display display) {
		track(display);
		synchronized (this) {
			if (factory == null) {
				return values.containsKey(display) ? values.get(display) : shared;
			}
			T value = values.get(display);
			if (value != null) {
				return value;
			}
			if (adoptable(display)) {
				value = shared;
				shared = null;
			} else {
				value = factory.apply(display);
			}
			adopted = true;
			if (!display.isDisposed()) {
				values.put(display, value);
			}
			return value;
		}
	}

	/** Whether the given Display takes over the value a lazy scope created before any Display. */
	private boolean adoptable(Display display) {
		return factory != null && shared != null && !adopted && !display.isDisposed() && !multiDisplay()
				&& !otherAlive(display);
	}

	/**
	 * Returns the value the given Display has of its own, or for a lazy scope
	 * the value created before any Display that it would adopt, without
	 * creating one or reading the default.
	 *
	 * @param display the Display, not <code>null</code>
	 * @return the value, or <code>null</code>
	 */
	public synchronized T peek(Display display) {
		T value = values.get(display);
		return value == null && adoptable(display) ? shared : value;
	}

	/**
	 * Returns the value the Display of the calling thread has of its own,
	 * without creating one; without a Display, the process-wide value.
	 *
	 * @return the value, or <code>null</code>
	 */
	public T peek() {
		Display display = currentDisplay();
		if (display != null) {
			return peek(display);
		}
		synchronized (this) {
			return shared;
		}
	}

	/**
	 * Sets the value of the Display of the calling thread; without one, the
	 * process-wide value (the default of a setting).
	 *
	 * @param value the new value
	 * @throws IllegalStateException on a thread without a Display while several
	 *                               Displays are alive, or while any is in a
	 *                               process with several Displays
	 */
	public void set(T value) {
		Display display = currentDisplay();
		if (display != null) {
			set(display, value);
			return;
		}
		if (multiDisplay() ? alive() > 0 : severalAlive()) {
			throw noDisplay();
		}
		synchronized (this) {
			shared = value;
		}
	}

	/**
	 * Sets the value of the given Display. For a lazy scope, <code>null</code>
	 * makes the next {@link #get()} create a new value.
	 *
	 * @param display the Display, not <code>null</code>
	 * @param value   the new value
	 */
	public void set(Display display, T value) {
		synchronized (this) {
			values.put(display, value);
			if (factory != null) {
				adopted = true;
				shared = null;
			}
		}
		track(display);
	}

	private synchronized void forget(Display display) {
		values.remove(display);
	}

	/**
	 * Remembers a Display and drops its values from every scope when it is
	 * disposed. Values left behind, such as those created during the disposal,
	 * are dropped by the next call that checks for disposed Displays.
	 */
	private static void track(Display display) {
		if (known.contains(display)) {
			return;
		}
		prune();
		boolean added;
		synchronized (known) {
			added = !display.isDisposed() && known.add(display);
		}
		if (!added) {
			return;
		}
		Runnable forget = () -> {
			List<PerDisplay<?>> scopesNow;
			synchronized (known) {
				known.remove(display);
				scopesNow = new ArrayList<>(scopes);
			}
			for (PerDisplay<?> scope : scopesNow) {
				scope.forget(display);
			}
		};
		try {
			if (display.getThread() == Thread.currentThread()) {
				display.disposeExec(forget);
			} else {
				// a Display may run pending runnables only after its dispose hooks
				display.asyncExec(() -> {
					if (display.isDisposed()) {
						forget.run();
					} else {
						display.disposeExec(forget);
					}
				});
			}
		} catch (SWTException e) {
			// disposed meanwhile
			forget.run();
		}
	}
}
