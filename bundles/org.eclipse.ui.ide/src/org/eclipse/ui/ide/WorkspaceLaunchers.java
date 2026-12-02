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
package org.eclipse.ui.ide;

import java.util.List;
import java.util.Optional;

import org.eclipse.core.runtime.IProduct;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.ConfigurationScope;
import org.eclipse.core.runtime.preferences.DefaultScope;
import org.eclipse.ui.internal.ide.IDEWorkbenchPlugin;
import org.eclipse.ui.internal.ide.WorkspaceLauncherRegistry;
import org.osgi.service.prefs.BackingStoreException;
import org.osgi.service.prefs.Preferences;

/**
 * Utility class for discovering registered workspace launchers contributed via
 * the {@code org.eclipse.ui.ide.workspaceLaunchers} extension point and
 * querying or updating the active workspace launcher preference.
 *
 * @since 3.25
 * @see IWorkspaceLauncher
 * @see IWorkspaceLauncherDescriptor
 */
public final class WorkspaceLaunchers {

	/**
	 * Identifier of the built-in classic workspace launcher dialog.
	 */
	public static final String DEFAULT_LAUNCHER_ID = "org.eclipse.ui.ide.classicWorkspaceLauncher"; //$NON-NLS-1$

	/**
	 * System property key that overrides the configured workspace launcher ID at
	 * startup (for example {@code -Declipse.workspaceLauncher=<id>}).
	 */
	public static final String SYSTEM_PROPERTY = "eclipse.workspaceLauncher"; //$NON-NLS-1$

	/**
	 * Product property name (in {@code plugin.xml} / {@code .product}) that sets
	 * the default workspace launcher ID for a product.
	 */
	public static final String PRODUCT_PROPERTY = "workspaceLauncher"; //$NON-NLS-1$

	private static final WorkspaceLauncherRegistry REGISTRY = new WorkspaceLauncherRegistry();

	private WorkspaceLaunchers() {
		// utility class
	}

	/**
	 * Returns all registered workspace launcher descriptors.
	 *
	 * @return an unmodifiable list of registered launcher descriptors
	 */
	public static List<IWorkspaceLauncherDescriptor> getLaunchers() {
		return REGISTRY.getLaunchers();
	}

	/**
	 * Returns the descriptor for the workspace launcher with the given ID, if
	 * registered.
	 *
	 * @param id the launcher ID, may be {@code null}
	 * @return an {@link Optional} containing the descriptor if found
	 */
	public static Optional<IWorkspaceLauncherDescriptor> getLauncher(String id) {
		return REGISTRY.getLauncher(id);
	}

	/**
	 * Returns whether the active workspace launcher is currently overridden via the
	 * {@link #SYSTEM_PROPERTY} system property.
	 *
	 * @return {@code true} if the system property is set to a non-blank value
	 */
	public static boolean isOverriddenBySystemProperty() {
		String sysProp = System.getProperty(SYSTEM_PROPERTY);
		return sysProp != null && !sysProp.isBlank();
	}

	/**
	 * Returns the default workspace launcher ID for the current product, falling
	 * back to {@link #DEFAULT_LAUNCHER_ID}.
	 * <p>
	 * Resolution order:
	 * <ol>
	 * <li>Product property {@link #PRODUCT_PROPERTY}</li>
	 * <li>{@link DefaultScope} preference {@link IDE.Preferences#WORKSPACE_LAUNCHER}</li>
	 * <li>{@link #DEFAULT_LAUNCHER_ID}</li>
	 * </ol>
	 *
	 * @return the default workspace launcher ID, never {@code null}
	 */
	public static String getDefaultLauncherId() {
		IProduct product = Platform.getProduct();
		if (product != null) {
			String productProp = product.getProperty(PRODUCT_PROPERTY);
			if (productProp != null && !productProp.isBlank()) {
				return productProp.trim();
			}
		}
		Preferences defaultNode = DefaultScope.INSTANCE.getNode(IDEWorkbenchPlugin.IDE_WORKBENCH);
		String defaultPref = defaultNode.get(IDE.Preferences.WORKSPACE_LAUNCHER, null);
		if (defaultPref != null && !defaultPref.isBlank()) {
			return defaultPref.trim();
		}
		return DEFAULT_LAUNCHER_ID;
	}

	/**
	 * Returns the persisted workspace launcher ID from {@link ConfigurationScope},
	 * or {@link #getDefaultLauncherId()} if none is persisted.
	 * <p>
	 * Unlike {@link #getActiveLauncherId()}, this ignores any transient
	 * {@link #SYSTEM_PROPERTY} command-line override.
	 * </p>
	 *
	 * @return the configured workspace launcher ID, never {@code null}
	 */
	public static String getConfiguredLauncherId() {
		Preferences configNode = ConfigurationScope.INSTANCE.getNode(IDEWorkbenchPlugin.IDE_WORKBENCH);
		String configured = configNode.get(IDE.Preferences.WORKSPACE_LAUNCHER, null);
		if (configured != null && !configured.isBlank()) {
			return configured.trim();
		}
		return getDefaultLauncherId();
	}

	/**
	 * Returns the effective workspace launcher ID to use at startup.
	 * <p>
	 * Resolution order:
	 * <ol>
	 * <li>System property {@link #SYSTEM_PROPERTY}</li>
	 * <li>{@link ConfigurationScope} preference {@link IDE.Preferences#WORKSPACE_LAUNCHER}</li>
	 * <li>{@link #getDefaultLauncherId()}</li>
	 * </ol>
	 *
	 * @return the active workspace launcher ID, never {@code null}
	 */
	public static String getActiveLauncherId() {
		String sysProp = System.getProperty(SYSTEM_PROPERTY);
		if (sysProp != null && !sysProp.isBlank()) {
			return sysProp.trim();
		}
		return getConfiguredLauncherId();
	}

	/**
	 * Persists the active workspace launcher ID in {@link ConfigurationScope} so it
	 * is available before a workspace is selected on subsequent launches. Passing
	 * {@code null} or a blank string removes the persisted preference so the
	 * product/built-in default takes effect.
	 *
	 * @param launcherId the launcher ID to persist, or {@code null} to reset to
	 *                   default
	 */
	public static void setActiveLauncherId(String launcherId) {
		Preferences configNode = ConfigurationScope.INSTANCE.getNode(IDEWorkbenchPlugin.IDE_WORKBENCH);
		if (launcherId == null || launcherId.isBlank()) {
			configNode.remove(IDE.Preferences.WORKSPACE_LAUNCHER);
		} else {
			configNode.put(IDE.Preferences.WORKSPACE_LAUNCHER, launcherId.trim());
		}
		try {
			configNode.flush();
		} catch (BackingStoreException e) {
			IDEWorkbenchPlugin.log("Could not persist workspace launcher preference.", e); //$NON-NLS-1$
		}
	}
}
