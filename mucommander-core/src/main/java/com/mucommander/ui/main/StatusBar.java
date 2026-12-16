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

package com.mucommander.ui.main;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.WeekFields;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mucommander.commons.conf.ConfigurationEvent;
import com.mucommander.commons.conf.ConfigurationListener;
import com.mucommander.commons.file.AbstractFile;
import com.mucommander.commons.runtime.OsFamily;
import com.mucommander.conf.MuConfigurations;
import com.mucommander.conf.MuPreference;
import com.mucommander.conf.MuPreferences;
import com.mucommander.conf.StatusBarClockMode;
import com.mucommander.core.desktop.DesktopManager;
import com.mucommander.desktop.ActionType;
import com.mucommander.text.SizeFormat;
import com.mucommander.translator.Translator;
import com.mucommander.ui.action.ActionManager;
import com.mucommander.ui.dnd.ClipboardSupport;
import com.mucommander.ui.icon.IconManager;
import com.mucommander.ui.event.ActivePanelListener;
import com.mucommander.ui.event.LocationEvent;
import com.mucommander.ui.event.LocationListener;
import com.mucommander.ui.event.TableSelectionListener;
import com.mucommander.ui.icon.SpinningDial;
import com.mucommander.ui.main.table.FileTable;
import com.mucommander.ui.main.table.FileTableModel;
import com.mucommander.ui.theme.ColorChangedEvent;
import com.mucommander.ui.theme.FontChangedEvent;
import com.mucommander.ui.theme.Theme;
import com.mucommander.ui.theme.ThemeListener;
import com.mucommander.ui.theme.ThemeManager;
import com.mucommander.ui.theme.UiScale;


/**
 * StatusBar is the component that sits at the bottom of each MainFrame, between the folder panels and command bar.
 * There is one and only one StatusBar per MainFrame, created by the associated MainFrame. It can be hidden, 
 * but the instance will always remain, until the MainFrame is disposed. 
 *
 * <p>StatusBar is used to display info about the total/selected number of files in the current folder and current volume's
 * free/total space. When a folder is being changed, a waiting message is displayed. When quick search is being used,
 * the current quick search string is displayed.
 *
 * <p>StatusBar receives LocationListener events when the folder has or is being changed, and automatically updates
 * selected files and volume info, and display the waiting message when the folder is changing. Quick search info
 * is set by FileTable.QuickSearch.
 *
 * <p>When StatusBar is visible, a Thread runs in the background to periodically update free/total space volume info.
 * This thread stops when the StatusBar is hidden.
 *
 * @author Maxence Bernard
 */
public class StatusBar extends JPanel {
	private static final Logger LOGGER = LoggerFactory.getLogger(StatusBar.class);
	
    private MainFrame mainFrame;

    /** Label that displays info about current selected file(s) */
    private JLabel selectedFilesLabel;

    /** Icon used while loading is in progress. */
    private SpinningDial dial;
	
    /** Label that displays info about current volume (free/total space) */
    private VolumeSpaceLabel volumeSpaceLabel;

    private final JPanel eastPanel;
    private final BackgroundTasksPanel backgroundTasks;
    private final JLabel clockLabel = new JLabel() {
        @Override
        public String getToolTipText(MouseEvent event) {
            return getClockTooltip();
        }
    };
    private final Timer clockTimer = new Timer(0, event -> updateClock());
    private StatusBarClockMode clockMode = StatusBarClockMode.getConfiguredMode();
    private volatile boolean showDiskUsage;
    private volatile boolean refreshDiskUsageRequested;
    private final ConfigurationListener statusPreferencesListener = event -> {
        switch (event.getVariable()) {
        case MuPreferences.STATUS_BAR_CLOCK:
        case MuPreferences.STATUS_BAR_CLOCK_24_HOUR:
            SwingUtilities.invokeLater(this::applyClockPreferences);
            break;
        case MuPreferences.SHOW_DISK_USAGE:
            SwingUtilities.invokeLater(this::applyDiskUsagePreference);
            break;
        default:
            break;
        }
    };

    private static final int WIDGET_GAP = UiScale.scale(8);
    private static final int SELECTION_RESERVED_WIDTH = UiScale.scale(240);
    private static final int MINUTE_MILLIS = 60_000;
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("uuuu-MM-dd_HH-mm-ss", Locale.ROOT);

    /** Thread which auto updates volume info */
    private Thread autoUpdateThread;

    /** Number of milliseconds between each volume info update by auto-update thread */
    private final static int AUTO_UPDATE_PERIOD = 60000;

    /** Icon that is displayed when folder is changing */
    public final static String WAITING_ICON = "waiting.png";

    /** SizeFormat's format used to display volume info in status bar */
    public final static int VOLUME_INFO_SIZE_FORMAT = SizeFormat.DIGITS_MEDIUM | SizeFormat.UNIT_SHORT | SizeFormat.INCLUDE_SPACE;

    /** Listens to configuration changes and updates static fields accordingly */
    public final static ConfigurationListener CONFIGURATION_ADAPTER;

    /** SizeFormat format used to create the selected file(s) size string */
    private static int selectedFileSizeFormat;

    /** Indicates whether the main frame that holds this status bar has been disposed */
    private boolean mainFrameDisposed;

    /** Indicates whether {@link #autoUpdateThread} has been notified */
    private boolean autoUpdateThreadNotified;

    /** Folder last checked by the disk usage worker. Comparing references requires no filesystem access. */
    private volatile AbstractFile checkedDiskUsageFolder;

    /** hold references to listeners that are stored with weak references to prevent them from being collected by the garbage collector */
    private LocationListener locationListener;
    private TableSelectionListener tableSelectionListener;
    private ActivePanelListener activePanelListener;
    private ThemeListener themeListener;

    static {
        // Initialize the size column format based on the configuration
        setSelectedFileSizeFormat(MuConfigurations.getPreferences().getVariable(MuPreference.DISPLAY_COMPACT_FILE_SIZE,
                                                  MuPreferences.DEFAULT_DISPLAY_COMPACT_FILE_SIZE));

        // Listens to configuration changes and updates static fields accordingly.
        // Note: a reference to the listener must be kept to prevent it from being garbage-collected.
        CONFIGURATION_ADAPTER = new ConfigurationListener() {
            public synchronized void configurationChanged(ConfigurationEvent event) {
                String var = event.getVariable();

                if (var.equals(MuPreferences.DISPLAY_COMPACT_FILE_SIZE))
                    setSelectedFileSizeFormat(event.getBooleanValue());
            }
        };
        MuConfigurations.addPreferencesListener(CONFIGURATION_ADAPTER);
    }


    /**
     * Sets the SizeFormat format used to create the selected file(s) size string.
     *
     * @param compactSize true to use a compact size format, false for full size in bytes
     */
    private static void setSelectedFileSizeFormat(boolean compactSize) {
        if(compactSize)
            selectedFileSizeFormat = SizeFormat.DIGITS_MEDIUM | SizeFormat.UNIT_SHORT | SizeFormat.ROUND_TO_KB;
        else
            selectedFileSizeFormat = SizeFormat.DIGITS_FULL | SizeFormat.UNIT_LONG;

        selectedFileSizeFormat |= SizeFormat.INCLUDE_SPACE;
    }


    /**
     * Creates a new StatusBar instance.
     */
    public StatusBar(MainFrame mainFrame) {
        // Create and add status bar
        setLayout(new BorderLayout());

        this.mainFrame = mainFrame;
		
        selectedFilesLabel = new JLabel("");
        dial               = new SpinningDial();
        add(selectedFilesLabel, BorderLayout.CENTER);

        eastPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, WIDGET_GAP, 0));
        eastPanel.setOpaque(false);

        backgroundTasks = new BackgroundTasksPanel(WIDGET_GAP, this::revalidate);
        eastPanel.add(backgroundTasks);

        JvmHeapIndicator heapIndicator = new JvmHeapIndicator();
        makeClickable(heapIndicator, "memory.svg", "status_bar.open_system_monitor",
                () -> openSystemMonitor(heapIndicator), () -> showMemoryMenu(heapIndicator));
        eastPanel.add(heapIndicator);

        volumeSpaceLabel = new VolumeSpaceLabel();
        makeClickable(volumeSpaceLabel, "disk.svg", "status_bar.disk_actions",
                this::openDiskManager, this::showDiskMenu);
        applyDiskUsagePreference();
        eastPanel.add(volumeSpaceLabel);

        clockLabel.setBorder(BorderFactory.createEmptyBorder(0, UiScale.scale(3), MeterLabel.TEXT_BOTTOM_INSET, UiScale.scale(3)));
        makeClickable(clockLabel, "clock.svg", "status_bar.date_and_time", this::openDateAndTimeSettings,
                this::showClockMenu);
        clockLabel.setToolTipText(Translator.get("status_bar.date_and_time"));
        clockLabel.setVisible(false);
        eastPanel.add(clockLabel);
        clockTimer.setRepeats(false);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0)
                updateClock();
        });
        MuConfigurations.addPreferencesListener(statusPreferencesListener);

        add(eastPanel, BorderLayout.EAST);

        // Show/hide this status bar based on user preferences
        // Note: setVisible has to be called even with true for the auto-update thread to be initialized
        setVisible(MuConfigurations.getPreferences().getVariable(MuPreference.STATUS_BAR_VISIBLE, MuPreferences.DEFAULT_STATUS_BAR_VISIBLE));
        
        // Catch location events to update status bar info when folder is changed
        locationListener = new LocationListener() {
            @Override
            public void locationChanged(LocationEvent e) {
                dial.setAnimated(false);
                updateStatusInfo();
            }
            @Override
            public void locationChanging(LocationEvent e) {
                // Show a message in the status bar saying that folder is being changed
                setStatusInfo(Translator.get("status_bar.connecting_to_folder"), dial, true);
                dial.setAnimated(true);
            }
            @Override
            public void locationCancelled(LocationEvent e) {
                dial.setAnimated(false);
                updateStatusInfo();
            }
            @Override
            public void locationFailed(LocationEvent e) {
                dial.setAnimated(false);
                updateStatusInfo();
            }
        };

        FolderPanel leftPanel = mainFrame.getLeftPanel();
        leftPanel.getLocationManager().addLocationListener(locationListener);

        FolderPanel rightPanel = mainFrame.getRightPanel();
        rightPanel.getLocationManager().addLocationListener(locationListener);

        // Catch table selection change events to update the selected files info when the selected files have changed on
        // one of the file tables
        tableSelectionListener = new TableSelectionListener() {
            @Override
            public void selectedFileChanged(FileTable source) {
                // No need to update if the originating FileTable is not the currently active one
                if(source==mainFrame.getActiveTable() && mainFrame.isForegroundActive())
                    updateSelectedFilesInfo();
            }
            @Override
            public void markedFilesChanged(FileTable source) {
                // No need to update if the originating FileTable is not the currently active one
                if(source==mainFrame.getActiveTable() && mainFrame.isForegroundActive())
                    updateSelectedFilesInfo();
            }
        };
        leftPanel.getFileTable().addTableSelectionListener(tableSelectionListener);
        rightPanel.getFileTable().addTableSelectionListener(tableSelectionListener);

        // Catch active panel change events to update status bar info when current table has changed
        activePanelListener = folderPanel -> updateStatusInfo();
        mainFrame.addActivePanelListener(activePanelListener);

        // Catch main frame close events to make sure autoUpdateThread is finished
        mainFrame.getJFrame().addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                mainFrameDisposed = true;
                triggerVolumeInfoUpdate();
            }
        });

        // Catch window gained focus events to update the volume info when current windows has changed
        mainFrame.getJFrame().addWindowFocusListener(new WindowAdapter() {
            @Override
            public void windowGainedFocus(WindowEvent e) {
                triggerVolumeInfoUpdate();
            }
        });
		
        // Catch mouse events to pop up a menu on right-click
        MouseAdapter mouseAdapter = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                // Discard mouse events while in 'no events mode'
                if (mainFrame.getNoEventsMode())
                    return;

                // Right clicking on the toolbar brings up a popup menu that allows the user to hide this status bar
                if (DesktopManager.isRightMouseButton(e)) {
                    //      if (e.isPopupTrigger()) {   // Doesn't work under Mac OS X (CTRL+click doesn't return true)
                    JPopupMenu popupMenu = new JPopupMenu();
                    popupMenu.add(ActionManager.getActionInstance(ActionType.ToggleStatusBar, mainFrame));
                    popupMenu.show(StatusBar.this, e.getX(), e.getY());
                    popupMenu.setVisible(true);
                }
            };
        };
        selectedFilesLabel.addMouseListener(mouseAdapter);
        addMouseListener(mouseAdapter);
		
        // Catch component events to be notified when this component is made visible
        // and update status info
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                // Invoked when the component has been made visible (apparently not called when just created)
                // Status bar needs to be updated since it is not updated when not visible
                updateStatusInfo();
            };
        });

        JComponent[] statusComponents = {selectedFilesLabel, heapIndicator, volumeSpaceLabel, clockLabel};
        for (JComponent component : statusComponents) {
            component.setFont(ThemeManager.getCurrentFont(Theme.STATUS_BAR_FONT));
        }
        applyStatusColors(statusComponents);
        themeListener = new ThemeListener() {
            @Override
            public void fontChanged(FontChangedEvent event) {
                if (event.getFontId() == Theme.STATUS_BAR_FONT) {
                    for (JComponent component : statusComponents) {
                        component.setFont(event.getFont());
                    }
                    applyStatusColors(statusComponents);
                }
            }

            @Override
            public void colorChanged(ColorChangedEvent event) {
                switch (event.getColorId()) {
                    case Theme.STATUS_BAR_FOREGROUND_COLOR:
                    case Theme.STATUS_BAR_BACKGROUND_COLOR:
                        applyStatusColors(statusComponents);
                        break;
                    case Theme.STATUS_BAR_BORDER_COLOR:
                    case Theme.STATUS_BAR_OK_COLOR:
                    case Theme.STATUS_BAR_WARNING_COLOR:
                    case Theme.STATUS_BAR_HIGH_USAGE_COLOR:
                    case Theme.STATUS_BAR_CRITICAL_COLOR:
                        repaint();
                        break;
                    default:
                        break;
                }
            }
        };
        ThemeManager.addCurrentThemeListener(themeListener);
    }

    private void makeClickable(JLabel label, String icon, String nameKey, Runnable action, Runnable contextMenu) {
        label.setIcon(IconManager.getSvgIcon(IconManager.STATUS_BAR_ICON_SET, icon, 16));
        label.setHorizontalTextPosition(SwingConstants.TRAILING);
        label.setIconTextGap(5);
        label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        label.setFocusable(true);
        label.getAccessibleContext().setAccessibleName(Translator.get(nameKey));
        var activate = statusBarAction(action);
        label.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "activate");
        label.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "activate");
        label.getActionMap().put("activate", activate);
        var showContextMenu = contextMenu == null ? null : statusBarAction(contextMenu);
        if (showContextMenu != null) {
            label.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_CONTEXT_MENU, 0), "showContextMenu");
            label.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_F10, InputEvent.SHIFT_DOWN_MASK), "showContextMenu");
            label.getActionMap().put("showContextMenu", showContextMenu);
        }
        label.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (showContextMenu != null && DesktopManager.isRightMouseButton(event))
                    showContextMenu.actionPerformed(null);
                else if (DesktopManager.isLeftMouseButton(event))
                    activate.actionPerformed(null);
            }
        });
    }

    private AbstractAction statusBarAction(Runnable action) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!mainFrame.getNoEventsMode())
                    action.run();
            }
        };
    }

    private void showMemoryMenu(JvmHeapIndicator indicator) {
        var popup = new JPopupMenu();
        popup.getAccessibleContext().setAccessibleName(Translator.get("status_bar.jvm_details"));
        var monitor = new JMenuItem(Translator.get("status_bar.open_system_monitor_menu"), indicator.getIcon());
        monitor.addActionListener(statusBarAction(() -> openSystemMonitor(indicator)));
        popup.add(monitor);

        var settings = new JMenuItem(Translator.get("status_bar.open_system_settings"),
                IconManager.getSvgIcon(IconManager.ACTION_ICON_SET, "OpenSystemSettings.svg", 16));
        settings.addActionListener(statusBarAction(this::openSystemSettings));
        popup.add(settings);
        popup.show(indicator, indicator.getWidth() - popup.getPreferredSize().width, -popup.getPreferredSize().height);
    }

    private void openSystemMonitor(JvmHeapIndicator indicator) {
        CompletableFuture.supplyAsync(SystemToolLauncher::openMonitor).thenAccept(opened -> {
            if (!opened) {
                SwingUtilities.invokeLater(() -> {
                    if (isShowing()) {
                        JOptionPane.showMessageDialog(mainFrame.getJFrame(), indicator.getToolTipText(),
                                Translator.get("status_bar.jvm_details"), JOptionPane.INFORMATION_MESSAGE);
                    }
                });
            }
        });
    }

    private void openSystemSettings() {
        CompletableFuture.supplyAsync(SystemToolLauncher::openSystemSettings).thenAccept(opened -> {
            if (!opened) {
                SwingUtilities.invokeLater(() -> {
                    if (isShowing()) {
                        JOptionPane.showMessageDialog(mainFrame.getJFrame(), Translator.get("status_bar.system_settings_unavailable"),
                                Translator.get("status_bar.jvm_details"), JOptionPane.WARNING_MESSAGE);
                    }
                });
            }
        });
    }

    private void openDiskManager() {
        CompletableFuture.supplyAsync(SystemToolLauncher::openDiskManager).thenAccept(opened -> {
            if (!opened) {
                SwingUtilities.invokeLater(() -> {
                    if (!volumeSpaceLabel.isShowing() || mainFrame.getNoEventsMode())
                        return;
                    if (OsFamily.LINUX.isCurrent()) {
                        showDiskMenu();
                    } else {
                        JOptionPane.showMessageDialog(mainFrame.getJFrame(), Translator.get("status_bar.disk_manager_unavailable"),
                                Translator.get("status_bar.disk_actions"), JOptionPane.WARNING_MESSAGE);
                    }
                });
            }
        });
    }

    private void showDiskMenu() {
        var popup = new JPopupMenu();
        popup.getAccessibleContext().setAccessibleName(Translator.get("status_bar.disk_actions"));
        var manageDisks = new JMenuItem(Translator.get("status_bar.manage_disks"), volumeSpaceLabel.getIcon());
        manageDisks.setEnabled(SystemToolLauncher.canOpenDiskManager());
        manageDisks.addActionListener(event -> openDiskManager());
        popup.add(manageDisks);
        if (ExternalVolumes.supported())
            popup.add(createEjectMenu());
        popup.addSeparator();

        var openTrashAction = ActionManager.getActionInstance(ActionType.OpenTrash, mainFrame);
        var openTrash = new JMenuItem(openTrashAction);
        openTrash.setText(Translator.get("OpenTrash.label"));
        openTrash.setEnabled(openTrashAction != null && openTrashAction.isEnabled());
        popup.add(openTrash);

        var trash = DesktopManager.getTrash();
        var emptyTrashAction = ActionManager.getActionInstance(ActionType.EmptyTrash, mainFrame);
        var emptyTrashIcon = IconManager.getSvgIcon(IconManager.ACTION_ICON_SET, "EmptyTrash.svg", 16);
        var emptyTrash = new JMenuItem(Translator.get("status_bar.empty_trash"), emptyTrashIcon);
        emptyTrash.setDisabledIcon(emptyTrashIcon);
        emptyTrash.setEnabled(emptyTrashAction != null && emptyTrashAction.isEnabled()
                && trash != null && trash.getItemCount() != 0);
        emptyTrash.addActionListener(event -> {
            int answer = JOptionPane.showConfirmDialog(mainFrame.getJFrame(), Translator.get("status_bar.confirm_empty_trash"),
                    Translator.get("EmptyTrash.label"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer == JOptionPane.OK_OPTION)
                emptyTrashAction.actionPerformed(event);
        });
        popup.add(emptyTrash);

        popup.show(volumeSpaceLabel, 0, -popup.getPreferredSize().height);
    }

    private JMenu createEjectMenu() {
        var menu = new JMenu(Translator.get("status_bar.eject"));
        menu.setIcon(IconManager.getSvgIcon(IconManager.STATUS_BAR_ICON_SET, "eject.svg", 16));
        var message = new JMenuItem(Translator.get("status_bar.eject_loading"));
        message.setEnabled(false);
        menu.add(message);
        CompletableFuture.supplyAsync(() -> {
            try {
                return ExternalVolumes.list();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CompletionException(e);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((volumes, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                LOGGER.debug("Could not list external volumes", error);
                message.setText(Translator.get("status_bar.eject_list_failed"));
            } else if (volumes.isEmpty()) {
                message.setText(Translator.get("status_bar.eject_no_volumes"));
            } else {
                menu.removeAll();
                for (var volume : volumes) {
                    var item = new JMenuItem();
                    item.putClientProperty("html.disable", Boolean.TRUE);
                    item.setText(volume.name);
                    item.setToolTipText(volume.mountPoint);
                    item.addActionListener(event -> ejectVolume(volume, volumes));
                    menu.add(item);
                }
            }
            if (menu.isPopupMenuVisible())
                menu.getPopupMenu().pack();
        }));
        return menu;
    }

    private void ejectVolume(ExternalVolumes.Volume volume, List<ExternalVolumes.Volume> volumes) {
        var diskVolumes = ExternalVolumes.onSameDisk(volume, volumes);
        if (diskVolumes.size() > 1) {
            String names = diskVolumes.stream().map(candidate -> candidate.name + " (" + candidate.mountPoint + ")")
                    .collect(Collectors.joining("\n"));
            int answer = JOptionPane.showConfirmDialog(mainFrame.getJFrame(),
                    Translator.get("status_bar.eject_shared_disk") + "\n" + names,
                    Translator.get("status_bar.eject"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (answer != JOptionPane.OK_OPTION)
                return;
        }

        CompletableFuture.runAsync(() -> {
            try {
                ExternalVolumes.eject(volume, diskVolumes);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CompletionException(e);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).exceptionally(error -> {
            LOGGER.debug("Could not eject external disk", error);
            SwingUtilities.invokeLater(() -> {
                if (isShowing()) {
                    JOptionPane.showMessageDialog(mainFrame.getJFrame(), Translator.get("status_bar.eject_failed", volume.name),
                            Translator.get("status_bar.eject"), JOptionPane.WARNING_MESSAGE);
                }
            });
            return null;
        });
    }

    private void showClockMenu() {
        var popup = new JPopupMenu();
        popup.getAccessibleContext().setAccessibleName(Translator.get("status_bar.date_and_time"));
        var settings = new JMenuItem(Translator.get("status_bar.open_date_and_time_settings"), clockLabel.getIcon());
        settings.addActionListener(event -> openDateAndTimeSettings());
        popup.add(settings);
        popup.addSeparator();

        var copyIcon = IconManager.getSvgIcon(IconManager.ACTION_ICON_SET, "CopyFilesToClipboard.svg", 16);
        var copyDate = new JMenuItem(Translator.get("status_bar.clock_copy_date"), copyIcon);
        copyDate.addActionListener(event -> ClipboardSupport.setClipboardContents(
                new StringSelection(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE))));
        popup.add(copyDate);

        var copyTimestamp = new JMenuItem(Translator.get("status_bar.clock_copy_timestamp"), copyIcon);
        copyTimestamp.addActionListener(event -> ClipboardSupport.setClipboardContents(
                new StringSelection(LocalDateTime.now().format(FILE_TIMESTAMP))));
        popup.add(copyTimestamp);

        var size = popup.getPreferredSize();
        popup.show(clockLabel, clockLabel.getWidth() - size.width, -size.height);
    }

    private void openDateAndTimeSettings() {
        CompletableFuture.supplyAsync(SystemToolLauncher::openDateAndTimeSettings).thenAccept(opened -> {
            if (!opened) {
                SwingUtilities.invokeLater(() -> {
                    if (isShowing()) {
                        JOptionPane.showMessageDialog(mainFrame.getJFrame(), Translator.get("status_bar.date_and_time_unavailable"),
                                Translator.get("status_bar.date_and_time"), JOptionPane.WARNING_MESSAGE);
                    }
                });
            }
        });
    }

    private String getClockTooltip() {
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        var now = ZonedDateTime.now();
        var timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM).withLocale(locale);
        var dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale);
        var zoneFormat = DateTimeFormatter.ofPattern("zzzz", locale);
        var date = now.toLocalDate();
        var weekOfYear = WeekFields.of(locale).weekOfWeekBasedYear();
        String details = String.join("\n",
                Translator.get("status_bar.clock_time", timeFormat.format(now)),
                Translator.get("status_bar.clock_date", dateFormat.format(now)),
                Translator.get("status_bar.clock_day_and_week", date.getDayOfYear(), date.lengthOfYear(),
                        date.get(weekOfYear), date.range(weekOfYear).getMaximum()),
                Translator.get("status_bar.clock_zone", zoneFormat.format(now), now.getZone().getId()));
        return "<html>" + details.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\n", "<br>") + "</html>";
    }

    @Override
    public void doLayout() {
        var insets = getInsets();
        int availableWidth = getWidth() - insets.left - insets.right;
        int fixedWidth = WIDGET_GAP;
        for (var widget : eastPanel.getComponents()) {
            if (widget.isVisible() && widget != backgroundTasks && widget != clockLabel)
                fixedWidth += widget.getPreferredSize().width + WIDGET_GAP;
        }
        int availableForTasks = availableWidth - fixedWidth - WIDGET_GAP;
        // Keep access to the tasks when there is too little space to reserve the usual selection width.
        int menuWidth = Math.min(availableForTasks, backgroundTasks.getOverflowButtonWidth());
        int selectionWidth = Math.min(SELECTION_RESERVED_WIDTH, selectedFilesLabel.getPreferredSize().width);
        backgroundTasks.fitToWidth(Math.max(menuWidth, availableForTasks - selectionWidth));

        int eastWidthWithoutClock = fixedWidth;
        if (backgroundTasks.isVisible())
            eastWidthWithoutClock += backgroundTasks.getPreferredSize().width + WIDGET_GAP;
        clockLabel.setVisible(clockMode != StatusBarClockMode.OFF
                && availableWidth >= eastWidthWithoutClock + WIDGET_GAP + clockLabel.getPreferredSize().width
                + SELECTION_RESERVED_WIDTH);
        super.doLayout();
    }

    private void applyClockPreferences() {
        clockMode = StatusBarClockMode.getConfiguredMode();
        updateClock();
        revalidate();
    }

    private void applyDiskUsagePreference() {
        showDiskUsage = MuConfigurations.getPreferences().getVariable(
                MuPreference.SHOW_DISK_USAGE, MuPreferences.DEFAULT_SHOW_DISK_USAGE);
        refreshDiskUsageRequested = showDiskUsage;
        volumeSpaceLabel.setVisible(showDiskUsage || DesktopManager.getTrash() != null || SystemToolLauncher.canOpenDiskManager());
        volumeSpaceLabel.setVolumeSpace(-1, -1);
        if (showDiskUsage) {
            triggerVolumeInfoUpdate();
        } else {
            volumeSpaceLabel.setText("");
            volumeSpaceLabel.setToolTipText(Translator.get("status_bar.disk_actions"));
        }
    }

    private void updateClock() {
        if (!isShowing() || clockMode == StatusBarClockMode.OFF) {
            clockTimer.stop();
            return;
        }

        var locale = Locale.getDefault(Locale.Category.FORMAT);
        var now = ZonedDateTime.now();
        boolean use24Hour = MuConfigurations.getPreferences().getVariable(
                MuPreference.STATUS_BAR_CLOCK_24_HOUR, MuPreferences.DEFAULT_STATUS_BAR_CLOCK_24_HOUR);
        String text = DateTimeFormatter.ofPattern(use24Hour ? "HH:mm" : "h:mm a", locale).format(now);
        if (clockMode == StatusBarClockMode.DATE_AND_TIME) {
            text = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale).format(now) + " " + text;
        }
        clockLabel.setText(text);
        clockTimer.setInitialDelay(MINUTE_MILLIS - now.getSecond() * 1_000 - now.getNano() / 1_000_000);
        clockTimer.restart();
    }


    private void applyStatusColors(JComponent[] components) {
        // Use explicit Swing colors so a new look and feel keeps the theme's palette.
        Color background = new Color(ThemeManager.getCurrentColor(Theme.STATUS_BAR_BACKGROUND_COLOR).getRGB());
        Color foreground = new Color(ThemeManager.getCurrentColor(Theme.STATUS_BAR_FOREGROUND_COLOR).getRGB());
        setBackground(background);
        foreground = contrastingColor(foreground, background, 4.5);
        for (JComponent component : components) {
            component.setBackground(background);
            component.setForeground(foreground);
        }
        backgroundTasks.setMeterStyle(ThemeManager.getCurrentFont(Theme.STATUS_BAR_FONT), background, foreground);
        repaint();
    }

    private static Color contrastingColor(Color color, Color background, double minimum) {
        double base = luminance(background);
        if (contrast(luminance(color), base) >= minimum) {
            return color;
        }
        Color target = contrast(0, base) >= contrast(1, base) ? Color.BLACK : Color.WHITE;
        for (int step = 1; step < 10; step++) {
            Color adjusted = mix(color, target, step / 10.0);
            if (contrast(luminance(adjusted), base) >= minimum) {
                return adjusted;
            }
        }
        return target;
    }

    private static Color mix(Color from, Color to, double amount) {
        return new Color(
                (int) Math.round(from.getRed() + (to.getRed() - from.getRed()) * amount),
                (int) Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * amount),
                (int) Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * amount));
    }

    private static double contrast(double first, double second) {
        return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05);
    }

    private static double luminance(Color color) {
        return 0.2126 * linear(color.getRed()) + 0.7152 * linear(color.getGreen()) + 0.0722 * linear(color.getBlue());
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    /**
     * Updates info displayed on the status bar: currently selected files and volume info.
     */
    private void updateStatusInfo() {
        // No need to waste precious cycles if status bar is not visible
        if (!isVisible())
            return;

        updateSelectedFilesInfo();
        if (showDiskUsage && (refreshDiskUsageRequested || checkedDiskUsageFolder != getCurrentFolder())) {
            refreshDiskUsageRequested = true;
            triggerVolumeInfoUpdate();
        }
    }

    /**
     * Updates info about currently selected files ((nb of selected files, combined size), displayed on the left-side of this status bar.
     */
// Making this method synchronized creates a deadlock with FileTable
//    public synchronized void updateSelectedFilesInfo() {
    public void updateSelectedFilesInfo() {
        // No need to waste precious cycles if status bar is not visible
        if (!isVisible())
            return;

        FileTable currentFileTable = mainFrame.getActiveTable();

        // Currently select file, can be null
        AbstractFile selectedFile = currentFileTable.getSelectedFile(false, true);
        FileTableModel tableModel = currentFileTable.getFileTableModel();
        // Number of marked files, can be 0
        int nbMarkedFiles = tableModel.getNbMarkedFiles();
        // Combined size of marked files, 0 if no file has been marked
        long markedTotalSize = tableModel.getTotalMarkedSize();
        // number of files in folder
        int fileCount = tableModel.getFileCount();

        // Update files info based on marked files if there are some, or currently selected file otherwise
        int nbSelectedFiles;
        if(nbMarkedFiles==0 && selectedFile!=null)
            nbSelectedFiles = 1;
        else
            nbSelectedFiles = nbMarkedFiles;

        StringBuilder filesInfo = new StringBuilder();
        String tooltip = null;
		
        if (fileCount==0) {
            // Set status bar to a space character, not an empty string
            // otherwise it will disappear
            filesInfo.append(" ");
        } else {
            filesInfo.append(Translator.get("status_bar.selected_files", nbSelectedFiles, fileCount));
			
            if (nbMarkedFiles > 0)
                filesInfo.append(String.format(" - %s", SizeFormat.format(markedTotalSize, selectedFileSizeFormat)));
	
            if (selectedFile != null) {
                filesInfo.append(String.format(" - %s", selectedFile.getName()));
                tooltip = selectedFile.getName();
            }
        }		

        // Update label
        setStatusInfo(filesInfo.toString(), tooltip, null, false);
    }


    /**
     * Displays the specified text and icon on the left-side of the status bar, 
     * replacing any previous information.
     *
     * @param text the piece of text to display
     * @param icon the icon to display next to the text
     * @param iconBeforeText if true, icon will be placed on the left side of the text, if not on the right side
     */
    public void setStatusInfo(String text, Icon icon, boolean iconBeforeText) {
        setStatusInfo(text, null, icon, iconBeforeText);
    }

    private void setStatusInfo(String text, String tooltip, Icon icon, boolean iconBeforeText) {
        selectedFilesLabel.setText(text);
        selectedFilesLabel.setToolTipText(tooltip);

        if(icon==null) {
            // What we don't want here is the label's height to change depending on whether it has an icon or not.
            // This would result in having to revalidate the status bar and in turn the whole MainFrame.
            // A label's height is roughly the max of the text's font height and the icon (if any). So if there is no
            // icon for the label, we use a transparent image for padding in case the text's font height is smaller
            // than a 'standard' (16x16) icon. This ensures that the label's height remains constant.
            BufferedImage bi = new BufferedImage(1, 16, BufferedImage.TYPE_INT_ARGB);
            icon = new ImageIcon(bi);
        }
        selectedFilesLabel.setIcon(icon);

        selectedFilesLabel.setHorizontalTextPosition(iconBeforeText?JLabel.TRAILING:JLabel.LEADING);

    }

	
    /**
     * Displays the specified text on the left-side of the status bar, 
     * replacing any previous text and icon.
     *
     * @param infoMessage the piece of text to display
     */
    public void setStatusInfo(String infoMessage) {
        setStatusInfo(infoMessage, null, false);
    }
	

    /**
     * Starts a volume info auto-update thread, only if there isn't already one running.
     */    
    private synchronized void startAutoUpdate() {
        if (autoUpdateThread==null) {
            // Start volume info auto-update thread
            autoUpdateThread = new Thread(() -> {
                // Periodically updates volume info (free / total space).
                while (!mainFrameDisposed) { // Stop when MainFrame is disposed
                    // Update volume info if:
                    // - status bar is visible
                    // - MainFrame is active or disk usage was just enabled in Preferences
                    // Volume info update will potentially hit the LRU cache and not actually update volume info
                    if (showDiskUsage && isVisible() && (refreshDiskUsageRequested || mainFrame.isForegroundActive())) {
                        refreshDiskUsageRequested = false;
                        final AbstractFile currentFolder = getCurrentFolder();
                        checkedDiskUsageFolder = currentFolder;
                        updateVolumeSpace(currentFolder);
                    }

                    // Sleep for a while
                    if (!autoUpdateThreadNotified) {
                        synchronized(autoUpdateThread) {
                            if (!autoUpdateThreadNotified) {
                                try { autoUpdateThread.wait(AUTO_UPDATE_PERIOD); }
                                catch (InterruptedException e) {}
                            }
                        }
                    }
                    autoUpdateThreadNotified = false;
                }
            }, "DiskFreeUpdater");
            autoUpdateThread.setName("StatusBar autoUpdateThread");
            // Set the thread as a daemon thread
            autoUpdateThread.setDaemon(true);
            autoUpdateThread.start();
        }
    }

    
    /**
     * Overrides JComponent.setVisible(boolean) to start/stop volume info auto-update thread.
     */
    @Override
    public void setVisible(boolean visible) {
        super.setVisible(visible);
        if (visible) {
            // Start auto-update thread
            startAutoUpdate();
            // Update status bar info
            updateStatusInfo();
        }
    }
    
    
    private AbstractFile getCurrentFolder() {
        return mainFrame.getActivePanel().getCurrentFolder();
    }

    private void updateVolumeSpace(AbstractFile folder) {
        long freeSpace = -1;
        long totalSpace = -1;
        try {
            freeSpace = getFreeSpace(folder);
            totalSpace = getTotalSpace(folder);
        } catch (RuntimeException e) {
            // Some remote providers wrap connection failures in an unchecked exception.
            LOGGER.debug("Could not read disk usage", e);
        }

        final long volumeFree = freeSpace;
        final long volumeTotal = totalSpace;
        SwingUtilities.invokeLater(() -> {
            if (showDiskUsage && !mainFrameDisposed && folder == getCurrentFolder()) {
                volumeSpaceLabel.setVolumeSpace(volumeTotal, volumeFree);
            }
        });
    }

    private void triggerVolumeInfoUpdate() {
        if (!autoUpdateThreadNotified && autoUpdateThread != null) {
            synchronized(autoUpdateThread) {
                if (!autoUpdateThreadNotified) {
                    autoUpdateThreadNotified = true;
                    autoUpdateThread.notify();
                }
            }
        }
    }

    /**
     * @return Free space on current volume, -1 if this information is not available
     */
    private long getFreeSpace(AbstractFile currentFolder) {
        try { return currentFolder.getFreeSpace(); }
        catch(IOException e) { return -1; }
    }

    /**
     * @return Total space on current volume, -1 if this information is not available
     */
    private long getTotalSpace(AbstractFile currentFolder) {
        try { return currentFolder.getTotalSpace(); }
        catch(IOException e) { return -1; }
    }

    ///////////////////
    // Inner classes //
    ///////////////////

    /** A status label with a thin usage meter below the text. */
    static class MeterLabel extends JLabel {
        private static final int METER_HEIGHT = UiScale.scale(3);
        private static final int TEXT_BOTTOM_INSET = METER_HEIGHT + UiScale.scale(2);

        MeterLabel() {
            super("", CENTER);
            setBorder(BorderFactory.createEmptyBorder(0, UiScale.scale(3), TEXT_BOTTOM_INSET, UiScale.scale(3)));
        }

        final void paintMeter(Graphics g, double fraction, int colorId) {
            paintMeter(g, fraction, ThemeManager.getCurrentColor(colorId));
        }

        final void paintUsageMeter(Graphics g, double usedFraction) {
            int colorId;
            if (usedFraction >= 0.90)
                colorId = Theme.STATUS_BAR_CRITICAL_COLOR;
            else if (usedFraction >= 0.75)
                colorId = Theme.STATUS_BAR_HIGH_USAGE_COLOR;
            else if (usedFraction >= 0.60)
                colorId = Theme.STATUS_BAR_WARNING_COLOR;
            else
                colorId = Theme.STATUS_BAR_OK_COLOR;
            paintMeter(g, usedFraction, colorId);
        }

        final void paintMeter(Graphics g, double fraction, Color color) {
            var insets = getInsets();
            int width = Math.max(0, getWidth() - insets.left - insets.right);
            int y = getHeight() - METER_HEIGHT - 1;
            Color track = mix(getBackground(), ThemeManager.getCurrentColor(Theme.STATUS_BAR_BORDER_COLOR), 0.45);
            Color fill = contrastingColor(color, track, 3.0);
            g.setColor(track);
            g.fillRect(insets.left, y, width, METER_HEIGHT);
            g.setColor(fill);
            g.fillRect(insets.left, y, Math.min(width, Math.max(METER_HEIGHT, (int) Math.round(fraction * width))), METER_HEIGHT);
        }
    }

    /**
     * Displays used space relative to capacity for the current volume.
     */
    private static class VolumeSpaceLabel extends MeterLabel {
        private double usedFraction = -1;

        private void setVolumeSpace(long totalSpace, long freeSpace) {
            String volumeInfo = Translator.get("status_bar.disk");
            String details = null;
            usedFraction = -1;
            if (totalSpace > 0 && freeSpace >= 0) {
                freeSpace = Math.min(freeSpace, totalSpace);
                long usedSpace = totalSpace - freeSpace;
                usedFraction = (double) usedSpace / totalSpace;
                String used = SizeFormat.format(usedSpace, VOLUME_INFO_SIZE_FORMAT);
                String free = SizeFormat.format(freeSpace, VOLUME_INFO_SIZE_FORMAT);
                String total = SizeFormat.format(totalSpace, VOLUME_INFO_SIZE_FORMAT);
                volumeInfo = Translator.get("status_bar.disk_usage", used, total);
                details = Translator.get("status_bar.disk_usage_details", used, usedFraction, free,
                        (double) freeSpace / totalSpace, total);
            } else if (totalSpace >= 0) {
                String total = SizeFormat.format(totalSpace, VOLUME_INFO_SIZE_FORMAT);
                volumeInfo = Translator.get("status_bar.disk_capacity_only", total);
                details = Translator.get("status_bar.volume_capacity", total);
            } else if (freeSpace >= 0) {
                String free = SizeFormat.format(freeSpace, VOLUME_INFO_SIZE_FORMAT);
                volumeInfo = Translator.get("status_bar.disk_free_only", free);
                details = Translator.get("status_bar.volume_free", free);
            }
            setText(volumeInfo);
            setToolTipText(details);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (usedFraction >= 0)
                paintUsageMeter(g, usedFraction);
        }
    }
}
