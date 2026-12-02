/*******************************************************************************
 * Copyright (c) 2026 Eclipse Foundation and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     Eclipse Foundation - initial API and implementation
 *******************************************************************************/
package org.eclipse.ui.internal.ide.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.Status;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.ide.IWorkspaceLaunchData;
import org.eclipse.ui.ide.IWorkspaceLauncher;
import org.eclipse.ui.ide.IWorkspaceLauncherDescriptor;
import org.eclipse.ui.ide.WorkspaceLaunchers;
import org.eclipse.ui.internal.ide.ChooseWorkspaceData;
import org.eclipse.ui.internal.ide.WorkspaceLauncherRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkspaceLauncherTest {

	private String previousConfiguredId;
	private String previousSystemProperty;

	@BeforeEach
	void saveState() {
		previousSystemProperty = System.getProperty(WorkspaceLaunchers.SYSTEM_PROPERTY);
		previousConfiguredId = WorkspaceLaunchers.getConfiguredLauncherId();
		System.clearProperty(WorkspaceLaunchers.SYSTEM_PROPERTY);
		WorkspaceLaunchers.setActiveLauncherId(null);
	}

	@AfterEach
	void restoreState() {
		if (previousSystemProperty != null) {
			System.setProperty(WorkspaceLaunchers.SYSTEM_PROPERTY, previousSystemProperty);
		} else {
			System.clearProperty(WorkspaceLaunchers.SYSTEM_PROPERTY);
		}
		if (WorkspaceLaunchers.DEFAULT_LAUNCHER_ID.equals(previousConfiguredId)) {
			WorkspaceLaunchers.setActiveLauncherId(null);
		} else {
			WorkspaceLaunchers.setActiveLauncherId(previousConfiguredId);
		}
	}

	@Test
	void classicLauncherIsRegisteredByDefault() {
		List<IWorkspaceLauncherDescriptor> launchers = WorkspaceLaunchers.getLaunchers();
		assertFalse(launchers.isEmpty(), "Expected at least the built-in classic launcher");
		assertEquals(WorkspaceLaunchers.DEFAULT_LAUNCHER_ID, launchers.get(0).getId());
		assertTrue(WorkspaceLaunchers.getLauncher(WorkspaceLaunchers.DEFAULT_LAUNCHER_ID).isPresent());
		assertFalse(launchers.get(0).handlesStyling());
	}

	@Test
	void resolutionPrecedenceSystemPropertyOverConfigurationPreference() {
		assertEquals(WorkspaceLaunchers.DEFAULT_LAUNCHER_ID, WorkspaceLaunchers.getActiveLauncherId());
		assertFalse(WorkspaceLaunchers.isOverriddenBySystemProperty());

		WorkspaceLaunchers.setActiveLauncherId("com.example.custom");
		assertEquals("com.example.custom", WorkspaceLaunchers.getConfiguredLauncherId());
		assertEquals("com.example.custom", WorkspaceLaunchers.getActiveLauncherId());

		System.setProperty(WorkspaceLaunchers.SYSTEM_PROPERTY, "com.example.cli");
		assertTrue(WorkspaceLaunchers.isOverriddenBySystemProperty());
		assertEquals("com.example.cli", WorkspaceLaunchers.getActiveLauncherId());
		assertEquals("com.example.custom", WorkspaceLaunchers.getConfiguredLauncherId());

		System.clearProperty(WorkspaceLaunchers.SYSTEM_PROPERTY);
		WorkspaceLaunchers.setActiveLauncherId(null);
		assertEquals(WorkspaceLaunchers.DEFAULT_LAUNCHER_ID, WorkspaceLaunchers.getActiveLauncherId());
	}

	@Test
	void unknownLauncherIdFallsBackToClassic() {
		WorkspaceLaunchers.setActiveLauncherId("com.example.nonexistent");
		WorkspaceLauncherRegistry registry = new WorkspaceLauncherRegistry();
		Optional<IWorkspaceLauncherDescriptor> resolved = registry.resolveActiveDescriptor();
		assertTrue(resolved.isPresent());
		assertEquals(WorkspaceLaunchers.DEFAULT_LAUNCHER_ID, resolved.get().getId());
	}

	@Test
	void chooseWorkspaceDataImplementsIWorkspaceLaunchData() {
		IWorkspaceLaunchData data = new ChooseWorkspaceData("/tmp/default-ws");
		data.setShowDialog(false);
		assertFalse(data.getShowDialog());
		data.setShowDialog(true);
		assertTrue(data.getShowDialog());
		data.workspaceSelected("/tmp/chosen-ws");
		assertEquals("/tmp/chosen-ws", data.getSelection());
	}

	@Test
	void ideApplicationInvokesCustomLauncherAndSelectsWorkspace() {
		StubRegistry registry = new StubRegistry();
		registry.register("custom.a", false, (shell, data, force) -> {
			data.workspaceSelected("/tmp/custom-ws");
			return IWorkspaceLauncher.Result.SELECTED;
		});
		WorkspaceLaunchers.setActiveLauncherId("custom.a");

		AtomicBoolean fallbackCalled = new AtomicBoolean();
		IDEApplication app = new TestIDEApplication(fallbackCalled);
		ChooseWorkspaceData data = new ChooseWorkspaceData("/tmp/default-ws");

		app.promptWithWorkspaceLauncher(null, data, false, registry);

		assertEquals("/tmp/custom-ws", data.getSelection());
		assertFalse(fallbackCalled.get());
	}

	@Test
	void ideApplicationClearsSelectionOnCancel() {
		StubRegistry registry = new StubRegistry();
		registry.register("custom.cancel", false, (shell, data, force) -> {
			data.workspaceSelected("/tmp/stale");
			return IWorkspaceLauncher.Result.CANCELED;
		});
		WorkspaceLaunchers.setActiveLauncherId("custom.cancel");

		AtomicBoolean fallbackCalled = new AtomicBoolean();
		IDEApplication app = new TestIDEApplication(fallbackCalled);
		ChooseWorkspaceData data = new ChooseWorkspaceData("/tmp/default-ws");

		app.promptWithWorkspaceLauncher(null, data, true, registry);

		assertNull(data.getSelection());
		assertFalse(fallbackCalled.get());
	}

	@Test
	void ideApplicationSupportsSwitchingLaunchersWithForce() {
		StubRegistry registry = new StubRegistry();
		AtomicBoolean secondForced = new AtomicBoolean();

		registry.register("custom.first", true, (shell, data, force) -> {
			WorkspaceLaunchers.setActiveLauncherId("custom.second");
			return IWorkspaceLauncher.Result.SWITCH_LAUNCHER;
		});
		registry.register("custom.second", false, (shell, data, force) -> {
			secondForced.set(force);
			data.workspaceSelected("/tmp/switched-ws");
			return IWorkspaceLauncher.Result.SELECTED;
		});
		WorkspaceLaunchers.setActiveLauncherId("custom.first");

		AtomicBoolean fallbackCalled = new AtomicBoolean();
		IDEApplication app = new TestIDEApplication(fallbackCalled);
		ChooseWorkspaceData data = new ChooseWorkspaceData("/tmp/default-ws");

		app.promptWithWorkspaceLauncher(null, data, false, registry);

		assertTrue(secondForced.get(), "Switched launcher must be prompted with force=true");
		assertEquals("/tmp/switched-ws", data.getSelection());
		assertFalse(fallbackCalled.get());
	}

	@Test
	void ideApplicationFallsBackWhenSwitchDoesNotChangeLauncher() {
		StubRegistry registry = new StubRegistry();
		AtomicInteger calls = new AtomicInteger();
		registry.register("custom.loop", false, (shell, data, force) -> {
			calls.incrementAndGet();
			return IWorkspaceLauncher.Result.SWITCH_LAUNCHER;
		});
		WorkspaceLaunchers.setActiveLauncherId("custom.loop");

		AtomicBoolean fallbackCalled = new AtomicBoolean();
		IDEApplication app = new TestIDEApplication(fallbackCalled);
		ChooseWorkspaceData data = new ChooseWorkspaceData("/tmp/default-ws");

		app.promptWithWorkspaceLauncher(null, data, false, registry);

		assertEquals(1, calls.get());
		assertTrue(fallbackCalled.get());
	}

	@Test
	void ideApplicationFallsBackWhenLauncherThrows() {
		StubRegistry registry = new StubRegistry();
		registry.register("custom.broken", false, (shell, data, force) -> {
			throw new IllegalStateException("boom");
		});
		WorkspaceLaunchers.setActiveLauncherId("custom.broken");

		AtomicBoolean fallbackCalled = new AtomicBoolean();
		IDEApplication app = new TestIDEApplication(fallbackCalled);
		ChooseWorkspaceData data = new ChooseWorkspaceData("/tmp/default-ws");

		app.promptWithWorkspaceLauncher(null, data, false, registry);

		assertTrue(fallbackCalled.get());
	}

	private static final class TestIDEApplication extends IDEApplication {
		private final AtomicBoolean fallbackCalled;

		TestIDEApplication(AtomicBoolean fallbackCalled) {
			this.fallbackCalled = fallbackCalled;
		}

		@Override
		void openClassicChooseWorkspaceDialog(Shell shell, ChooseWorkspaceData launchData, boolean force) {
			fallbackCalled.set(true);
		}
	}

	private static final class StubRegistry extends WorkspaceLauncherRegistry {
		private final Map<String, IWorkspaceLauncherDescriptor> descriptors = new HashMap<>();
		private final Map<String, IWorkspaceLauncher> launchers = new HashMap<>();

		void register(String id, boolean handlesStyling, IWorkspaceLauncher launcher) {
			descriptors.put(id, new IWorkspaceLauncherDescriptor() {
				@Override
				public String getId() {
					return id;
				}

				@Override
				public String getLabel() {
					return id;
				}

				@Override
				public String getDescription() {
					return "";
				}

				@Override
				public boolean handlesStyling() {
					return handlesStyling;
				}
			});
			launchers.put(id, launcher);
		}

		@Override
		public List<IWorkspaceLauncherDescriptor> getLaunchers() {
			return List.copyOf(descriptors.values());
		}

		@Override
		public Optional<IWorkspaceLauncherDescriptor> getLauncher(String id) {
			return Optional.ofNullable(descriptors.get(id));
		}

		@Override
		public IWorkspaceLauncher createLauncher(IWorkspaceLauncherDescriptor descriptor) throws CoreException {
			IWorkspaceLauncher launcher = launchers.get(descriptor.getId());
			if (launcher == null) {
				throw new CoreException(Status.error("Missing stub launcher: " + descriptor.getId()));
			}
			return launcher;
		}
	}
}
