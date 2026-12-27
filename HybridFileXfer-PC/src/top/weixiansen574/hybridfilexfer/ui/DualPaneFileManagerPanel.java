/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.ui;

import top.weixiansen574.hybridfilexfer.Strings;
import top.weixiansen574.hybridfilexfer.core.Utils;
import top.weixiansen574.hybridfilexfer.core.bean.Directory;
import top.weixiansen574.hybridfilexfer.core.bean.RemoteFile;
import top.weixiansen574.hybridfilexfer.core.callback.TransferFileCallback;
import top.weixiansen574.hybridfilexfer.jdkcore.JdkHFXClient;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import static top.weixiansen574.hybridfilexfer.ui.ModernWidgets.*;

public class DualPaneFileManagerPanel extends JPanel {
    private ThemePalette palette = ThemePalette.LIGHT;

    // Left: PC Pane
    private final ToonCardPanel pcCard = new ToonCardPanel(new BorderLayout(0, 8), 16, 4);
    private final JLabel pcTitle = new JLabel(Strings.get("gui_fm_pc_title"));
    private final ToonPillBadge pcSelBadge = new ToonPillBadge("0");
    private final ToonTextField pcPathField = new ToonTextField("/");
    private final ToonButton pcUpBtn = new ToonButton("↑", ToonButton.Style.CREAM, true, 0);
    private final ToonButton pcRefreshBtn = new ToonButton(Strings.get("gui_fm_refresh"), ToonButton.Style.BUTTER, true, 0);
    private final ToonButton pcMkdirBtn = new ToonButton(Strings.get("gui_fm_mkdir"), ToonButton.Style.CREAM, true, 0);
    private final ToonButton pcDelBtn = new ToonButton(Strings.get("gui_fm_delete"), ToonButton.Style.BERRY, true, 0);
    private final ToonButton pcOpenBtn = new ToonButton(Strings.get("gui_open_dir"), ToonButton.Style.MINT, true, 0);
    private final ToonButton pcRootQuickBtn = new ToonButton(Strings.get("gui_fm_pc_root"), ToonButton.Style.CREAM, true, 0);
    private final ToonButton pcDesktopQuickBtn = new ToonButton(Strings.get("gui_fm_pc_desktop"), ToonButton.Style.CREAM, true, 0);
    private final ToonButton pcDownloadsQuickBtn = new ToonButton(Strings.get("gui_fm_pc_downloads"), ToonButton.Style.CREAM, true, 0);
    private final FileTableModel pcTableModel = new FileTableModel();
    private final JTable pcTable = new JTable(pcTableModel);
    private JScrollPane pcScroll;
    private final ToonButton sendToPhoneBtn = new ToonButton(Strings.get("gui_fm_send_to_phone"), ToonButton.Style.SKY, true, 2);

    // Right: Phone Pane
    private final ToonCardPanel phoneCard = new ToonCardPanel(new BorderLayout(0, 8), 16, 4);
    private final JLabel phoneTitle = new JLabel(Strings.get("gui_fm_phone_title"));
    private final ToonPillBadge phoneSelBadge = new ToonPillBadge(Strings.get("gui_fm_disconnected_badge"));
    private final ToonTextField phonePathField = new ToonTextField("/storage/emulated/0/");
    private final ToonButton phoneUpBtn = new ToonButton("↑", ToonButton.Style.CREAM, true, 0);
    private final ToonButton phoneRefreshBtn = new ToonButton(Strings.get("gui_fm_refresh"), ToonButton.Style.BUTTER, true, 0);
    private final ToonButton phoneMkdirBtn = new ToonButton(Strings.get("gui_fm_mkdir"), ToonButton.Style.CREAM, true, 0);
    private final ToonButton phoneDelBtn = new ToonButton(Strings.get("gui_fm_delete"), ToonButton.Style.BERRY, true, 0);
    private final ToonButton phoneHomeQuickBtn = new ToonButton(Strings.get("gui_fm_phone_home"), ToonButton.Style.CREAM, true, 0);
    private final ToonButton phoneDlQuickBtn = new ToonButton("Download", ToonButton.Style.CREAM, true, 0);
    private final ToonButton phoneDcimQuickBtn = new ToonButton("DCIM", ToonButton.Style.CREAM, true, 0);
    private final ToonButton phonePicQuickBtn = new ToonButton("Pictures", ToonButton.Style.CREAM, true, 0);
    private final FileTableModel phoneTableModel = new FileTableModel();
    private final JTable phoneTable = new JTable(phoneTableModel);
    private JScrollPane phoneScroll;
    private final ToonButton downloadToPcBtn = new ToonButton(Strings.get("gui_fm_download_to_pc"), ToonButton.Style.MINT, true, 2);

    private Directory pcDir = new Directory("/", Directory.getCurrentFileSystem());
    private Directory phoneDir = new Directory("/storage/emulated/0/", Directory.FILE_SYSTEM_UNIX);
    private String phoneHomePath = "/storage/emulated/0/";

    private volatile JdkHFXClient client;
    private volatile boolean transferring = false;
    private TransferFileCallback transferCallback;
    private Consumer<String> logConsumer;
    private Consumer<String> pcDirChangeListener;

    public DualPaneFileManagerPanel() {
        setOpaque(false);
        setLayout(new GridLayout(1, 2, 14, 0));

        buildPcPane();
        buildPhonePane();

        add(pcCard);
        add(phoneCard);

        initListeners();
        updateActionButtons();
        loadPcDirectory(pcDir);
    }

    public void setInitialPcPath(String path) {
        if (path == null || path.trim().isEmpty()) {
            path = "/";
        }
        Directory dir = new Directory(path, Directory.getCurrentFileSystem());
        if (!"/".equals(dir.path) && !new File(dir.path).isDirectory()) {
            dir = new Directory("/", Directory.getCurrentFileSystem());
        }
        loadPcDirectory(dir);
    }

    public String getCurrentPcPath() {
        return pcDir.path;
    }

    public void refreshPcDirectory() {
        loadPcDirectory(pcDir);
    }

    public void setTransferCallback(TransferFileCallback transferCallback) {
        this.transferCallback = transferCallback;
    }

    public void setLogConsumer(Consumer<String> logConsumer) {
        this.logConsumer = logConsumer;
    }

    public void setPcDirChangeListener(Consumer<String> listener) {
        this.pcDirChangeListener = listener;
    }

    public void onClientConnected(JdkHFXClient client) {
        this.client = client;
        this.transferring = false;
        String home = client.getPhoneHomeDir();
        if (home != null && !home.isEmpty()) {
            this.phoneHomePath = home;
            this.phoneDir = new Directory(home, Directory.FILE_SYSTEM_UNIX);
        }
        phonePathField.setText(phoneDir.path);
        phoneSelBadge.setText("0");
        updateActionButtons();
        loadPhoneDirectoryAsync(phoneDir);
    }

    public void onClientDisconnected() {
        this.client = null;
        this.transferring = false;
        phoneTableModel.setFiles(Collections.emptyList());
        phoneSelBadge.setText(Strings.get("gui_fm_disconnected_badge"));
        updateActionButtons();
    }

    public void setExternalTransferActive(boolean active) {
        this.transferring = active;
        updateActionButtons();
        if (!active && client != null) {
            loadPcDirectory(pcDir);
            loadPhoneDirectoryAsync(phoneDir);
        }
    }

    private void buildPcPane() {
        pcCard.setBorder(new EmptyBorder(12, 14, 12, 14));

        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.setOpaque(false);
        pcTitle.setFont(ThemePalette.uiFont(Font.BOLD, 14.5f));
        head.add(pcTitle, BorderLayout.WEST);
        head.add(pcSelBadge, BorderLayout.EAST);

        JPanel quickBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        quickBar.setOpaque(false);
        for (ToonButton b : new ToonButton[]{pcRootQuickBtn, pcDesktopQuickBtn, pcDownloadsQuickBtn, pcOpenBtn}) {
            b.setFont(ThemePalette.uiFont(Font.BOLD, 11f));
            b.setMargin(new Insets(3, 8, 3, 8));
            quickBar.add(b);
        }

        JPanel navRow = new JPanel(new BorderLayout(5, 0));
        navRow.setOpaque(false);
        pcUpBtn.setMargin(new Insets(4, 9, 4, 9));
        navRow.add(pcUpBtn, BorderLayout.WEST);
        navRow.add(pcPathField, BorderLayout.CENTER);

        JPanel ops = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        ops.setOpaque(false);
        for (ToonButton b : new ToonButton[]{pcRefreshBtn, pcMkdirBtn, pcDelBtn}) {
            b.setFont(ThemePalette.uiFont(Font.BOLD, 11f));
            b.setMargin(new Insets(4, 8, 4, 8));
            ops.add(b);
        }
        navRow.add(ops, BorderLayout.EAST);

        JPanel topStack = new JPanel(new BorderLayout(0, 6));
        topStack.setOpaque(false);
        topStack.add(head, BorderLayout.NORTH);
        topStack.add(quickBar, BorderLayout.CENTER);
        topStack.add(navRow, BorderLayout.SOUTH);

        styleFileTable(pcTable);
        pcScroll = new JScrollPane(pcTable);

        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        foot.add(sendToPhoneBtn, BorderLayout.CENTER);

        pcCard.add(topStack, BorderLayout.NORTH);
        pcCard.add(pcScroll, BorderLayout.CENTER);
        pcCard.add(foot, BorderLayout.SOUTH);
    }

    private void buildPhonePane() {
        phoneCard.setBorder(new EmptyBorder(12, 14, 12, 14));

        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.setOpaque(false);
        phoneTitle.setFont(ThemePalette.uiFont(Font.BOLD, 14.5f));
        head.add(phoneTitle, BorderLayout.WEST);
        head.add(phoneSelBadge, BorderLayout.EAST);

        JPanel quickBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        quickBar.setOpaque(false);
        for (ToonButton b : new ToonButton[]{phoneHomeQuickBtn, phoneDlQuickBtn, phoneDcimQuickBtn, phonePicQuickBtn}) {
            b.setFont(ThemePalette.uiFont(Font.BOLD, 11f));
            b.setMargin(new Insets(3, 8, 3, 8));
            quickBar.add(b);
        }

        JPanel navRow = new JPanel(new BorderLayout(5, 0));
        navRow.setOpaque(false);
        phoneUpBtn.setMargin(new Insets(4, 9, 4, 9));
        navRow.add(phoneUpBtn, BorderLayout.WEST);
        navRow.add(phonePathField, BorderLayout.CENTER);

        JPanel ops = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        ops.setOpaque(false);
        for (ToonButton b : new ToonButton[]{phoneRefreshBtn, phoneMkdirBtn, phoneDelBtn}) {
            b.setFont(ThemePalette.uiFont(Font.BOLD, 11f));
            b.setMargin(new Insets(4, 8, 4, 8));
            ops.add(b);
        }
        navRow.add(ops, BorderLayout.EAST);

        JPanel topStack = new JPanel(new BorderLayout(0, 6));
        topStack.setOpaque(false);
        topStack.add(head, BorderLayout.NORTH);
        topStack.add(quickBar, BorderLayout.CENTER);
        topStack.add(navRow, BorderLayout.SOUTH);

        styleFileTable(phoneTable);
        phoneScroll = new JScrollPane(phoneTable);

        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        foot.add(downloadToPcBtn, BorderLayout.CENTER);

        phoneCard.add(topStack, BorderLayout.NORTH);
        phoneCard.add(phoneScroll, BorderLayout.CENTER);
        phoneCard.add(foot, BorderLayout.SOUTH);
    }

    private void styleFileTable(JTable table) {
        table.setRowHeight(28);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);

        if (table.getColumnCount() >= 3) {
            table.getColumnModel().getColumn(0).setPreferredWidth(210);
            table.getColumnModel().getColumn(1).setPreferredWidth(75);
            table.getColumnModel().getColumn(2).setPreferredWidth(115);
        }

        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(
                    JTable tbl, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(tbl, value, isSelected, hasFocus, row, column);
                lbl.setBorder(new EmptyBorder(0, 8, 0, 8));
                FileTableModel model = (FileTableModel) tbl.getModel();
                RemoteFile rf = model.getFileAt(row);

                if (isSelected) {
                    lbl.setBackground(palette.skyPastel);
                    lbl.setForeground(palette.pastelInk);
                } else {
                    lbl.setBackground(row % 2 == 0 ? palette.cardBg : palette.cardSoft);
                    lbl.setForeground(column == 0 ? palette.textPrimary : palette.textMuted);
                }

                if (column == 0) {
                    lbl.setFont(ThemePalette.uiFont(rf != null && rf.isDirectory() ? Font.BOLD : Font.PLAIN, 12f));
                    lbl.setHorizontalAlignment(SwingConstants.LEFT);
                    lbl.setIcon(new FileTypeIcon(rf != null && rf.isDirectory(), palette));
                    lbl.setIconTextGap(7);
                } else if (column == 1) {
                    lbl.setIcon(null);
                    lbl.setFont(ThemePalette.monoFont(Font.PLAIN, 11.5f));
                    lbl.setHorizontalAlignment(SwingConstants.RIGHT);
                } else {
                    lbl.setIcon(null);
                    lbl.setFont(ThemePalette.monoFont(Font.PLAIN, 11f));
                    lbl.setHorizontalAlignment(SwingConstants.RIGHT);
                }
                return lbl;
            }
        };

        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        }
    }

    private void initListeners() {
        // PC navigation
        pcUpBtn.addActionListener(e -> {
            Directory parent = pcDir.parent();
            if (parent != null) {
                loadPcDirectory(parent);
            }
        });
        pcRefreshBtn.addActionListener(e -> loadPcDirectory(pcDir));
        pcPathField.addActionListener(e -> {
            String p = pcPathField.getText().trim();
            if (!p.isEmpty()) {
                loadPcDirectory(new Directory(p, Directory.getCurrentFileSystem()));
            }
        });
        pcRootQuickBtn.addActionListener(e -> loadPcDirectory(new Directory("/", Directory.getCurrentFileSystem())));
        pcDesktopQuickBtn.addActionListener(e -> {
            File desktop = new File(System.getProperty("user.home"), "Desktop");
            if (desktop.isDirectory()) {
                loadPcDirectory(new Directory(desktop.getAbsolutePath(), Directory.getCurrentFileSystem()));
            }
        });
        pcDownloadsQuickBtn.addActionListener(e -> {
            File dl = new File(System.getProperty("user.home"), "Downloads");
            if (dl.isDirectory()) {
                loadPcDirectory(new Directory(dl.getAbsolutePath(), Directory.getCurrentFileSystem()));
            }
        });
        pcOpenBtn.addActionListener(e -> openCurrentPcFolder());
        pcMkdirBtn.addActionListener(e -> createPcDirectory());
        pcDelBtn.addActionListener(e -> deleteSelectedPcFiles());

        pcTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                pcSelBadge.setText(String.valueOf(pcTable.getSelectedRowCount()));
                updateActionButtons();
            }
        });
        pcTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = pcTable.rowAtPoint(e.getPoint());
                    RemoteFile rf = pcTableModel.getFileAt(row);
                    if (rf != null && rf.isDirectory()) {
                        loadPcDirectory(new Directory(rf.getPath(), Directory.getCurrentFileSystem()));
                    }
                }
            }
        });
        pcTable.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
                    Directory parent = pcDir.parent();
                    if (parent != null) {
                        loadPcDirectory(parent);
                    }
                }
            }
        });

        // Phone navigation
        phoneUpBtn.addActionListener(e -> {
            Directory parent = phoneDir.parent();
            if (parent != null) {
                loadPhoneDirectoryAsync(parent);
            }
        });
        phoneRefreshBtn.addActionListener(e -> loadPhoneDirectoryAsync(phoneDir));
        phonePathField.addActionListener(e -> {
            String p = phonePathField.getText().trim();
            if (!p.isEmpty()) {
                loadPhoneDirectoryAsync(new Directory(p, Directory.FILE_SYSTEM_UNIX));
            }
        });
        phoneHomeQuickBtn.addActionListener(e -> loadPhoneDirectoryAsync(new Directory(phoneHomePath, Directory.FILE_SYSTEM_UNIX)));
        phoneDlQuickBtn.addActionListener(e -> loadPhoneDirectoryAsync(new Directory(phoneHomePath, Directory.FILE_SYSTEM_UNIX).append("Download")));
        phoneDcimQuickBtn.addActionListener(e -> loadPhoneDirectoryAsync(new Directory(phoneHomePath, Directory.FILE_SYSTEM_UNIX).append("DCIM")));
        phonePicQuickBtn.addActionListener(e -> loadPhoneDirectoryAsync(new Directory(phoneHomePath, Directory.FILE_SYSTEM_UNIX).append("Pictures")));
        phoneMkdirBtn.addActionListener(e -> createPhoneDirectory());
        phoneDelBtn.addActionListener(e -> deleteSelectedPhoneFiles());

        phoneTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                if (client != null) {
                    phoneSelBadge.setText(String.valueOf(phoneTable.getSelectedRowCount()));
                }
                updateActionButtons();
            }
        });
        phoneTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && client != null) {
                    int row = phoneTable.rowAtPoint(e.getPoint());
                    RemoteFile rf = phoneTableModel.getFileAt(row);
                    if (rf != null && rf.isDirectory()) {
                        loadPhoneDirectoryAsync(new Directory(rf.getPath(), Directory.FILE_SYSTEM_UNIX));
                    }
                }
            }
        });
        phoneTable.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE && client != null) {
                    Directory parent = phoneDir.parent();
                    if (parent != null) {
                        loadPhoneDirectoryAsync(parent);
                    }
                }
            }
        });

        // Transfers
        sendToPhoneBtn.addActionListener(e -> sendSelectedPcFilesToPhone());
        downloadToPcBtn.addActionListener(e -> downloadSelectedPhoneFilesToPc());

        // Drag & drop files from OS onto Phone pane
        new DropTarget(phoneCard, new DropTargetAdapter() {
            @Override
            @SuppressWarnings("unchecked")
            public void drop(DropTargetDropEvent dtde) {
                if (client == null || transferring) {
                    dtde.rejectDrop();
                    return;
                }
                try {
                    dtde.acceptDrop(DnDConstants.ACTION_COPY);
                    Object data = dtde.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    if (data instanceof List) {
                        List<File> dropped = (List<File>) data;
                        if (!dropped.isEmpty()) {
                            sendDroppedFilesToPhone(dropped);
                        }
                    }
                } catch (Exception ex) {
                    log("Drop error: " + ex.getMessage());
                }
            }
        });
    }

    public void applyTheme(ThemePalette palette) {
        this.palette = palette;

        pcCard.applyTheme(palette);
        pcTitle.setForeground(palette.textPrimary);
        pcSelBadge.setColors(palette.skyPastel, palette.pastelInk, palette.ink);
        pcPathField.applyTheme(palette);

        phoneCard.applyTheme(palette);
        phoneTitle.setForeground(palette.textPrimary);
        phoneSelBadge.setColors(client != null ? palette.mintPastel : palette.butterPastel, palette.pastelInk, palette.ink);
        phonePathField.applyTheme(palette);

        for (ToonButton b : new ToonButton[]{
                pcUpBtn, pcRefreshBtn, pcMkdirBtn, pcDelBtn, pcOpenBtn,
                pcRootQuickBtn, pcDesktopQuickBtn, pcDownloadsQuickBtn, sendToPhoneBtn,
                phoneUpBtn, phoneRefreshBtn, phoneMkdirBtn, phoneDelBtn,
                phoneHomeQuickBtn, phoneDlQuickBtn, phoneDcimQuickBtn, phonePicQuickBtn, downloadToPcBtn
        }) {
            b.applyTheme(palette);
        }

        styleTableHeader(pcTable);
        styleTableHeader(phoneTable);
        pcTable.setBackground(palette.cardBg);
        pcTable.setGridColor(palette.border);
        phoneTable.setBackground(palette.cardBg);
        phoneTable.setGridColor(palette.border);

        pcScroll.getViewport().setBackground(palette.cardBg);
        phoneScroll.getViewport().setBackground(palette.cardBg);
        styleScrollPane(pcScroll, palette);
        styleScrollPane(phoneScroll, palette);

        pcTable.repaint();
        phoneTable.repaint();
    }

    private void styleTableHeader(JTable table) {
        JTableHeader header = table.getTableHeader();
        header.setBackground(palette.cardSoft);
        header.setForeground(palette.textPrimary);
        header.setFont(ThemePalette.uiFont(Font.BOLD, 11.5f));
        header.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, palette.border));
    }

    private void updateActionButtons() {
        boolean connected = (client != null);
        boolean pcAtDriveRoot = (Directory.getCurrentFileSystem() == Directory.FILE_SYSTEM_WINDOWS && "/".equals(pcDir.path));
        boolean canModifyPc = !pcAtDriveRoot && !transferring;

        pcMkdirBtn.setEnabled(canModifyPc);
        pcDelBtn.setEnabled(canModifyPc && pcTable.getSelectedRowCount() > 0);
        sendToPhoneBtn.setEnabled(connected && !transferring && !pcAtDriveRoot && pcTable.getSelectedRowCount() > 0);

        phoneUpBtn.setEnabled(connected);
        phoneRefreshBtn.setEnabled(connected);
        phonePathField.setEnabled(connected);
        phoneHomeQuickBtn.setEnabled(connected);
        phoneDlQuickBtn.setEnabled(connected);
        phoneDcimQuickBtn.setEnabled(connected);
        phonePicQuickBtn.setEnabled(connected);
        phoneMkdirBtn.setEnabled(connected && !transferring);
        phoneDelBtn.setEnabled(connected && !transferring && phoneTable.getSelectedRowCount() > 0);
        downloadToPcBtn.setEnabled(connected && !transferring && !pcAtDriveRoot && phoneTable.getSelectedRowCount() > 0);
    }

    private void loadPcDirectory(Directory target) {
        List<RemoteFile> list;
        if ("/".equals(target.path) && Directory.getCurrentFileSystem() == Directory.FILE_SYSTEM_WINDOWS) {
            File[] roots = File.listRoots();
            list = new ArrayList<>();
            if (roots != null) {
                for (File r : roots) {
                    list.add(new RemoteFile(r.getPath(), r.getPath(), r.lastModified(), 0L, true));
                }
            }
        } else {
            File f = new File(target.path);
            if (!f.isDirectory()) {
                log(Strings.get("gui_err_invalid_dir"));
                pcPathField.setText(pcDir.path);
                return;
            }
            list = Utils.listRemoteFiles(target.path);
            if (list == null) {
                list = Collections.emptyList();
            } else {
                Utils.sortFiles(list);
            }
        }
        this.pcDir = target;
        pcPathField.setText(target.path);
        pcTableModel.setFiles(list);
        pcSelBadge.setText("0");
        updateActionButtons();
        if (pcDirChangeListener != null) {
            pcDirChangeListener.accept(target.path);
        }
    }

    private void loadPhoneDirectoryAsync(Directory target) {
        JdkHFXClient c = this.client;
        if (c == null) {
            return;
        }
        new Thread(() -> {
            try {
                List<RemoteFile> files = c.listPhoneFiles(target.path);
                if (files == null) {
                    SwingUtilities.invokeLater(() -> {
                        log(Strings.get("gui_fm_phone_open_failed", target.path));
                        phonePathField.setText(phoneDir.path);
                    });
                    return;
                }
                Utils.sortFiles(files);
                SwingUtilities.invokeLater(() -> {
                    this.phoneDir = target;
                    phonePathField.setText(target.path);
                    phoneTableModel.setFiles(files);
                    phoneSelBadge.setText("0");
                    updateActionButtons();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> log("Phone list error: " + ex.getMessage()));
            }
        }, "PhoneList").start();
    }

    private void openCurrentPcFolder() {
        File target = ("/".equals(pcDir.path))
                ? new File(System.getProperty("user.home"))
                : new File(pcDir.path);
        if (!target.isDirectory()) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(target);
            }
        } catch (Exception ex) {
            log("Open folder error: " + ex.getMessage());
        }
    }

    private void createPcDirectory() {
        String name = JOptionPane.showInputDialog(this, Strings.get("gui_fm_mkdir_prompt"), Strings.get("gui_fm_mkdir"), JOptionPane.PLAIN_MESSAGE);
        if (name == null || name.trim().isEmpty()) {
            return;
        }
        File newDir = new File(pcDir.path, name.trim());
        if (newDir.mkdirs() || newDir.isDirectory()) {
            loadPcDirectory(pcDir);
        } else {
            JOptionPane.showMessageDialog(this, Strings.get("gui_fm_mkdir_failed"), Strings.get("gui_fm_mkdir"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void deleteSelectedPcFiles() {
        List<RemoteFile> selected = getSelectedFiles(pcTable, pcTableModel);
        if (selected.isEmpty()) {
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
                Strings.get("gui_fm_delete_confirm", selected.size()),
                Strings.get("gui_fm_delete"),
                JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        for (RemoteFile rf : selected) {
            deleteRecursively(new File(rf.getPath()));
        }
        loadPcDirectory(pcDir);
    }

    private void deleteRecursively(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    deleteRecursively(c);
                }
            }
        }
        f.delete();
    }

    private void createPhoneDirectory() {
        JdkHFXClient c = this.client;
        if (c == null) {
            return;
        }
        String name = JOptionPane.showInputDialog(this, Strings.get("gui_fm_mkdir_prompt"), Strings.get("gui_fm_mkdir"), JOptionPane.PLAIN_MESSAGE);
        if (name == null || name.trim().isEmpty()) {
            return;
        }
        String trimmed = name.trim();
        new Thread(() -> {
            try {
                boolean ok = c.createPhoneDir(phoneDir.path, trimmed);
                SwingUtilities.invokeLater(() -> {
                    if (ok) {
                        loadPhoneDirectoryAsync(phoneDir);
                    } else {
                        JOptionPane.showMessageDialog(this, Strings.get("gui_fm_mkdir_failed"), Strings.get("gui_fm_mkdir"), JOptionPane.ERROR_MESSAGE);
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> log("Phone mkdir error: " + ex.getMessage()));
            }
        }, "PhoneMkdir").start();
    }

    private void deleteSelectedPhoneFiles() {
        JdkHFXClient c = this.client;
        if (c == null) {
            return;
        }
        List<RemoteFile> selected = getSelectedFiles(phoneTable, phoneTableModel);
        if (selected.isEmpty()) {
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
                Strings.get("gui_fm_delete_confirm", selected.size()),
                Strings.get("gui_fm_delete"),
                JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        new Thread(() -> {
            try {
                for (RemoteFile rf : selected) {
                    c.deletePhoneFile(rf.getPath());
                }
                SwingUtilities.invokeLater(() -> loadPhoneDirectoryAsync(phoneDir));
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> log("Phone delete error: " + ex.getMessage()));
            }
        }, "PhoneDelete").start();
    }

    private void sendSelectedPcFilesToPhone() {
        List<RemoteFile> selected = getSelectedFiles(pcTable, pcTableModel);
        if (selected.isEmpty()) {
            return;
        }
        executePcToPhoneTransfer(selected, pcDir, phoneDir);
    }

    private void sendDroppedFilesToPhone(List<File> dropped) {
        File firstParent = dropped.get(0).getParentFile();
        Directory srcDir = firstParent != null
                ? new Directory(firstParent.getAbsolutePath(), Directory.getCurrentFileSystem())
                : pcDir;
        List<RemoteFile> files = new ArrayList<>(dropped.size());
        for (File f : dropped) {
            files.add(new RemoteFile(f));
        }
        executePcToPhoneTransfer(files, srcDir, phoneDir);
    }

    private void executePcToPhoneTransfer(List<RemoteFile> files, Directory localDir, Directory remoteDir) {
        JdkHFXClient c = this.client;
        if (c == null || transferring || transferCallback == null) {
            return;
        }
        transferring = true;
        updateActionButtons();
        log(Strings.get("gui_fm_sending_start", files.size(), remoteDir.path));
        transferCallback.onFileUploading("...", files.get(0).getPath(), 0, files.get(0).getSize());

        new Thread(() -> {
            try {
                c.sendFilesToPhone(files, localDir, remoteDir, transferCallback);
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> log("Send error: " + ex.getMessage()));
            } finally {
                SwingUtilities.invokeLater(() -> {
                    transferring = false;
                    updateActionButtons();
                    loadPhoneDirectoryAsync(phoneDir);
                });
            }
        }, "PcToPhoneTransfer").start();
    }

    private void downloadSelectedPhoneFilesToPc() {
        JdkHFXClient c = this.client;
        if (c == null || transferring || transferCallback == null) {
            return;
        }
        List<RemoteFile> selected = getSelectedFiles(phoneTable, phoneTableModel);
        if (selected.isEmpty()) {
            return;
        }
        transferring = true;
        updateActionButtons();
        log(Strings.get("gui_fm_downloading_start", selected.size(), pcDir.path));
        transferCallback.onFileDownloading("...", selected.get(0).getPath(), 0, selected.get(0).getSize());

        new Thread(() -> {
            try {
                c.downloadFilesFromPhone(selected, phoneDir, pcDir, transferCallback);
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> log("Download error: " + ex.getMessage()));
            } finally {
                SwingUtilities.invokeLater(() -> {
                    transferring = false;
                    updateActionButtons();
                    loadPcDirectory(pcDir);
                });
            }
        }, "PhoneToPcTransfer").start();
    }

    private List<RemoteFile> getSelectedFiles(JTable table, FileTableModel model) {
        int[] rows = table.getSelectedRows();
        List<RemoteFile> out = new ArrayList<>(rows.length);
        for (int r : rows) {
            RemoteFile rf = model.getFileAt(r);
            if (rf != null) {
                out.add(rf);
            }
        }
        return out;
    }

    private void log(String msg) {
        if (logConsumer != null) {
            logConsumer.accept(msg);
        }
    }

    private static class FileTableModel extends DefaultTableModel {
        private List<RemoteFile> files = new ArrayList<>();

        FileTableModel() {
            super(new Object[]{
                    Strings.get("gui_fm_col_name"),
                    Strings.get("gui_fm_col_size"),
                    Strings.get("gui_fm_col_time")
            }, 0);
        }

        void setFiles(List<RemoteFile> newFiles) {
            this.files = new ArrayList<>(newFiles);
            setRowCount(0);
            for (RemoteFile f : this.files) {
                String sizeStr = f.isDirectory() ? Strings.get("gui_fm_dir_tag") : Utils.formatFileSize(f.getSize());
                String timeStr = f.lastModified() > 0 ? Utils.formatDateTime(f.lastModified()) : "";
                addRow(new Object[]{f.getName(), sizeStr, timeStr});
            }
        }

        RemoteFile getFileAt(int row) {
            if (row >= 0 && row < files.size()) {
                return files.get(row);
            }
            return null;
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }

    private static class FileTypeIcon implements Icon {
        private final boolean dir;
        private final ThemePalette palette;

        FileTypeIcon(boolean dir, ThemePalette palette) {
            this.dir = dir;
            this.palette = palette;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            if (dir) {
                Path2D p = new Path2D.Float();
                p.moveTo(x + 1, y + 3);
                p.lineTo(x + 6, y + 3);
                p.lineTo(x + 8, y + 5);
                p.lineTo(x + 15, y + 5);
                p.lineTo(x + 15, y + 14);
                p.lineTo(x + 1, y + 14);
                p.closePath();
                g2.setColor(palette.butterStrong);
                g2.fill(p);
                g2.setColor(palette.ink);
                g2.setStroke(new BasicStroke(1.3f));
                g2.draw(p);
            } else {
                g2.setColor(palette.skyPastel);
                g2.fillRoundRect(x + 2, y + 1, 11, 14, 3, 3);
                g2.setColor(palette.ink);
                g2.setStroke(new BasicStroke(1.3f));
                g2.drawRoundRect(x + 2, y + 1, 11, 14, 3, 3);
            }
            g2.dispose();
        }

        @Override
        public int getIconWidth() { return 16; }

        @Override
        public int getIconHeight() { return 16; }
    }
}
