/*
 * This file is part of muCommander, http://www.mucommander.com
 *
 * muCommander is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * muCommander is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.mucommander.ui.dnd;

import java.awt.Desktop;
import java.awt.Point;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.InputEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;

import com.mucommander.commons.file.AbstractFile;
import com.mucommander.commons.file.protocol.local.LocalFile;
import com.mucommander.commons.file.util.FileSet;
import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.conf.MuConfigurations;
import com.mucommander.conf.MuPreference;
import com.mucommander.conf.MuPreferences;
import com.mucommander.job.impl.CopyJob;
import com.mucommander.job.impl.CopyJob.TransferMode;
import com.mucommander.job.impl.MoveJob;
import com.mucommander.translator.Translator;
import com.mucommander.ui.dialog.file.FileCollisionDialog;
import com.mucommander.ui.dialog.file.ProgressDialog;
import com.mucommander.ui.main.FolderPanel;
import com.mucommander.ui.main.MainFrame;
import com.mucommander.ui.main.table.FileTable;

/**
 * A {@link TransferHandler} that accepts file drops onto a component associated with a {@link FolderPanel}.
 *
 * <p>Using {@code TransferHandler} instead of a raw {@link java.awt.dnd.DropTarget} /
 * {@link java.awt.dnd.DropTargetListener}, see:
 * https://github.com/mucommander/mucommander/pull/1459#issuecomment-4194206647
 * https://github.com/violetlib/vaqua/issues/53#issuecomment-4202707295
 * <p>
 * {@code TransferHandler} infrastructure installs its own {@link java.awt.dnd.DropTarget} on the component and
 * supports multiple concurrent listeners, so it survives L&amp;F switches without throwing
 * {@code IllegalArgumentException: listener mismatch}.</p>
 *
 * <p>There are two operating modes, selected at construction time:</p>
 * <ul>
 *   <li><b>Folder-change mode</b> ({@code changeFolderOnlyMode=true}): dropping a file/path navigates the
 *       associated {@link FolderPanel} to that location.</li>
 *   <li><b>Normal mode</b> ({@code changeFolderOnlyMode=false}): dropped files can also be copied or moved
 *       into the directory under the pointer or into the panel's current folder.</li>
 * </ul>
 */
public class FileDropTransferHandler extends TransferHandler {
    private static final boolean MAC = OsFamily.MAC_OS.isCurrent();

    private final FolderPanel folderPanel;
    private final boolean changeFolderOnlyMode;

    /**
     * The component's previous TransferHandler (if any), e.g. the LAF-installed one that implements
     * ordinary text cut/copy/paste for a text field. {@code setTransferHandler} replaces the handler
     * wholesale, and TransferHandler is also what keyboard-triggered clipboard operations (Ctrl+C/X/V)
     * delegate to - so without forwarding non-drop transfers here, installing this handler on a text
     * field would silently break its normal clipboard shortcuts.
     */
    private final TransferHandler fallbackHandler;

    /**
     * @param folderPanel          the panel to navigate / copy-move into
     * @param changeFolderOnlyMode if {@code true} only folder navigation is performed on drop;
     *                             if {@code false} copy/move is also possible
     */
    public FileDropTransferHandler(FolderPanel folderPanel, boolean changeFolderOnlyMode) {
        this(folderPanel, changeFolderOnlyMode, null);
    }

    /**
     * @param folderPanel          the panel to navigate / copy-move into
     * @param changeFolderOnlyMode if {@code true} only folder navigation is performed on drop;
     *                             if {@code false} copy/move is also possible
     * @param fallbackHandler      the component's previous TransferHandler, to which non-drop transfers
     *                             (keyboard cut/copy/paste) are forwarded; {@code null} if the component
     *                             has no clipboard behavior worth preserving (e.g. a plain button)
     */
    public FileDropTransferHandler(FolderPanel folderPanel, boolean changeFolderOnlyMode, TransferHandler fallbackHandler) {
        this.folderPanel = folderPanel;
        this.changeFolderOnlyMode = changeFolderOnlyMode;
        this.fallbackHandler = fallbackHandler;
    }

    @Override
    public boolean canImport(TransferSupport support) {
        if (!support.isDrop()) {
            // Not a drag-and-drop transfer, so this is a keyboard/menu-triggered clipboard paste -
            // defer to whatever the component normally does with pasted text.
            return fallbackHandler != null && fallbackHandler.canImport(support);
        }

        // Accept any of the three flavors we know how to handle
        if (!support.isDataFlavorSupported(TransferableFileSet.getFileSetDataFlavor())
                && !support.isDataFlavorSupported(DataFlavor.javaFileListFlavor)
                && !support.isDataFlavorSupported(DataFlavor.getTextPlainUnicodeFlavor())) {
            return false;
        }

        FileSet internalFiles = DnDContext.getDraggedFiles();
        if (changeFolderOnlyMode) {
            return internalFiles == null
                    || !folderPanel.getCurrentFolder().equalsCanonical(internalFiles.getBaseFolder());
        }

        FileTable table = folderPanel.getFileTable();
        AbstractFile hoveredFolder = getHoveredFolder(support, table);
        AbstractFile destination = hoveredFolder == null ? folderPanel.getCurrentFolder() : hoveredFolder;
        if (destination == null || (internalFiles != null
                && (destination.equalsCanonical(internalFiles.getBaseFolder()) || internalFiles.contains(destination)))) {
            return false;
        }

        int action = resolveDropAction(support, internalFiles, destination);
        if (action == NONE) {
            return false;
        }
        support.setDropAction(action);
        support.setShowDropLocation(action != LINK && hoveredFolder != null && support.getComponent() == table);
        return true;
    }

    @Override
    public boolean importData(TransferSupport support) {
        if (!canImport(support)) {
            return false;
        }
        if (!support.isDrop()) {
            return fallbackHandler != null && fallbackHandler.importData(support);
        }

        FileSet droppedFiles = DnDContext.getDraggedFiles();
        boolean externalDrop = droppedFiles == null;
        if (externalDrop) {
            droppedFiles = TransferableFileSet.getTransferFiles(support.getTransferable());
        }
        if (droppedFiles == null || droppedFiles.isEmpty()) {
            return false;
        }

        int dropAction = support.getDropAction();
        if (changeFolderOnlyMode || dropAction == LINK) {
            AbstractFile file = droppedFiles.elementAt(0);
            if (file.isDirectory()) {
                folderPanel.tryChangeCurrentFolder(file);
            } else {
                folderPanel.tryChangeCurrentFolder(file.getParent(), file, false);
            }
            folderPanel.getPanel().requestFocus();
            return true;
        }

        AbstractFile hoveredFolder = getHoveredFolder(support, folderPanel.getFileTable());
        AbstractFile destination = hoveredFolder == null ? folderPanel.getCurrentFolder() : hoveredFolder;
        for (AbstractFile sourceFile : droppedFiles) {
            if (destination.equalsCanonical(sourceFile.getParent()) || sourceFile.isParentOf(destination)) {
                return false;
            }
        }

        MainFrame mainFrame = folderPanel.getMainFrame();
        FileSet files = droppedFiles;
        // Let the native drop callback return before opening a modal progress dialog.
        SwingUtilities.invokeLater(() -> {
            // The drag source can still own the foreground when a conflict is detected immediately.
            if (MAC && externalDrop && Desktop.isDesktopSupported()) {
                Desktop desktop = Desktop.getDesktop();
                if (desktop.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
                    desktop.requestForeground(true);
                }
            }
            startTransfer(mainFrame, files, destination, dropAction);
        });
        return true;
    }

    private static AbstractFile getHoveredFolder(TransferSupport support, FileTable table) {
        Point point = SwingUtilities.convertPoint(support.getComponent(),
                support.getDropLocation().getDropPoint(), table);
        if (!table.getVisibleRect().contains(point)) {
            return null;
        }
        int row = table.rowAtPoint(point);
        AbstractFile file = table.getFileTableModel().getCachedFileAtRow(row);
        return file != null && file.isDirectory() ? file : null;
    }

    private static void startTransfer(MainFrame mainFrame, FileSet files, AbstractFile destination, int action) {
        if (action == MOVE) {
            var progress = new ProgressDialog(mainFrame, Translator.get("move_dialog.moving"));
            progress.start(new MoveJob(progress, mainFrame, files, destination,
                    null, FileCollisionDialog.FileCollisionAction.ASK, false));
        } else {
            var progress = new ProgressDialog(mainFrame, Translator.get("copy_dialog.copying"));
            progress.start(new CopyJob(progress, mainFrame, files, destination,
                    null, TransferMode.COPY, FileCollisionDialog.FileCollisionAction.ASK));
        }
    }

    @Override
    public int getSourceActions(JComponent c) {
        // Keyboard-triggered cut/copy (Ctrl+C/X) check this before calling exportToClipboard - forward
        // it so text selection can still be copied out of a component using this handler.
        return fallbackHandler != null ? fallbackHandler.getSourceActions(c) : super.getSourceActions(c);
    }

    @Override
    public void exportToClipboard(JComponent comp, Clipboard clip, int action) throws IllegalStateException {
        if (fallbackHandler != null) {
            fallbackHandler.exportToClipboard(comp, clip, action);
        } else {
            super.exportToClipboard(comp, clip, action);
        }
    }

    private static int resolveDropAction(TransferSupport support, FileSet internalFiles, AbstractFile destination) {
        int nativeAction = support.getUserDropAction();
        int sourceActions = support.getSourceDropActions();
        boolean alwaysCopy = MuConfigurations.getPreferences().getVariable(
                MuPreference.SET_DROP_ACTION_TO_COPY, MuPreferences.DEFAULT_SET_DROP_ACTION_TO_COPY);
        if (internalFiles == null) {
            return alwaysCopy && nativeAction == MOVE && (sourceActions & COPY) != 0 ? COPY : nativeAction;
        }

        int modifiers = DnDContext.getDragGestureModifiersEx();
        int copyModifier = MAC ? InputEvent.ALT_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
        int moveModifier = MAC ? InputEvent.META_DOWN_MASK : InputEvent.SHIFT_DOWN_MASK;
        int explicitModifiers = modifiers & (copyModifier | moveModifier);
        int action;
        if (explicitModifiers == copyModifier) {
            action = COPY;
        } else if (explicitModifiers == moveModifier) {
            action = MOVE;
        } else if (nativeAction == LINK) {
            return LINK;
        } else {
            action = !alwaysCopy && onSameLocalVolume(internalFiles.getBaseFolder(), destination) ? MOVE : COPY;
        }
        return (sourceActions & action) != 0 ? action : nativeAction;
    }

    private static boolean onSameLocalVolume(AbstractFile sourceFolder, AbstractFile destination) {
        if (sourceFolder == null || !sourceFolder.hasAncestor(LocalFile.class)
                || !destination.hasAncestor(LocalFile.class)) {
            return false;
        }
        try {
            return Files.getFileStore(Path.of(sourceFolder.getAbsolutePath()))
                    .equals(Files.getFileStore(Path.of(destination.getAbsolutePath())));
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            return false;
        }
    }
}
