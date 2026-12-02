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

import org.eclipse.swt.widgets.Shell;

/**
 * Interface for contributing an alternative startup workspace launcher dialog
 * via the {@code org.eclipse.ui.ide.workspaceLaunchers} extension point.
 * <p>
 * Implementations are instantiated before the workbench starts and before an
 * instance location (workspace) has been set, so they must not depend on a
 * running {@link org.eclipse.ui.IWorkbench} or workspace resources.
 * </p>
 *
 * @since 3.25
 * @see WorkspaceLaunchers
 * @see IWorkspaceLaunchData
 */
public interface IWorkspaceLauncher {

	/**
	 * Outcome of prompting the user for a workspace.
	 *
	 * @since 3.25
	 */
	enum Result {
		/**
		 * A workspace was selected (or auto-selected when prompting was skipped). The
		 * chosen path is available via {@link IWorkspaceLaunchData#getSelection()}.
		 */
		SELECTED,

		/**
		 * The user cancelled workspace selection and the application should exit.
		 */
		CANCELED,

		/**
		 * The user switched the active workspace launcher preference (for example via
		 * {@link WorkspaceLaunchers#setActiveLauncherId(String)}) from inside the
		 * dialog. The application should re-resolve the active launcher and prompt
		 * again.
		 */
		SWITCH_LAUNCHER
	}

	/**
	 * Prompts the user to select a workspace (if needed) and updates
	 * {@code launchData} with the chosen workspace path.
	 * <p>
	 * When {@code force} is {@code false} and
	 * {@link IWorkspaceLaunchData#getShowDialog()} is {@code false}, implementations
	 * should skip showing UI, select the most recent workspace (or
	 * {@link IWorkspaceLaunchData#getInitialDefault()} if no history exists) via
	 * {@link IWorkspaceLaunchData#workspaceSelected(String)}, and return
	 * {@link Result#SELECTED}.
	 * </p>
	 *
	 * @param parentShell the parent shell for the dialog, may be {@code null}
	 * @param launchData  the launch data from past launches to read and update
	 * @param force       {@code true} if the dialog must be opened regardless of
	 *                    {@link IWorkspaceLaunchData#getShowDialog()}
	 * @return the outcome of the prompt, never {@code null}
	 */
	Result prompt(Shell parentShell, IWorkspaceLaunchData launchData, boolean force);
}
