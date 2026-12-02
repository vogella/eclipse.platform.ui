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

import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.ide.IWorkspaceLaunchData;
import org.eclipse.ui.ide.IWorkspaceLauncher;

/**
 * Built-in workspace launcher implementation backed by
 * {@link ChooseWorkspaceDialog}.
 */
public class ClassicWorkspaceLauncher implements IWorkspaceLauncher {

	@Override
	public Result prompt(Shell parentShell, IWorkspaceLaunchData launchData, boolean force) {
		ChooseWorkspaceDialog dialog = new ChooseWorkspaceDialog(parentShell, launchData, false, true) {
			@Override
			protected Shell getParentShell() {
				// Bug 429308: Make workspace selection dialog visible
				// in the task manager of the OS
				return null;
			}
		};
		dialog.prompt(force);
		if (dialog.isLauncherSwitchRequested()) {
			return Result.SWITCH_LAUNCHER;
		}
		return launchData.getSelection() != null ? Result.SELECTED : Result.CANCELED;
	}
}
