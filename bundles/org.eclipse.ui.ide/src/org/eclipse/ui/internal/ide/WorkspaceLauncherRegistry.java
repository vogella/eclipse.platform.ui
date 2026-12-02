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
package org.eclipse.ui.internal.ide;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExtensionRegistry;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.Status;
import org.eclipse.ui.ide.IWorkspaceLauncher;
import org.eclipse.ui.ide.IWorkspaceLauncherDescriptor;
import org.eclipse.ui.ide.WorkspaceLaunchers;

/**
 * Registry reading {@code org.eclipse.ui.ide.workspaceLaunchers} contributions.
 */
public class WorkspaceLauncherRegistry {

	public static final String EXTENSION_POINT_ID = IDEWorkbenchPlugin.IDE_WORKBENCH + ".workspaceLaunchers"; //$NON-NLS-1$

	private static final String ELEM_LAUNCHER = "launcher"; //$NON-NLS-1$
	private static final String ATT_ID = "id"; //$NON-NLS-1$
	private static final String ATT_LABEL = "label"; //$NON-NLS-1$
	private static final String ATT_CLASS = "class"; //$NON-NLS-1$
	private static final String ATT_DESCRIPTION = "description"; //$NON-NLS-1$
	private static final String ATT_HANDLES_STYLING = "handlesStyling"; //$NON-NLS-1$

	private static final class ExtensionLauncherDescriptor implements IWorkspaceLauncherDescriptor {
		private final String id;
		private final String label;
		private final String description;
		private final boolean handlesStyling;
		private final IConfigurationElement element;

		ExtensionLauncherDescriptor(String id, String label, String description, boolean handlesStyling,
				IConfigurationElement element) {
			this.id = id;
			this.label = label;
			this.description = description != null ? description : ""; //$NON-NLS-1$
			this.handlesStyling = handlesStyling;
			this.element = element;
		}

		@Override
		public String getId() {
			return id;
		}

		@Override
		public String getLabel() {
			return label;
		}

		@Override
		public String getDescription() {
			return description;
		}

		@Override
		public boolean handlesStyling() {
			return handlesStyling;
		}

		IWorkspaceLauncher createExecutableExtension() throws CoreException {
			Object extension = element.createExecutableExtension(ATT_CLASS);
			if (extension instanceof IWorkspaceLauncher launcher) {
				return launcher;
			}
			throw new CoreException(Status.error(
					"Workspace launcher '" + id + "' does not implement " + IWorkspaceLauncher.class.getName())); //$NON-NLS-1$ //$NON-NLS-2$
		}
	}

	private final IExtensionRegistry extensionRegistry;

	public WorkspaceLauncherRegistry() {
		this(null);
	}

	WorkspaceLauncherRegistry(IExtensionRegistry extensionRegistry) {
		this.extensionRegistry = extensionRegistry;
	}

	private IExtensionRegistry getExtensionRegistry() {
		return extensionRegistry != null ? extensionRegistry : Platform.getExtensionRegistry();
	}

	/**
	 * Returns all registered workspace launchers, with the built-in default
	 * launcher placed first and remaining launchers sorted by label.
	 */
	public List<IWorkspaceLauncherDescriptor> getLaunchers() {
		IExtensionRegistry registry = getExtensionRegistry();
		if (registry == null) {
			return List.of();
		}
		IConfigurationElement[] elements = registry.getConfigurationElementsFor(EXTENSION_POINT_ID);
		Map<String, IWorkspaceLauncherDescriptor> byId = new LinkedHashMap<>();
		for (IConfigurationElement element : elements) {
			if (!ELEM_LAUNCHER.equals(element.getName())) {
				continue;
			}
			String id = element.getAttribute(ATT_ID);
			String label = element.getAttribute(ATT_LABEL);
			String className = element.getAttribute(ATT_CLASS);
			if (id == null || id.isBlank() || label == null || label.isBlank()
					|| className == null || className.isBlank()) {
				logWarning("Ignoring invalid workspace launcher contribution in bundle " //$NON-NLS-1$
						+ element.getContributor().getName());
				continue;
			}
			if (byId.containsKey(id)) {
				logWarning("Duplicate workspace launcher id '" + id + "' in bundle " //$NON-NLS-1$ //$NON-NLS-2$
						+ element.getContributor().getName() + "; ignoring duplicate."); //$NON-NLS-1$
				continue;
			}
			String description = element.getAttribute(ATT_DESCRIPTION);
			boolean handlesStyling = Boolean.parseBoolean(element.getAttribute(ATT_HANDLES_STYLING));
			byId.put(id, new ExtensionLauncherDescriptor(id, label, description, handlesStyling, element));
		}

		List<IWorkspaceLauncherDescriptor> result = new ArrayList<>(byId.values());
		result.sort(Comparator
				.<IWorkspaceLauncherDescriptor, Boolean>comparing(
						d -> !WorkspaceLaunchers.DEFAULT_LAUNCHER_ID.equals(d.getId()))
				.thenComparing(IWorkspaceLauncherDescriptor::getLabel, String.CASE_INSENSITIVE_ORDER)
				.thenComparing(IWorkspaceLauncherDescriptor::getId));
		return List.copyOf(result);
	}

	/**
	 * Returns the descriptor for the given launcher ID, if registered.
	 */
	public Optional<IWorkspaceLauncherDescriptor> getLauncher(String id) {
		if (id == null || id.isBlank()) {
			return Optional.empty();
		}
		for (IWorkspaceLauncherDescriptor descriptor : getLaunchers()) {
			if (id.equals(descriptor.getId())) {
				return Optional.of(descriptor);
			}
		}
		return Optional.empty();
	}

	/**
	 * Resolves the active workspace launcher descriptor according to
	 * {@link WorkspaceLaunchers#getActiveLauncherId()}, falling back to the default
	 * classic launcher if the configured ID is not registered.
	 */
	public Optional<IWorkspaceLauncherDescriptor> resolveActiveDescriptor() {
		String activeId = WorkspaceLaunchers.getActiveLauncherId();
		Optional<IWorkspaceLauncherDescriptor> active = getLauncher(activeId);
		if (active.isPresent()) {
			return active;
		}
		if (!WorkspaceLaunchers.DEFAULT_LAUNCHER_ID.equals(activeId)) {
			logWarning("Configured workspace launcher '" + activeId //$NON-NLS-1$
					+ "' was not found; falling back to default launcher."); //$NON-NLS-1$
		}
		return getLauncher(WorkspaceLaunchers.DEFAULT_LAUNCHER_ID);
	}

	/**
	 * Instantiates the {@link IWorkspaceLauncher} for the given descriptor.
	 */
	public IWorkspaceLauncher createLauncher(IWorkspaceLauncherDescriptor descriptor) throws CoreException {
		if (descriptor instanceof ExtensionLauncherDescriptor ext) {
			return ext.createExecutableExtension();
		}
		throw new CoreException(Status.error("Unsupported workspace launcher descriptor: " + descriptor)); //$NON-NLS-1$
	}

	private static void logWarning(String message) {
		IDEWorkbenchPlugin plugin = IDEWorkbenchPlugin.getDefault();
		if (plugin != null) {
			plugin.getLog().log(new Status(IStatus.WARNING, IDEWorkbenchPlugin.IDE_WORKBENCH, message));
		}
	}
}
