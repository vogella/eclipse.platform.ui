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

/**
 * Metadata describing a workspace launcher contributed via the
 * {@code org.eclipse.ui.ide.workspaceLaunchers} extension point.
 *
 * @since 3.25
 * @noimplement This interface is not intended to be implemented by clients.
 * @noextend This interface is not intended to be extended by clients.
 */
public interface IWorkspaceLauncherDescriptor {

	/**
	 * Returns the unique identifier of this workspace launcher.
	 *
	 * @return the launcher ID, never {@code null}
	 */
	String getId();

	/**
	 * Returns the human-readable label of this workspace launcher.
	 *
	 * @return the launcher label, never {@code null}
	 */
	String getLabel();

	/**
	 * Returns an optional short description of this workspace launcher.
	 *
	 * @return the description, or an empty string if none was provided
	 */
	String getDescription();

	/**
	 * Returns whether this workspace launcher handles its own early dark/light
	 * styling. When {@code true}, the IDE application will not apply its generic
	 * early dark styling filter to the launcher's shells.
	 *
	 * @return {@code true} if the launcher manages its own styling, {@code false}
	 *         otherwise
	 */
	boolean handlesStyling();
}
