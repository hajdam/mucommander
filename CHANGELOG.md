# AmberCommander Changelog

## Unreleased

### Fixed

- **Dialog focus and placement.** Keep file conflict and error prompts in front of their parent window, including after drops from Finder. Center status bar confirmations such as Empty Trash over the main window.

## 0.4.0

### Added

- **Drag files into folders.** Drop files onto a folder in either pane, including the source pane, in the file list and **Thumbnails view**. A thin outline marks the target folder while the source selection stays in place. Within AmberCommander, dragging moves files on the same volume and copies them between volumes by default. **Preferences → Misc** can keep copying as the default for all volumes.

- **Quick View syntax highlighting.** Text previews use the same language detection and syntax colors as **View (F3)**. Markdown opens in **Rendered** mode by default. Select **Source** to see the Markdown markup with syntax highlighting.

- **Mouse history navigation.** Use the mouse Back and Forward buttons to navigate the folder history of the pane under the pointer in the file list and **Thumbnails view**. [muCommander PR #1538](https://github.com/mucommander/mucommander/pull/1538)

- **Window Appearance on macOS.** Choose **Light**, **Dark**, or **Same as System** for native window decorations in **Preferences → Appearance**. **Apply** and **OK** update open windows immediately. [muCommander PR #1457](https://github.com/mucommander/mucommander/pull/1457)

- **JVM status indicator.** Choose **Open System Settings…** from the JVM context menu on macOS, Windows, and Linux. The tooltip also shows used and available system RAM with percentages, plus total capacity.

- **Clock clipboard actions.** Choose **Copy Date** for the local date in YYYY-MM-DD format or **Copy Timestamp** for a filename-friendly timestamp such as 2026-12-09_10-50-19.

### Changed

- **File operation dialogs.** Progress windows share a width that scales with **UI Scale** and fit their height to the controls shown. Pause, Resume, and Skip appear on the left, while Stop and Hide stay on the right.

- **Status bar tooltips.** The clock shows the day and week numbers and their totals for the year. JVM and Disk use consistent labels for memory and space usage.

- **Interface icons.** Refined several icons in AmberFlat and AmberColor and corrected how disabled color icons are drawn so overlapping parts stay clear.

### Fixed

- **File operations on Windows and Linux.** Restore access to the Windows Recycle Bin and the GNOME Trash. Fix drag and drop in the file list and Thumbnails view on Linux.

- **File operation progress.** Copy, Move, and Delete start without waiting for the progress window to open. Quick operations avoid flashing a window when automatic closing is enabled. The window shows **Finalizing…** while work is still pending and closes on the UI thread after completion. Moving items to the Trash flushes the batch as soon as the last item is queued.

- **FlatLaf startup.** Initialize the file panels in sequence to avoid an intermittent failure while installing keyboard actions.

- **File panel focus.** Click empty space in the file list or Thumbnails view to activate that panel and keep its current selection.

- **Calculator readability.** Keep decimal, hexadecimal, and binary results readable in light and dark themes, and give the selected input base a pressed appearance using the theme’s selection colors.

- **Notification popups.** Keep notification and context-menu backgrounds opaque so file names behind a menu remain hidden when Swing reuses a popup window. Close timed notifications on the Swing event thread to avoid freezes when opening a menu. [muCommander PR #1541](https://github.com/mucommander/mucommander/pull/1541)

- **Preferences startup delay.** Open Preferences immediately after launch without waiting for the deferred Look & Feel list to load.

- **Scaled file operation dialogs.** Copy, Move, Progress, and Properties size to their content at the current **UI Scale** and fit within the monitor’s usable area. [muCommander PR #1539](https://github.com/mucommander/mucommander/pull/1539)

### Build and CI

- **Nightly Build on macOS.** Build DMGs for Apple Silicon and Intel without Developer ID signing or notarization.

- **Linux desktop integration.** Package the Linux desktop adapters as an explicit Java module with a declared service provider. [muCommander PR #1540](https://github.com/mucommander/mucommander/pull/1540)

## 0.3.0

### Added

- **Saved Filters.** Save, edit, and reuse named filename filters from the **Filter Files…** bar. **Images**, **Text & Markdown**, and **PDF Documents** are available when no saved filter list exists. Edit or remove them like any other saved filter. Saved filters are available in both panes after restart and apply only to the pane where you select them, in both the file list and **Thumbnails view**. [muCommander Discussions #926](https://github.com/mucommander/mucommander/discussions/926)

- **Bookmark shortcuts.** Assign or clear a shortcut in **Bookmarks → Edit Bookmarks…**. The editor flags conflicts with other bookmarks and application actions. Saved shortcuts appear in the **Bookmarks** menu and open the location in the active pane.

- **Filter Files.** Use **View → Filter Files…** to narrow the file list or **Thumbnails view** by partial names or comma-separated wildcard patterns. Press **Option+Command+F** on macOS or **Ctrl+Alt+F** on Windows and Linux to open the filter in the active pane. Each pane keeps its own filter as you navigate folders. Folders remain visible, and files hidden by the filter are unmarked.

- **Folder tab reordering.** Drag a tab within its panel to change the order. A translucent preview follows the pointer, the original tab is dimmed, and an amber marker shows where the tab will land. Each panel restores its tab order after restart.

### Changed

- **Local folder scans.** **Calc folder sizes** and **Properties** share a native filesystem scan. **Properties** reuses file metadata from the walk to calculate totals and **Size Breakdown**. Both count regular-file sizes without including bytes from nested symbolic links or special files.

- **Text Viewer and Editor.** Syntax highlighting follows **AmberLight** and **AmberDark**, including comments, strings, markup and PHP embedded in HTML. Line numbers in **AmberDark** use a lighter dark-gray gutter with light text. Open text windows update when the theme changes.

- **FlatLaf.** Updated the look and feel library from 2.6 to 3.8.

### Documentation

- **User Guide.** Expanded the guide and added a clickable table of contents. The offline guide in **Help → User Guide** supports links to sections and renders the keyboard shortcuts table.
- **Installation and project website.** Clarified which packages bundle Java 21 and how the Linux TGZ launcher finds a separate runtime. Updated the website description and canonical URL.

### Fixed

- **Quick Lists.** Lists fit the visible space in the panel. Selecting a location or pressing Esc returns keyboard focus to the file list.

- **File panes.** The active folder tab shows its file list or thumbnails when restoring a multi-tab session or switching tabs.

### Build and CI

- **TestNG.** Gradle now runs previously skipped TestNG suites in several modules.

## 0.2.1

### Removed

- Removed the inherited GitHub Sponsors link from the bundled credits and removed unused donation icons and translations.

## 0.2.0

### Added

- **UI Scale.** Set any whole percentage from 90% to 200% in **Preferences → Appearance**, or use the arrows in 5-point steps. **Apply** and **OK** resize text and controls immediately. The default is 100%, and icon sizes are set separately.
- **First-run icon style.** Choose **AmberFlat** or **AmberColor** alongside your theme and look and feel.
- **Status bar shortcuts.** Click **JVM**, **Disk**, or the clock to open the system monitor, disk manager, or date and time settings. Their context menus offer **Open System Monitor…**, **Manage Disks…**, **Open Trash**, **Empty Trash…**, and **Open Date & Time Settings…** as appropriate. Emptying the Trash requires confirmation. On Linux, clicking **Disk** opens its menu if neither GNOME Disks nor KDE Partition Manager is available. The clock tooltip shows the time, date, and time zone. The controls use matching AmberFlat and AmberColor icons.
- **Eject Disk.** Right-click **Disk** to list mounted external volumes and safely remove the selected device on macOS, Windows, and Linux desktops with UDisks2 and `busctl`. When several volumes share a device, AmberCommander lists them and asks for confirmation before ejecting it.
- **Background progress.** **Hide** adds a blue status-bar meter for each hidden file operation. New meters appear to the left of earlier ones. Click a meter to reopen its window, or use **Background tasks (N)** when the meters run out of room.

### Changed

- **Default appearance.** Fresh installations use **AmberLight** and **AmberFlat**, with the **Mac OS X** look and feel on macOS. The status bar clock shows the time without a date in 12-hour format by default.
- **Theme selectors.** **Appearance** and the first-run dialog put **AmberLight**, **AmberDark**, and **CommanderClassic** first. Built-in theme names are displayed without spaces, and **Native** is shown as **NativeMu**. Saved theme selections are preserved.
- **Icon sizes.** Choose 16, 20, 24, 28, 32, or 36 logical px. Defaults are 24 px for the toolbar and 20 px for the command bar and file icons. Existing sizes, including 48 px, are preserved.
- **Narrow windows.** The toolbar reduces spacing and moves commands that do not fit into the three-dot **More toolbar commands** menu. The command bar shortens **Terminal**, **New Folder**, **Refresh**, and **Close** while keeping their shortcuts visible and their full labels in tooltips.
- **Bookmark menus.** Saved bookmarks have a bookmark icon in the **Bookmarks** menu and the drive selector next to each file pane’s path bar.
- **Bug reports.** The **AmberCommander version** field in **Report a Bug…** includes the build’s short Git commit SHA when available.
- **Project links and offline help.** **Help**, **About**, and the README link to the main website at ambercommander.eu and its independent GitHub Pages mirror. They also link directly to the source repository. **Help → User Guide** opens the bundled guide in its own window, available offline. Bug reporting and update checks use the AmberCommander GitHub repository. The Help menu uses matching icons in AmberFlat and AmberColor.

### Fixed

- **Check for Updates.** Falls back to the public GitHub Releases page if the GitHub API is unavailable or rate-limited. If both checks fail, **Open Releases** lets you check manually.
- **Desktop integration on Linux.** Reveal local items in compatible file managers, and show the external terminal command only when it is supported in the current folder.
- **Drag-and-drop transfers.** Copying or moving files dropped from another application, such as Finder or the desktop, starts immediately without waiting for the progress window to gain focus.
- **File operation progress.** Hidden jobs report overall progress, including files inside folders and archives. Recursive **Delete**, **Change Permissions**, and **Change Date** account for nested entries, and **Combine Files** tracks bytes transferred within each part. Hidden transfers for remote custom commands reopen their progress window when selected.
- **Progress windows.** Taller progress bars keep percentages readable against the track and fill in light and dark themes.
- **Startup.** Fixed an intermittent exception when refreshing AmberColor icons as the main window opens.
- **Amber Dark on macOS.** Removed light rectangular artifacts around rounded buttons and other dialog controls in the **Mac OS X** look and feel.

### Build and CI

- **Release workflow.** Accepts version tags such as `v0.2.0` and checks that the tag matches the Gradle version. Apple Silicon packages use the `xcode-27` runner.
- **Project website.** The GitHub Pages workflow publishes changes to the site under `docs/`.
- **ZIP password tests.** Fixed intermittent CI failures in wrong-password tests by using deterministic encrypted ZIP fixtures.

## 0.1.0

The first AmberCommander release for macOS, Windows, and Linux. It builds on muCommander, brings back selected trolCommander features, and introduces its own interface, settings, and release versioning.

### New in AmberCommander

- **Scalable SVG icons.** Choose **AmberFlat** for theme-aware pictograms or **AmberColor** for multicolor illustrations in **Preferences → Appearance**. Both sets cover the interface and file types and scale for Retina and HiDPI displays.
- **AmberCommander identity.** New application artwork and launcher icons, separate settings directories, and a startup screen with the project logo, version, maintainer Michal Draminski, and startup status. **About AmberCommander** opens from the application menu or with **F1** and includes **System**, **README**, **Changelog**, and **Licence**. **System** includes build, Java, OS, locale, and library details with project links.
- **Three themes.** Amber Dark and Amber Light use amber selection bars and contrast-aware marked-file colors. Commander Classic uses blue panels, cyan selection, and yellow marked files. Each theme has its own terminal palette.
- **Look & Feel and dialog refinements.** Amber Dark and Amber Light retain their palettes when switching Look & Feel. Tabs, file panels, and dialog controls have clearer contrast across Look & Feel options. Changing themes preserves the file table’s grid setting.
- **Thumbnails view.** Each pane can show a vertically scrolling grid of adjustable tiles for local files. Image thumbnails support `.jpg`, `.jpeg`, `.png`, `.gif`, `.bmp`, `.wbmp`, `.tif`, `.tiff`, `.psd`, `.psb`, `.webp`, `.wbp`, and `.svg`. On macOS, they also support `.heic` and `.heif`. PDF thumbnails (`.pdf`) show the first page. Items without a readable preview use file icons. Arrow keys move between adjacent tiles, shortened labels preserve extensions where possible, and tooltips show full names. Each pane remembers its view and tile size after restart. Selection, marks, and file actions work in the grid.
- **Folder Properties and permissions.** A single cancellable scan computes the folder’s contents count, total size, and **Size Breakdown** of its largest entries. **Properties** shows the owner and POSIX mode where supported, or the owner, read-only attribute, and expandable access control list on supported Windows filesystems. [muCommander enhancement #1523](https://github.com/mucommander/mucommander/issues/1523) · [PR #1524](https://github.com/mucommander/mucommander/pull/1524)
- **Status bar.** The optional **Disk** meter shows used space and capacity, with used and free space in the tooltip. The optional clock offers **Time** or **Date and Time**, supports 12-hour and 24-hour formats, and hides in narrow windows.
- **Menus and terminal controls.** The new **Tools** menu groups Terminal, Calculator, folder size calculation, and file comparisons. The command bar adds **Terminal**, with optional **F2** alongside **F12**. Each window remembers the terminal’s visibility and height. [muCommander issue #1333](https://github.com/mucommander/mucommander/issues/1333) · [PR #1520](https://github.com/mucommander/mucommander/pull/1520)
- **Filename Sorting.** **Preferences → Folders** shows the active system locale in **System Default**, for example **System Default (en-PL)**, and preserves any saved language choice.
- **Help and updates.** The Help menu points to AmberCommander's project home, English User Guide, and issue tracker. Bug reports include application, OS, and Java versions and offer a field for reviewed logs. The inherited donation and sponsor links are removed. A manual update check explains when the fork has no published releases.

### Adapted from trolCommander

- **Calc folder sizes.** Calculate the sizes of all folders listed in the active pane, including rows outside the viewport, and see the results in the **Size** column. The shortcut is configurable. AmberCommander adds optional theme-aware coloring relative to the largest result, with green below 25%, yellow from 25%, orange from 50%, red from 75%, and dark blue for a confirmed 0 B. The scan queue reuses completed results, avoids duplicate work, and excludes cancelled or unreadable results from the scale. [muCommander PR #1534](https://github.com/mucommander/mucommander/pull/1534)
- **Quick View.** Preview the selected file in the opposite pane. Text is detected by content and includes formats such as `.txt`, `.log`, `.csv`, `.json`, `.xml`, `.yaml`, and `.yml`. Markdown (`.md`, `.markdown`) shows formatted headings, lists, links, and code in the active theme. Image previews support `.jpg`, `.jpeg`, `.png`, `.gif`, `.bmp`, `.wbmp`, `.tif`, `.tiff`, `.psd`, `.psb`, `.webp`, `.wbp`, and `.svg`. On macOS, Quick View also previews `.heic` and `.heif`. PDFs (`.pdf`) include page navigation, a page counter, zoom, and **Fit to Width**. Closing Quick View restores the pane and its tabs.
- **Calculator.** Evaluate decimal, hexadecimal, and binary expressions, including bitwise operators and shifts. Integer results are displayed in all three bases and can be copied individually.
- **JVM memory meter.** An optional meter in the status bar shows used and committed heap, with the heap limit in the tooltip.
- **Background copy progress.** Hiding the copy dialog shows a blue progress meter with the percentage in the status bar. Hover for the current file and total count, or click to reopen the copy dialog.
- **File comparison.** **Compare Files…** opens one file from each pane in a configurable external diff tool. **Compare Matching Files by Content** compares same-named files in the background and marks both files in each differing pair while preserving existing marks.
- **Symbolic link actions.** Create and edit relative or absolute links, or use **Go to Link Target** to open the target folder or highlight the target file. Editing a link preserves its target file. [muCommander enhancement #1480](https://github.com/mucommander/mucommander/issues/1480)

### Fixes for muCommander issues

- **Cancelled copies preserve local destinations.** Cancelling a copy removes the partial output and preserves any existing destination file, including when overwriting or resuming. [muCommander #71](https://github.com/mucommander/mucommander/issues/71)
- **RAR and 7z support in packaged builds.** Restored browsing and extraction. Encrypted RAR entries prompt for a password even when filenames are visible, and extraction failures report an error instead of returning empty files. [muCommander #888](https://github.com/mucommander/mucommander/issues/888)
- **Named pipes no longer block viewing or copying.** **View (F3)** explains that the file is a named pipe. Copying skips pipes and reports how many it skipped. [muCommander #1527](https://github.com/mucommander/mucommander/issues/1527)
- **SMB timeouts leave the file panes responsive.** Disk-space queries run in the background. Packaged builds can load both SMB clients. [muCommander #961](https://github.com/mucommander/mucommander/issues/961)
- **Copied macOS app bundles can be permanently deleted.** Copying symbolic links preserves the link paths without altering permissions or metadata on the targets, including framework directories containing code signatures. [muCommander #857](https://github.com/mucommander/mucommander/issues/857)
- **Nested ZIP archive support.** The reader uses the central directory for ZIP files stored inside other archives, including unencrypted ZIPs written with data descriptors. ZIP read errors and genuine password prompts are handled separately. [muCommander #1146](https://github.com/mucommander/mucommander/issues/1146)
- **Linux TGZ launcher.** Loads bundled Java modules and dependencies, including when the launcher is started through a symbolic link.

#### Related upstream reports checked on macOS

- **Bzip2 module loading.** Listing a folder containing a Bzip2 archive and decompressing it worked in the macOS arm64 package. The build already includes the upstream JPMS change. [muCommander #1528](https://github.com/mucommander/mucommander/issues/1528)
- **RAR folder browsing and moving.** The reported hangs and memory exhaustion did not reproduce when listing a folder with 5,000 RAR files or moving nested folders with RAR archives within and between APFS volumes. [muCommander #912](https://github.com/mucommander/mucommander/issues/912) · [#951](https://github.com/mucommander/mucommander/issues/951)
- **USB folder access.** An ordinary FAT32 USB drive opened successfully. The specific Time Machine case remains unverified. [muCommander #1369](https://github.com/mucommander/mucommander/issues/1369)

## Planned

- Cut and move files through the clipboard.
- Search file contents as hexadecimal bytes or with a selected text encoding.
- Add a user command menu, histories for viewed and edited files, and additional archive formats.
