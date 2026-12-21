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
package org.eclipse.jface.tests.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.eclipse.jface.internal.PerDisplay;
import org.eclipse.jface.resource.JFaceResources;
import org.eclipse.swt.widgets.Display;
import org.junit.jupiter.api.Test;

/**
 * The per-Display state of JFace with one Display: the behaviour of the static
 * fields it replaces, also on threads without a Display. Several Displays in
 * one JVM, which not every platform allows, are tested in swt-skia.
 */
public class PerDisplayTest {

	private static <T> T onOtherThread(Supplier<T> supplier) throws Exception {
		CompletableFuture<T> result = new CompletableFuture<>();
		Thread thread = new Thread(() -> {
			try {
				result.complete(supplier.get());
			} catch (Throwable t) {
				result.completeExceptionally(t);
			}
		});
		thread.start();
		try {
			return result.get(30, TimeUnit.SECONDS);
		} catch (ExecutionException e) {
			if (e.getCause() instanceof RuntimeException cause) {
				throw cause;
			}
			throw e;
		}
	}

	@Test
	public void lazyValueIsCreatedOncePerDisplay() throws Exception {
		Display display = Display.getDefault();
		PerDisplay<Object> scope = PerDisplay.lazy(d -> new Object());
		Object value = scope.get();
		assertNotNull(value);
		assertSame(value, scope.get());
		assertSame(value, scope.get(display));
		assertSame(value, scope.peek(display));
		// a thread without a Display gets the value of the only Display
		assertSame(value, onOtherThread(scope::get));
		scope.set(null);
		assertNotSame(value, scope.get());
	}

	@Test
	public void settingFallsBackToTheDefault() throws Exception {
		Display display = Display.getDefault();
		PerDisplay<String> setting = PerDisplay.setting("default");
		assertEquals("default", setting.get());
		assertNull(setting.peek(display));
		setting.set("own");
		assertEquals("own", setting.get());
		assertEquals("own", onOtherThread(setting::get));
		setting.set(null);
		assertNull(setting.get());
	}

	@Test
	public void registriesAreThoseOfTheDisplay() throws Exception {
		Display display = Display.getDefault();
		assertSame(JFaceResources.getColorRegistry(), JFaceResources.getColorRegistry());
		assertSame(display, JFaceResources.getDialogFont().getDevice());
		assertSame(JFaceResources.getColorRegistry(), onOtherThread(JFaceResources::getColorRegistry));
		assertSame(JFaceResources.getImageRegistry(), onOtherThread(JFaceResources::getImageRegistry));
	}

	@Test
	public void multiDisplayProcessNeedsTheUiThread() throws Exception {
		Display.getDefault();
		PerDisplay<Object> scope = PerDisplay.lazy(d -> new Object());
		PerDisplay<String> setting = PerDisplay.setting("default");
		Object value = scope.get();
		System.setProperty(PerDisplay.MULTI_DISPLAY, "true");
		try {
			assertSame(value, scope.get());
			assertThrows(IllegalStateException.class, () -> onOtherThread(scope::get),
					"a thread without a Display may not guess one");
			assertEquals("default", onOtherThread(setting::get));
		} finally {
			System.clearProperty(PerDisplay.MULTI_DISPLAY);
		}
	}
}
