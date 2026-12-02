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
 * Stores the data behind the workspace selection dialog, including the
 * currently selected workspace, the list of recently used workspaces, and
 * startup prompt preferences.
 *
 * @since 3.25
 * @noimplement This interface is not intended to be implemented by clients.
 * @noextend This interface is not intended to be extended by clients.
 */
public interface IWorkspaceLaunchData {

	/**
	 * Returns the folder to be used as a default workspace if no other information
	 * exists. Does not return {@code null}.
	 *
	 * @return the initial default workspace path
	 */
	String getInitialDefault();

	/**
	 * Returns the currently selected workspace path, or {@code null} if nothing is
	 * selected.
	 *
	 * @return the selected workspace path, or {@code null}
	 */
	String getSelection();

	/**
	 * Records the selected workspace path. Does not persist the new value until
	 * {@link #writePersistedData()} is called.
	 *
	 * @param dir the selected workspace directory path, or {@code null} to clear
	 *            the selection
	 */
	void workspaceSelected(String dir);

	/**
	 * Returns whether the workspace selection dialog should be shown on startup.
	 *
	 * @return {@code true} if the dialog should be shown on startup, {@code false}
	 *         otherwise
	 */
	boolean getShowDialog();

	/**
	 * Toggles the value of the {@link #getShowDialog()} persistent setting.
	 */
	void toggleShowDialog();

	/**
	 * Sets whether the workspace selection dialog should be shown on startup.
	 *
	 * @param showDialog {@code true} to show the dialog on startup, {@code false}
	 *                   otherwise
	 */
	void setShowDialog(boolean showDialog);

	/**
	 * Returns whether the "Recent Workspaces" section should be shown.
	 *
	 * @return {@code true} if recent workspaces should be shown
	 */
	boolean isShowRecentWorkspaces();

	/**
	 * Sets whether the "Recent Workspaces" section should be shown.
	 *
	 * @param showRecentWorkspaces {@code true} to show recent workspaces
	 */
	void setShowRecentWorkspaces(boolean showRecentWorkspaces);

	/**
	 * Returns an array of recent workspace paths sorted with the most recently used
	 * at the start. Trailing elements may be {@code null}.
	 *
	 * @return the array of recent workspace paths
	 */
	String[] getRecentWorkspaces();

	/**
	 * Sets the list of recent workspace paths.
	 *
	 * @param workspaces the array of recent workspace paths, or {@code null} to
	 *                   clear
	 */
	void setRecentWorkspaces(String[] workspaces);

	/**
	 * Loads persisted workspace launch data from the configuration preference
	 * store.
	 *
	 * @return {@code true} if the values were successfully retrieved, {@code false}
	 *         otherwise
	 */
	boolean readPersistedData();

	/**
	 * Updates the persistent configuration preference store with the current values
	 * and selection.
	 */
	void writePersistedData();
}
