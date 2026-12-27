/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.ui;

import top.weixiansen574.hybridfilexfer.Strings;
import top.weixiansen574.hybridfilexfer.adb.AdbHelper;
import top.weixiansen574.hybridfilexfer.config.AppConfig;
import top.weixiansen574.hybridfilexfer.core.HFXService;
import top.weixiansen574.hybridfilexfer.core.Utils;
import top.weixiansen574.hybridfilexfer.core.bean.TrafficInfo;
import top.weixiansen574.hybridfilexfer.core.callback.ClientCallBack;
import top.weixiansen574.hybridfilexfer.core.callback.ConnectServerCallback;
import top.weixiansen574.hybridfilexfer.core.callback.TransferFileCallback;
import top.weixiansen574.hybridfilexfer.jdkcore.JdkHFXClient;
import top.weixiansen574.hybridfilexfer.net.LanDiscovery;
import top.weixiansen574.hybridfilexfer.net.QrCodeGenerator;
import top.weixiansen574.hybridfilexfer.net.WebPortalServer;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.net.InetAddress;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static top.weixiansen574.hybridfilexfer.ui.ModernWidgets.*;

public class MainFrame extends JFrame {
    private static final int SERVER_PORT = 5740;
    private static final int ADB_CONNECT_MAX_RETRIES = 12;
    private static final int ADB_CONNECT_RETRY_DELAY_MS = 800;

    private enum StatusKind { IDLE, BUSY, WARN, CONNECTED, TRANSFERRING }

    private static class LogEntry {
        final String time;
        final String tag;
        final String cat;
        final String msg;

        LogEntry(String time, String tag, String cat, String msg) {
            this.time = time;
            this.tag = tag;
            this.cat = cat;
            this.msg = msg;
        }
    }

    private final AppConfig config = AppConfig.loadDefault();
    private ThemePalette palette = ThemePalette.of(config.isDarkMode());

    private JPanel rootPanel;
    private JPanel headerBar;
    private JPanel leftRail;
    private JPanel rightMain;

    private final MascotAvatar mascotAvatar = new MascotAvatar(46);
    private final JLabel titleLabel = new JLabel(Strings.get("gui_title"));
    private final ToonPillBadge cuteBadge = new ToonPillBadge(Strings.get("gui_badge_qcute"));
    private final JLabel subtitleLabel = new JLabel(Strings.get("gui_subtitle"));
    private final StatusPill statusPill = new StatusPill(Strings.get("gui_status_disconnected"));
    private final ToonPillBadge persistedBadge = new ToonPillBadge("");
    private final ToonButton themeToggleBtn = new ToonButton("", ToonButton.Style.LAVENDER, true, 2);

    // Left Rail: Connection Mode Card
    private ToonCardPanel modeCard;
    private final JLabel modeSectionTitle = new JLabel(Strings.get("gui_mode_section"));
    private final ToonPillBadge portBadge = new ToonPillBadge("PORT 5740");
    private final ToonSegmentedTabs modeTabs = new ToonSegmentedTabs(
            Strings.get("gui_mode_adb"), Strings.get("gui_mode_network"));
    private final CardLayout modeCardLayout = new CardLayout();
    private final JPanel modeCardPanel = new JPanel(modeCardLayout);

    // ADB controls
    private final JLabel adbDevicesHeader = new JLabel(Strings.get("gui_adb_devices_header", 0));
    private final ToonButton refreshDeviceBtn = new ToonButton(Strings.get("gui_adb_refresh"), ToonButton.Style.BUTTER, true, 2);
    private final JPanel adbDeviceListPanel = new JPanel();
    private JScrollPane adbDeviceScroll;
    private final List<AdbHelper.AdbDevice> adbDevices = new ArrayList<>();
    private String selectedAdbDeviceId = null;

    private final JLabel autoFlagsHeader = new JLabel(Strings.get("gui_adb_auto_flags"));
    private ToonCardPanel autoInstallCard;
    private final JLabel autoInstallTitle = new JLabel(Strings.get("gui_adb_auto_install"));
    private final JLabel autoInstallSub = new JLabel(Strings.get("gui_adb_auto_install_sub"));
    private final ToonToggleSwitch autoInstallToggle = new ToonToggleSwitch(true);
    private final ToonTextField apkPathField = new ToonTextField("");
    private final ToonButton browseApkBtn = new ToonButton(Strings.get("gui_apk_select"), ToonButton.Style.BUTTER, false, 2);

    private ToonCardPanel autoLaunchCard;
    private final JLabel autoLaunchTitle = new JLabel(Strings.get("gui_adb_auto_launch"));
    private final JLabel autoLaunchSub = new JLabel(Strings.get("gui_adb_auto_launch_sub"));
    private final ToonToggleSwitch autoLaunchToggle = new ToonToggleSwitch(true);

    // LAN controls
    private final JLabel lanIpLabel = new JLabel(Strings.get("gui_ip_label"));
    private final ToonTextField ipField = new ToonTextField("");
    private final ToonButton scanLanBtn = new ToonButton(Strings.get("gui_lan_scan"), ToonButton.Style.BUTTER, false, 2);
    private final JLabel lanListHeader = new JLabel(Strings.get("gui_lan_devices_header"));
    private final JPanel lanDeviceListPanel = new JPanel();
    private JScrollPane lanDeviceScroll;
    private final List<LanDiscovery.DiscoveredServer> lanServers = new ArrayList<>();

    // QR & Web Portal controls
    private ToonCardPanel qrCard;
    private final JLabel qrTitleLabel = new JLabel(Strings.get("gui_qr_title"));
    private final JComboBox<WebPortalServer.LocalNic> pcIpCombo = new JComboBox<>();
    private final ToonButton qrZoomBtn = new ToonButton(Strings.get("gui_qr_zoom"), ToonButton.Style.BUTTER, true, 0);
    private final JLabel qrImageLabel = new JLabel("", SwingConstants.CENTER);
    private final JLabel qrUrlLabel = new JLabel("", SwingConstants.CENTER);
    private WebPortalServer webPortalServer;
    private String currentQrUrl = "";

    // Connect / Disconnect buttons
    private final ToonButton connectBtn = new ToonButton(Strings.get("gui_connect"), ToonButton.Style.SKY, true, 2);
    private final ToonButton disconnectBtn = new ToonButton(Strings.get("gui_disconnect"), ToonButton.Style.BERRY, true, 2);

    // Right Workspace: Dual-Pane File Manager + Telemetry & Logs
    private final ToonSegmentedTabs workspaceTabs = new ToonSegmentedTabs(
            Strings.get("gui_ws_files"), Strings.get("gui_ws_telemetry"));
    private final CardLayout workspaceCardLayout = new CardLayout();
    private final JPanel workspaceCardPanel = new JPanel(workspaceCardLayout);
    private final ToonPillBadge liveSpeedPill = new ToonPillBadge(Strings.get("gui_live_strip", "0B/s"));

    private final DualPaneFileManagerPanel fileManagerPanel = new DualPaneFileManagerPanel();
    private final TelemetryPanel telemetryPanel = new TelemetryPanel();
    private ToonCardPanel logCard;
    private final JLabel logTitleLabel = new JLabel(Strings.get("gui_log_title"));
    private final ToonButton filterAllBtn = new ToonButton(Strings.get("gui_log_all"), ToonButton.Style.SKY, true, 0);
    private final ToonButton filterAdbBtn = new ToonButton(Strings.get("gui_log_adb"), ToonButton.Style.CREAM, true, 0);
    private final ToonButton filterXferBtn = new ToonButton(Strings.get("gui_log_xfer"), ToonButton.Style.CREAM, true, 0);
    private final ToonButton clearLogBtn = new ToonButton(Strings.get("gui_clear_log"), ToonButton.Style.BERRY, true, 2);
    private final JTextArea logArea = new JTextArea();
    private JScrollPane logScrollPane;

    private final List<LogEntry> logEntries = new ArrayList<>();
    private String activeLogFilter = "all";
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss");

    private StatusKind currentStatusKind = StatusKind.IDLE;
    private String currentStatusText = Strings.get("gui_status_disconnected");
    private int activeChannelCount = 0;

    private volatile boolean isRunning = false;
    private volatile boolean stopRequested = false;
    private volatile JdkHFXClient activeClient;
    private volatile Thread workerThread;

    public MainFrame() {
        super(Strings.get("gui_title"));
        setIconImage(loadMascotImage(64));
        initUI();
        initListeners();
        loadConfig();
        applyTheme();
        refreshAdbDevicesAsync();
    }

    public static void launch() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }

    private void initUI() {
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        int w = Math.max(config.getWindowWidth(), 1160);
        int h = Math.max(config.getWindowHeight(), 760);
        setSize(w, h);
        setMinimumSize(new Dimension(1020, 680));
        setLocationRelativeTo(null);

        rootPanel = new JPanel(new BorderLayout(0, 0));
        setContentPane(rootPanel);

        rootPanel.add(createHeaderBar(), BorderLayout.NORTH);

        JPanel mainSplit = new JPanel(new BorderLayout(0, 0));
        mainSplit.setOpaque(false);
        mainSplit.add(createLeftRail(), BorderLayout.WEST);
        mainSplit.add(createRightWorkspace(), BorderLayout.CENTER);
        rootPanel.add(mainSplit, BorderLayout.CENTER);
    }

    private JPanel createHeaderBar() {
        headerBar = new JPanel(new BorderLayout(16, 0));
        headerBar.setBorder(new EmptyBorder(10, 20, 12, 20));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        left.setOpaque(false);
        left.add(mascotAvatar);

        JPanel titleBlock = new JPanel(new GridLayout(2, 1, 0, 2));
        titleBlock.setOpaque(false);
        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        titleRow.setOpaque(false);
        titleLabel.setFont(ThemePalette.uiFont(Font.BOLD, 19f));
        titleRow.add(titleLabel);
        titleRow.add(cuteBadge);
        subtitleLabel.setFont(ThemePalette.monoFont(Font.PLAIN, 11.5f));
        titleBlock.add(titleRow);
        titleBlock.add(subtitleLabel);

        left.add(titleBlock);
        left.add(statusPill);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        right.setOpaque(false);
        persistedBadge.setText(Strings.get("gui_persisted_badge", getWidth(), getHeight()));
        right.add(persistedBadge);
        right.add(themeToggleBtn);

        headerBar.add(left, BorderLayout.WEST);
        headerBar.add(right, BorderLayout.EAST);
        return headerBar;
    }

    private JPanel createLeftRail() {
        leftRail = new JPanel(new BorderLayout());
        leftRail.setPreferredSize(new Dimension(350, 600));
        leftRail.setBorder(new EmptyBorder(14, 16, 14, 16));

        modeCard = new ToonCardPanel(new BorderLayout(0, 12), 16, 4);
        modeCard.setBorder(new EmptyBorder(14, 14, 14, 14));

        JPanel modeHeader = new JPanel(new BorderLayout());
        modeHeader.setOpaque(false);
        modeSectionTitle.setFont(ThemePalette.uiFont(Font.BOLD, 15.5f));
        modeHeader.add(modeSectionTitle, BorderLayout.WEST);
        modeHeader.add(portBadge, BorderLayout.EAST);

        JPanel modeTop = new JPanel(new BorderLayout(0, 10));
        modeTop.setOpaque(false);
        modeTop.add(modeHeader, BorderLayout.NORTH);
        modeTop.add(modeTabs, BorderLayout.CENTER);
        modeCard.add(modeTop, BorderLayout.NORTH);

        modeCardPanel.setOpaque(false);
        modeCardPanel.add(createAdbPanel(), "ADB");
        modeCardPanel.add(createLanPanel(), "LAN");
        modeCard.add(modeCardPanel, BorderLayout.CENTER);

        JPanel connectRow = new JPanel(new GridLayout(1, 2, 10, 0));
        connectRow.setOpaque(false);
        connectRow.add(connectBtn);
        connectRow.add(disconnectBtn);
        modeCard.add(connectRow, BorderLayout.SOUTH);

        leftRail.add(modeCard, BorderLayout.CENTER);
        return leftRail;
    }

    private JPanel createAdbPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setOpaque(false);

        JPanel devTop = new JPanel(new BorderLayout(8, 0));
        devTop.setOpaque(false);
        adbDevicesHeader.setFont(ThemePalette.uiFont(Font.BOLD, 12f));
        refreshDeviceBtn.setMargin(new Insets(4, 10, 6, 12));
        devTop.add(adbDevicesHeader, BorderLayout.WEST);
        devTop.add(refreshDeviceBtn, BorderLayout.EAST);

        adbDeviceListPanel.setOpaque(false);
        adbDeviceListPanel.setLayout(new BoxLayout(adbDeviceListPanel, BoxLayout.Y_AXIS));
        adbDeviceScroll = new JScrollPane(adbDeviceListPanel);

        JPanel devSection = new JPanel(new BorderLayout(0, 6));
        devSection.setOpaque(false);
        devSection.add(devTop, BorderLayout.NORTH);
        devSection.add(adbDeviceScroll, BorderLayout.CENTER);

        JPanel autoSection = new JPanel();
        autoSection.setOpaque(false);
        autoSection.setLayout(new BoxLayout(autoSection, BoxLayout.Y_AXIS));
        autoSection.setBorder(new EmptyBorder(4, 0, 0, 0));

        autoFlagsHeader.setFont(ThemePalette.uiFont(Font.BOLD, 12f));
        autoFlagsHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        autoSection.add(autoFlagsHeader);
        autoSection.add(Box.createVerticalStrut(6));

        autoInstallCard = new ToonCardPanel(new BorderLayout(0, 8), 12, 0);
        autoInstallCard.setBorder(new EmptyBorder(9, 10, 9, 10));
        autoInstallCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel installTop = new JPanel(new BorderLayout(8, 0));
        installTop.setOpaque(false);
        JPanel installTexts = new JPanel(new GridLayout(2, 1, 0, 1));
        installTexts.setOpaque(false);
        autoInstallTitle.setFont(ThemePalette.uiFont(Font.BOLD, 12f));
        autoInstallSub.setFont(ThemePalette.uiFont(Font.PLAIN, 10.5f));
        installTexts.add(autoInstallTitle);
        installTexts.add(autoInstallSub);
        installTop.add(installTexts, BorderLayout.CENTER);
        installTop.add(autoInstallToggle, BorderLayout.EAST);

        JPanel apkRow = new JPanel(new BorderLayout(6, 0));
        apkRow.setOpaque(false);
        apkRow.add(apkPathField, BorderLayout.CENTER);
        browseApkBtn.setMargin(new Insets(5, 10, 7, 12));
        apkRow.add(browseApkBtn, BorderLayout.EAST);

        autoInstallCard.add(installTop, BorderLayout.NORTH);
        autoInstallCard.add(apkRow, BorderLayout.SOUTH);
        autoSection.add(autoInstallCard);
        autoSection.add(Box.createVerticalStrut(8));

        autoLaunchCard = new ToonCardPanel(new BorderLayout(8, 0), 12, 0);
        autoLaunchCard.setBorder(new EmptyBorder(9, 10, 9, 10));
        autoLaunchCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel launchTexts = new JPanel(new GridLayout(2, 1, 0, 1));
        launchTexts.setOpaque(false);
        autoLaunchTitle.setFont(ThemePalette.uiFont(Font.BOLD, 12f));
        autoLaunchSub.setFont(ThemePalette.uiFont(Font.PLAIN, 10.5f));
        launchTexts.add(autoLaunchTitle);
        launchTexts.add(autoLaunchSub);
        autoLaunchCard.add(launchTexts, BorderLayout.CENTER);
        autoLaunchCard.add(autoLaunchToggle, BorderLayout.EAST);
        autoSection.add(autoLaunchCard);

        panel.add(devSection, BorderLayout.CENTER);
        panel.add(autoSection, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createLanPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);

        JPanel ipSection = new JPanel(new BorderLayout(0, 5));
        ipSection.setOpaque(false);
        lanIpLabel.setFont(ThemePalette.uiFont(Font.BOLD, 12f));
        JPanel ipRow = new JPanel(new BorderLayout(6, 0));
        ipRow.setOpaque(false);
        ipRow.add(ipField, BorderLayout.CENTER);
        scanLanBtn.setMargin(new Insets(5, 10, 7, 12));
        ipRow.add(scanLanBtn, BorderLayout.EAST);
        ipSection.add(lanIpLabel, BorderLayout.NORTH);
        ipSection.add(ipRow, BorderLayout.CENTER);

        lanDeviceListPanel.setOpaque(false);
        lanDeviceListPanel.setLayout(new BoxLayout(lanDeviceListPanel, BoxLayout.Y_AXIS));
        lanDeviceScroll = new JScrollPane(lanDeviceListPanel);
        lanDeviceScroll.setPreferredSize(new Dimension(280, 110));

        JPanel listSection = new JPanel(new BorderLayout(0, 5));
        listSection.setOpaque(false);
        lanListHeader.setFont(ThemePalette.uiFont(Font.BOLD, 12f));
        listSection.add(lanListHeader, BorderLayout.NORTH);
        listSection.add(lanDeviceScroll, BorderLayout.CENTER);

        // QR Code card (App + Browser dual compatible)
        qrCard = new ToonCardPanel(new BorderLayout(8, 6), 12, 0);
        qrCard.setBorder(new EmptyBorder(8, 10, 8, 10));

        JPanel qrHead = new JPanel(new BorderLayout(6, 0));
        qrHead.setOpaque(false);
        qrTitleLabel.setFont(ThemePalette.uiFont(Font.BOLD, 12f));
        qrZoomBtn.setFont(ThemePalette.uiFont(Font.BOLD, 11f));
        qrZoomBtn.setMargin(new Insets(2, 8, 2, 8));
        qrHead.add(qrTitleLabel, BorderLayout.WEST);
        qrHead.add(qrZoomBtn, BorderLayout.EAST);

        pcIpCombo.setFont(ThemePalette.monoFont(Font.PLAIN, 11f));
        for (WebPortalServer.LocalNic nic : WebPortalServer.listLocalLanIps()) {
            pcIpCombo.addItem(nic);
        }

        JPanel qrBody = new JPanel(new BorderLayout(8, 4));
        qrBody.setOpaque(false);
        qrImageLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        qrImageLabel.setToolTipText(Strings.get("gui_qr_hint"));
        qrUrlLabel.setFont(ThemePalette.monoFont(Font.BOLD, 10.5f));
        qrBody.add(pcIpCombo, BorderLayout.NORTH);
        qrBody.add(qrImageLabel, BorderLayout.CENTER);
        qrBody.add(qrUrlLabel, BorderLayout.SOUTH);

        qrCard.add(qrHead, BorderLayout.NORTH);
        qrCard.add(qrBody, BorderLayout.CENTER);

        panel.add(ipSection, BorderLayout.NORTH);
        panel.add(listSection, BorderLayout.CENTER);
        panel.add(qrCard, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createRightWorkspace() {
        rightMain = new JPanel(new BorderLayout(0, 12));
        rightMain.setOpaque(false);
        rightMain.setBorder(new EmptyBorder(14, 16, 14, 18));

        // Workspace switcher bar
        JPanel topSwitchBar = new JPanel(new BorderLayout(12, 0));
        topSwitchBar.setOpaque(false);
        topSwitchBar.add(workspaceTabs, BorderLayout.WEST);
        topSwitchBar.add(liveSpeedPill, BorderLayout.EAST);
        rightMain.add(topSwitchBar, BorderLayout.NORTH);

        // Telemetry + Log split pane
        logCard = new ToonCardPanel(new BorderLayout(0, 8), 16, 4);
        logCard.setBorder(new EmptyBorder(12, 14, 12, 14));

        JPanel logHead = new JPanel(new BorderLayout(8, 0));
        logHead.setOpaque(false);
        JPanel logHeadLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        logHeadLeft.setOpaque(false);
        logTitleLabel.setFont(ThemePalette.uiFont(Font.BOLD, 14.5f));
        logHeadLeft.add(logTitleLabel);
        logHeadLeft.add(filterAllBtn);
        logHeadLeft.add(filterAdbBtn);
        logHeadLeft.add(filterXferBtn);

        clearLogBtn.setMargin(new Insets(4, 10, 6, 12));
        logHead.add(logHeadLeft, BorderLayout.WEST);
        logHead.add(clearLogBtn, BorderLayout.EAST);

        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setFont(ThemePalette.monoFont(Font.PLAIN, 12f));

        logScrollPane = new JScrollPane(logArea);
        logCard.add(logHead, BorderLayout.NORTH);
        logCard.add(logScrollPane, BorderLayout.CENTER);

        JSplitPane telemetrySplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, telemetryPanel, logCard);
        telemetrySplit.setOpaque(false);
        telemetrySplit.setBorder(null);
        telemetrySplit.setDividerSize(8);
        telemetrySplit.setResizeWeight(0.65);
        telemetrySplit.setDividerLocation(375);

        workspaceCardPanel.setOpaque(false);
        workspaceCardPanel.add(fileManagerPanel, "FILES");
        workspaceCardPanel.add(telemetrySplit, "TELEMETRY");
        rightMain.add(workspaceCardPanel, BorderLayout.CENTER);

        return rightMain;
    }

    private void applyTheme() {
        palette = ThemePalette.of(config.isDarkMode());

        rootPanel.setBackground(palette.canvasBg);
        headerBar.setBackground(palette.cardBg);
        headerBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, palette.border),
                new EmptyBorder(10, 20, 12, 20)
        ));

        leftRail.setBackground(palette.sidebarBg);
        leftRail.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 2, palette.border),
                new EmptyBorder(14, 16, 14, 16)
        ));

        titleLabel.setForeground(palette.textPrimary);
        subtitleLabel.setForeground(palette.textMuted);
        mascotAvatar.applyTheme(palette);
        cuteBadge.setColors(palette.butterPastel, palette.pastelInk, palette.ink);
        persistedBadge.setColors(palette.cardSoft, palette.textPrimary, palette.border);

        themeToggleBtn.setIcon(createThemeIcon(palette.dark));
        themeToggleBtn.setText(Strings.get(palette.dark ? "gui_theme_light" : "gui_theme_dark"));
        themeToggleBtn.applyTheme(palette);

        modeCard.applyTheme(palette);
        modeSectionTitle.setForeground(palette.textPrimary);
        portBadge.setColors(palette.skyPastel, palette.pastelInk, palette.ink);
        modeTabs.applyTheme(palette);

        adbDevicesHeader.setForeground(palette.textMuted);
        refreshDeviceBtn.applyTheme(palette);
        autoFlagsHeader.setForeground(palette.textMuted);

        autoInstallCard.applyTheme(palette);
        autoInstallCard.setCustomBackground(palette.cardSoft, false);
        autoInstallTitle.setForeground(palette.textPrimary);
        autoInstallSub.setForeground(palette.textMuted);
        autoInstallToggle.applyTheme(palette);
        apkPathField.applyTheme(palette);
        browseApkBtn.applyTheme(palette);

        autoLaunchCard.applyTheme(palette);
        autoLaunchCard.setCustomBackground(palette.cardSoft, false);
        autoLaunchTitle.setForeground(palette.textPrimary);
        autoLaunchSub.setForeground(palette.textMuted);
        autoLaunchToggle.applyTheme(palette);

        lanIpLabel.setForeground(palette.textMuted);
        ipField.applyTheme(palette);
        scanLanBtn.applyTheme(palette);
        lanListHeader.setForeground(palette.textMuted);

        qrCard.applyTheme(palette);
        qrCard.setCustomBackground(palette.cardSoft, false);
        qrTitleLabel.setForeground(palette.textPrimary);
        qrUrlLabel.setForeground(palette.textMuted);
        qrZoomBtn.applyTheme(palette);
        refreshQrImage();

        connectBtn.applyTheme(palette);
        disconnectBtn.applyTheme(palette);

        styleScrollPane(adbDeviceScroll, palette);
        styleScrollPane(lanDeviceScroll, palette);

        workspaceTabs.applyTheme(palette);
        liveSpeedPill.setColors(palette.mintPastel, palette.pastelInk, palette.ink);
        fileManagerPanel.applyTheme(palette);
        telemetryPanel.applyTheme(palette);

        logCard.applyTheme(palette);
        logTitleLabel.setForeground(palette.textPrimary);
        updateLogFilterButtons();
        clearLogBtn.applyTheme(palette);

        logArea.setBackground(palette.logBg);
        logArea.setForeground(palette.textPrimary);
        logArea.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(palette.border, 2),
                new EmptyBorder(8, 10, 8, 10)
        ));
        styleScrollPane(logScrollPane, palette);

        rebuildAdbDeviceCards();
        rebuildLanDeviceCards();
        applyStatusState(currentStatusText, currentStatusKind);
        repaint();
    }

    private void initListeners() {
        modeTabs.setOnChange(idx -> {
            updateModeControls();
            if (idx == 1) {
                ensureWebPortalStarted();
                scanLanDevicesAsync();
            }
        });

        pcIpCombo.addActionListener(e -> refreshQrImage());
        qrZoomBtn.addActionListener(e -> showZoomedQrDialog());
        qrImageLabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                showZoomedQrDialog();
            }
        });

        workspaceTabs.setOnChange(idx ->
                workspaceCardLayout.show(workspaceCardPanel, idx == 0 ? "FILES" : "TELEMETRY"));

        themeToggleBtn.addActionListener(e -> {
            config.setDarkMode(!config.isDarkMode());
            config.save();
            applyTheme();
        });

        autoInstallToggle.setOnToggle(sel -> updateModeControls());
        refreshDeviceBtn.addActionListener(e -> refreshAdbDevicesAsync());
        scanLanBtn.addActionListener(e -> scanLanDevicesAsync());
        browseApkBtn.addActionListener(e -> chooseApkFile());

        filterAllBtn.addActionListener(e -> setLogFilter("all"));
        filterAdbBtn.addActionListener(e -> setLogFilter("adb"));
        filterXferBtn.addActionListener(e -> setLogFilter("xfer"));
        clearLogBtn.addActionListener(e -> {
            logEntries.clear();
            renderLogs();
        });

        connectBtn.addActionListener(e -> {
            if (!isRunning) {
                startConnection();
            }
        });
        disconnectBtn.addActionListener(e -> requestDisconnect());

        fileManagerPanel.setTransferCallback(createTransferCallback());
        fileManagerPanel.setLogConsumer(msg -> appendLog("FM", "xfer", msg));
        fileManagerPanel.setPcDirChangeListener(path -> {
            config.setHomeDir(path);
            config.save();
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                persistedBadge.setText(Strings.get("gui_persisted_badge", getWidth(), getHeight()));
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                saveConfig();
                if (webPortalServer != null) {
                    webPortalServer.stop();
                }
                requestDisconnect();
            }
        });
    }

    private void loadConfig() {
        modeTabs.setSelectedIndex(config.isAdbMode() ? 0 : 1, false);
        ipField.setText(config.getLastIp());
        fileManagerPanel.setInitialPcPath(config.getHomeDir());
        autoInstallToggle.setSelected(config.isAutoInstall());
        autoLaunchToggle.setSelected(config.isAutoLaunch());

        String savedApk = config.getApkPath();
        if (!savedApk.isEmpty() && new File(savedApk).isFile()) {
            apkPathField.setText(savedApk);
        } else {
            File defaultApk = AdbHelper.findDefaultApk();
            if (defaultApk != null) {
                apkPathField.setText(defaultApk.getAbsolutePath());
            }
        }
        updateModeControls();
        if (!config.isAdbMode()) {
            ensureWebPortalStarted();
        }
    }

    private void ensureWebPortalStarted() {
        if (webPortalServer == null) {
            webPortalServer = new WebPortalServer(
                    fileManagerPanel::getCurrentPcPath,
                    new WebPortalServer.PortalListener() {
                        @Override
                        public void onAppReady(String phoneIp, int serverPort, String deviceName) {
                            SwingUtilities.invokeLater(() -> {
                                appendLog("QR", "adb", Strings.get("gui_qr_app_ready", deviceName, phoneIp));
                                ipField.setText(phoneIp);
                                if (!isRunning) {
                                    modeTabs.setSelectedIndex(1, false);
                                    updateModeControls();
                                    startConnection();
                                }
                            });
                        }

                        @Override
                        public void onBrowserTransfer(String message) {
                            appendLog("WEB", "xfer", message);
                            SwingUtilities.invokeLater(fileManagerPanel::refreshPcDirectory);
                        }
                    }
            );
        }
        if (!webPortalServer.isRunning()) {
            try {
                int port = webPortalServer.start();
                appendLog("QR", "adb", "Web Portal ready on port " + port);
            } catch (Exception ex) {
                appendLog("QR", "adb", "Web Portal start failed: " + ex.getMessage());
            }
        }
        refreshQrImage();
    }

    private void refreshQrImage() {
        if (webPortalServer == null || !webPortalServer.isRunning()) {
            currentQrUrl = "";
            qrImageLabel.setIcon(null);
            qrUrlLabel.setText(Strings.get("gui_qr_hint"));
            return;
        }
        Object sel = pcIpCombo.getSelectedItem();
        String pcIp = (sel instanceof WebPortalServer.LocalNic)
                ? ((WebPortalServer.LocalNic) sel).ip
                : "127.0.0.1";
        currentQrUrl = "http://" + pcIp + ":" + webPortalServer.getBoundPort() + "/";
        qrUrlLabel.setText(currentQrUrl);
        try {
            qrImageLabel.setIcon(new ImageIcon(QrCodeGenerator.renderQrImage(
                    currentQrUrl, 128, new Color(30, 27, 46), Color.WHITE)));
        } catch (Exception ignored) {
        }
    }

    private void showZoomedQrDialog() {
        ensureWebPortalStarted();
        if (currentQrUrl.isEmpty()) {
            return;
        }
        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setBorder(new EmptyBorder(16, 18, 16, 18));
        content.setBackground(Color.WHITE);
        JLabel qrBig = new JLabel(new ImageIcon(QrCodeGenerator.renderQrImage(
                currentQrUrl, 280, new Color(30, 27, 46), Color.WHITE)));
        JLabel urlLbl = new JLabel(currentQrUrl, SwingConstants.CENTER);
        urlLbl.setFont(ThemePalette.monoFont(Font.BOLD, 13f));
        JLabel hintLbl = new JLabel(Strings.get("gui_qr_hint"), SwingConstants.CENTER);
        hintLbl.setFont(ThemePalette.uiFont(Font.PLAIN, 12f));
        content.add(qrBig, BorderLayout.CENTER);
        JPanel foot = new JPanel(new GridLayout(2, 1, 0, 4));
        foot.setOpaque(false);
        foot.add(urlLbl);
        foot.add(hintLbl);
        content.add(foot, BorderLayout.SOUTH);
        JOptionPane.showMessageDialog(this, content, Strings.get("gui_qr_title"), JOptionPane.PLAIN_MESSAGE);
    }

    private void saveConfig() {
        config.setAdbMode(modeTabs.getSelectedIndex() == 0);
        config.setLastIp(ipField.getText().trim());
        config.setHomeDir(fileManagerPanel.getCurrentPcPath());
        config.setApkPath(apkPathField.getText().trim());
        config.setAutoInstall(autoInstallToggle.isSelected());
        config.setAutoLaunch(autoLaunchToggle.isSelected());
        config.setWindowSize(getWidth(), getHeight());
        config.save();
    }

    private void updateModeControls() {
        boolean adbSelected = (modeTabs.getSelectedIndex() == 0);
        boolean editable = !isRunning;

        modeCardLayout.show(modeCardPanel, adbSelected ? "ADB" : "LAN");

        modeTabs.setEnabled(editable);
        refreshDeviceBtn.setEnabled(editable && adbSelected);
        autoInstallToggle.setEnabled(editable && adbSelected);
        autoLaunchToggle.setEnabled(editable && adbSelected);
        apkPathField.setEnabled(editable && adbSelected && autoInstallToggle.isSelected());
        browseApkBtn.setEnabled(editable && adbSelected && autoInstallToggle.isSelected());

        ipField.setEnabled(editable && !adbSelected);
        scanLanBtn.setEnabled(editable && !adbSelected);

        connectBtn.setEnabled(!isRunning);
        disconnectBtn.setEnabled(isRunning);
    }

    private void rebuildAdbDeviceCards() {
        adbDeviceListPanel.removeAll();
        adbDevicesHeader.setText(Strings.get("gui_adb_devices_header", adbDevices.size()));

        if (adbDevices.isEmpty()) {
            SelectableDeviceCard emptyCard = new SelectableDeviceCard(
                    Strings.get("gui_adb_no_device"),
                    Strings.get("gui_adb_no_device_sub"),
                    "ADB",
                    false,
                    null
            );
            emptyCard.applyTheme(palette);
            emptyCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
            adbDeviceListPanel.add(emptyCard);
        } else {
            if (selectedAdbDeviceId == null) {
                for (AdbHelper.AdbDevice d : adbDevices) {
                    if (d.isOnline()) {
                        selectedAdbDeviceId = d.id;
                        break;
                    }
                }
            }
            for (AdbHelper.AdbDevice dev : adbDevices) {
                boolean isSel = dev.id.equals(selectedAdbDeviceId);
                String title = (dev.name != null && !dev.name.isEmpty()) ? dev.name : dev.id;
                String sub = dev.id + " · " + (dev.isOnline() ? "ONLINE" : dev.state);
                String badge = isSel ? Strings.get("gui_device_selected") : Strings.get("gui_device_pick");
                SelectableDeviceCard card = new SelectableDeviceCard(title, sub, badge, isSel, () -> {
                    if (isRunning) {
                        return;
                    }
                    selectedAdbDeviceId = dev.id;
                    rebuildAdbDeviceCards();
                });
                card.applyTheme(palette);
                card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
                adbDeviceListPanel.add(card);
                adbDeviceListPanel.add(Box.createVerticalStrut(6));
            }
        }
        adbDeviceListPanel.revalidate();
        adbDeviceListPanel.repaint();
    }

    private void rebuildLanDeviceCards() {
        lanDeviceListPanel.removeAll();
        if (lanServers.isEmpty()) {
            SelectableDeviceCard emptyCard = new SelectableDeviceCard(
                    Strings.get("gui_lan_none"),
                    Strings.get("gui_lan_none_sub"),
                    "LAN",
                    false,
                    null
            );
            emptyCard.applyTheme(palette);
            emptyCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
            lanDeviceListPanel.add(emptyCard);
        } else {
            String curIp = ipField.getText().trim();
            for (LanDiscovery.DiscoveredServer srv : lanServers) {
                boolean isSel = srv.ip.equals(curIp);
                String badge = isSel ? Strings.get("gui_lan_selected") : Strings.get("gui_lan_pick");
                SelectableDeviceCard card = new SelectableDeviceCard(
                        srv.deviceName,
                        srv.ip + ":" + srv.port,
                        badge,
                        isSel,
                        () -> {
                            if (isRunning) {
                                return;
                            }
                            ipField.setText(srv.ip);
                            appendLog("LAN", "adb", srv.deviceName + " (" + srv.ip + ")");
                            rebuildLanDeviceCards();
                        }
                );
                card.applyTheme(palette);
                card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
                lanDeviceListPanel.add(card);
                lanDeviceListPanel.add(Box.createVerticalStrut(6));
            }
        }
        lanDeviceListPanel.revalidate();
        lanDeviceListPanel.repaint();
    }

    private void chooseApkFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(Strings.get("gui_apk_path"));
        chooser.setFileFilter(new FileNameExtensionFilter(Strings.get("gui_apk_filter"), "apk"));
        String current = apkPathField.getText().trim();
        if (!current.isEmpty()) {
            File f = new File(current);
            if (f.getParentFile() != null && f.getParentFile().isDirectory()) {
                chooser.setCurrentDirectory(f.getParentFile());
            }
        } else {
            chooser.setCurrentDirectory(AdbHelper.getBaseDir());
        }
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            apkPathField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void refreshAdbDevicesAsync() {
        refreshDeviceBtn.setEnabled(false);
        new Thread(() -> {
            try {
                List<AdbHelper.AdbDevice> found = AdbHelper.isAdbAvailable()
                        ? AdbHelper.listDevices()
                        : Collections.emptyList();
                SwingUtilities.invokeLater(() -> {
                    adbDevices.clear();
                    adbDevices.addAll(found);
                    rebuildAdbDeviceCards();
                    updateModeControls();
                });
            } catch (Exception ex) {
                appendLog("ADB", "adb", "ADB refresh error: " + ex.getMessage());
                SwingUtilities.invokeLater(this::updateModeControls);
            }
        }, "AdbDeviceRefresh").start();
    }

    private void scanLanDevicesAsync() {
        scanLanBtn.setEnabled(false);
        new Thread(() -> {
            try {
                List<LanDiscovery.DiscoveredServer> servers = LanDiscovery.discover(900);
                SwingUtilities.invokeLater(() -> {
                    lanServers.clear();
                    lanServers.addAll(servers);
                    if (!servers.isEmpty() && ipField.getText().trim().isEmpty()) {
                        ipField.setText(servers.get(0).ip);
                    }
                    rebuildLanDeviceCards();
                    updateModeControls();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(this::updateModeControls);
            }
        }, "LanScan").start();
    }

    private void startConnection() {
        boolean useAdb = (modeTabs.getSelectedIndex() == 0);
        String ipAddress = ipField.getText().trim();
        if (!useAdb && ipAddress.isEmpty()) {
            appendLog("LAN", "adb", Strings.get("gui_err_invalid_ip"));
            return;
        }

        saveConfig();

        String preferredDeviceId = selectedAdbDeviceId;
        boolean doAutoInstall = autoInstallToggle.isSelected();
        boolean doAutoLaunch = autoLaunchToggle.isSelected();
        String apkPath = apkPathField.getText().trim();
        String initialPcDir = fileManagerPanel.getCurrentPcPath();

        isRunning = true;
        stopRequested = false;
        SwingUtilities.invokeLater(telemetryPanel::reset);
        setStatus(Strings.get("gui_status_preparing"), StatusKind.BUSY);
        updateModeControls();

        workerThread = new Thread(() -> {
            try {
                String targetHost;
                if (useAdb) {
                    targetHost = prepareAdbConnection(preferredDeviceId, doAutoInstall, doAutoLaunch, apkPath);
                    if (targetHost == null) {
                        return;
                    }
                } else {
                    targetHost = ipAddress;
                }

                if (stopRequested) {
                    return;
                }

                setStatus(Strings.get("gui_status_connecting"), StatusKind.BUSY);
                JdkHFXClient client = new JdkHFXClient(targetHost, SERVER_PORT, initialPcDir);
                activeClient = client;

                boolean connected = connectWithRetryIfNeeded(client, useAdb && doAutoLaunch);
                if (!connected || stopRequested) {
                    return;
                }

                SwingUtilities.invokeLater(() -> {
                    fileManagerPanel.onClientConnected(client);
                    workspaceTabs.setSelectedIndex(0, true);
                });

                client.start(createClientCallback());
            } catch (Exception ex) {
                if (!stopRequested) {
                    appendLog("SYS", "adb", "Error: " + ex.getMessage());
                }
            } finally {
                activeClient = null;
                isRunning = false;
                SwingUtilities.invokeLater(() -> {
                    fileManagerPanel.onClientDisconnected();
                    liveSpeedPill.setText(Strings.get("gui_live_strip", "0B/s"));
                    setStatus(Strings.get("gui_status_disconnected"), StatusKind.IDLE);
                    updateModeControls();
                });
            }
        }, "HFX-Worker");
        workerThread.start();
    }

    private String prepareAdbConnection(
            String preferredDeviceId,
            boolean doAutoInstall,
            boolean doAutoLaunch,
            String apkPath) throws Exception {
        if (!AdbHelper.isAdbAvailable()) {
            appendLog("ADB", "adb", Strings.get("adb_not_found"));
            return null;
        }

        String deviceId = null;
        List<AdbHelper.AdbDevice> devices = AdbHelper.listDevices();
        if (preferredDeviceId != null) {
            for (AdbHelper.AdbDevice d : devices) {
                if (d.id.equals(preferredDeviceId) && d.isOnline()) {
                    deviceId = d.id;
                    break;
                }
            }
        }
        if (deviceId == null) {
            for (AdbHelper.AdbDevice d : devices) {
                if (d.isOnline()) {
                    deviceId = d.id;
                    break;
                }
            }
        }

        if (deviceId == null) {
            appendLog("ADB", "adb", Strings.get("adb_no_online_device"));
            return null;
        }

        if (doAutoInstall) {
            appendLog("ADB", "adb", Strings.get("adb_checking_app"));
            boolean installed = AdbHelper.isAppInstalled(deviceId);
            int installedVer = installed ? AdbHelper.getInstalledVersionCode(deviceId) : -1;
            boolean needsUpgrade = installed && installedVer > 0 && installedVer < HFXService.VERSION_CODE;

            if (!installed || needsUpgrade) {
                File apkFile = apkPath.isEmpty() ? AdbHelper.findDefaultApk() : new File(apkPath);
                if (!installed) {
                    appendLog("ADB", "adb", Strings.get("adb_app_not_installed"));
                    if (apkFile == null || !apkFile.isFile()) {
                        appendLog("ADB", "adb", Strings.get("adb_apk_not_found"));
                        return null;
                    }
                } else {
                    appendLog("ADB", "adb", Strings.get("adb_app_outdated", installedVer, HFXService.VERSION_CODE));
                }

                if (apkFile != null && apkFile.isFile()) {
                    setStatus(Strings.get("gui_status_installing"), StatusKind.WARN);
                    appendLog("ADB", "adb", Strings.get("adb_installing_apk", apkFile.getAbsolutePath()));
                    if (!AdbHelper.installApk(deviceId, apkFile, msg -> appendLog("ADB", "adb", msg))) {
                        appendLog("ADB", "adb", Strings.get("adb_install_failed"));
                        if (!installed) {
                            return null;
                        }
                    } else {
                        appendLog("ADB", "adb", Strings.get("adb_install_success"));
                    }
                }
            }
        }

        if (stopRequested) {
            return null;
        }

        if (doAutoLaunch) {
            setStatus(Strings.get("gui_status_launching"), StatusKind.BUSY);
            appendLog("ADB", "adb", Strings.get("adb_launching_app"));
            if (!AdbHelper.launchApp(deviceId, true, msg -> appendLog("ADB", "adb", msg))) {
                appendLog("ADB", "adb", Strings.get("adb_launch_failed"));
                return null;
            }
        }

        if (stopRequested) {
            return null;
        }

        if (!AdbHelper.forwardPort(deviceId, SERVER_PORT, msg -> appendLog("ADB", "adb", msg))) {
            return null;
        }
        appendLog("ADB", "adb", Strings.get("adb_forward_succeed"));
        return "127.0.0.1";
    }

    private boolean connectWithRetryIfNeeded(JdkHFXClient client, boolean allowRetry) throws Exception {
        int maxAttempts = allowRetry ? ADB_CONNECT_MAX_RETRIES : 1;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (stopRequested) {
                return false;
            }
            AtomicBoolean fatalError = new AtomicBoolean(false);
            AtomicBoolean controlFailed = new AtomicBoolean(false);
            List<String> failedChannels = Collections.synchronizedList(new ArrayList<>());
            int currentAttempt = attempt;

            ConnectServerCallback cb = new ConnectServerCallback() {
                @Override
                public void onConnectingControlChannel(String address, int port) {
                    if (currentAttempt == 1) {
                        appendLog("LINK", "adb", Strings.get("connecting_control_channel", address));
                    }
                }

                @Override
                public void onVersionMismatch(int localVersion, int remoteVersion) {
                    fatalError.set(true);
                    appendLog("LINK", "adb", Strings.get("version_mismatch", localVersion, remoteVersion));
                }

                @Override
                public void onConnectControlFailed() {
                    controlFailed.set(true);
                    if (currentAttempt == maxAttempts) {
                        appendLog("LINK", "adb", Strings.get("connect_control_failed"));
                    }
                }

                @Override
                public void onConnectingTransferChannel(String name, InetAddress inetAddress, InetAddress bindAddress) {
                    appendLog("NIC", "adb", Strings.get("connecting_transfer_channel", name, inetAddress.getHostAddress(),
                            bindAddress == null ? "null" : bindAddress.getHostAddress()));
                }

                @Override
                public void onConnectTransferChannelFailed(String name, InetAddress inetAddress, Exception e) {
                    failedChannels.add(name);
                    appendLog("NIC", "adb", Strings.get("connect_transfer_failed", name, inetAddress.getHostAddress(), e.toString()));
                }

                @Override
                public void onOOM(int createdBuffers, int requiredBuffers, long maxMemoryMB, String osArch) {
                    fatalError.set(true);
                    appendLog("SYS", "adb", Strings.get("out_of_memory", createdBuffers, requiredBuffers, maxMemoryMB));
                    if (osArch != null && !osArch.contains("64")) {
                        appendLog("SYS", "adb", Strings.get("java_32bit_warning"));
                    }
                }

                @Override
                public void onRemoteOOM() {
                    fatalError.set(true);
                    appendLog("SYS", "adb", Strings.get("remote_out_of_memory"));
                }

                @Override
                public void onConnectSuccess(List<String> channelNames) {
                    activeChannelCount = channelNames.size();
                    appendLog("LINK", "adb", Strings.get("connect_success"));
                    setStatus(Strings.get("gui_status_connected", activeChannelCount), StatusKind.CONNECTED);
                    SwingUtilities.invokeLater(() -> telemetryPanel.initChannels(channelNames, failedChannels));
                }
            };

            if (client.connect(cb)) {
                return true;
            }
            if (fatalError.get() || !controlFailed.get() || attempt == maxAttempts) {
                return false;
            }
            if (attempt == 1) {
                appendLog("ADB", "adb", Strings.get("adb_waiting_server"));
            }
            try {
                Thread.sleep(ADB_CONNECT_RETRY_DELAY_MS);
            } catch (InterruptedException e) {
                return false;
            }
        }
        return false;
    }

    private TransferFileCallback createTransferCallback() {
        return new TransferFileCallback() {
            @Override
            public void onFileUploading(String iName, String path, long targetSize, long totalSize) {
                setStatus(Strings.get("gui_status_transferring"), StatusKind.TRANSFERRING);
                SwingUtilities.invokeLater(() -> telemetryPanel.updateFileProgress(iName, path, true, targetSize, totalSize));
            }

            @Override
            public void onFileDownloading(String iName, String path, long targetSize, long totalSize) {
                setStatus(Strings.get("gui_status_transferring"), StatusKind.TRANSFERRING);
                SwingUtilities.invokeLater(() -> telemetryPanel.updateFileProgress(iName, path, false, targetSize, totalSize));
            }

            @Override
            public void onSpeedInfo(List<TrafficInfo> trafficInfoList) {
                long sum = 0;
                for (TrafficInfo info : trafficInfoList) {
                    sum += Math.max(0L, info.uploadTraffic + info.downloadTraffic);
                }
                String formatted = Utils.formatSpeed(sum);
                SwingUtilities.invokeLater(() -> {
                    liveSpeedPill.setText(Strings.get("gui_live_strip", formatted));
                    telemetryPanel.updateSpeeds(trafficInfoList);
                });
            }

            @Override
            public void onChannelComplete(String iName, long traffic, long time) {
                String msg = Strings.get("channel_complete", iName, time == 0 ? "∞" : Utils.formatSpeed(traffic / time * 1000));
                appendLog("XFER", "xfer", msg);
                SwingUtilities.invokeLater(() -> telemetryPanel.markChannelComplete(iName));
            }

            @Override
            public void onChannelError(String iName, int errorType, String message) {
                switch (errorType) {
                    case TransferFileCallback.ERROR_TYPE_EXCEPTION:
                        appendLog("XFER", "xfer", Strings.get("channel_error_exception", iName, message));
                        break;
                    case TransferFileCallback.ERROR_TYPE_INTERRUPT:
                        appendLog("XFER", "xfer", Strings.get("channel_error_interrupt", iName));
                        break;
                    case TransferFileCallback.ERROR_TYPE_READ_ERROR:
                        appendLog("XFER", "xfer", Strings.get("channel_error_read", iName));
                        break;
                    case TransferFileCallback.ERROR_TYPE_WRITE_ERROR:
                        appendLog("XFER", "xfer", Strings.get("channel_error_write", iName));
                        break;
                }
                SwingUtilities.invokeLater(() -> telemetryPanel.markChannelError(iName));
            }

            @Override
            public void onReadFileError(String message) {
                appendLog("XFER", "xfer", Strings.get("file_read_error", message));
            }

            @Override
            public void onWriteFileError(String message) {
                appendLog("XFER", "xfer", Strings.get("file_write_error", message));
            }

            @Override
            public void onComplete(boolean isUpload, long traffic, long time) {
                setStatus(Strings.get("gui_status_connected", activeChannelCount), StatusKind.CONNECTED);
                SwingUtilities.invokeLater(() -> {
                    liveSpeedPill.setText(Strings.get("gui_live_strip", "0B/s"));
                    telemetryPanel.markTransferBatchComplete(traffic);
                });
                long safeTime = Math.max(time, 1);
                if (isUpload) {
                    appendLog("XFER", "xfer", Strings.get("upload_complete", Utils.formatSpeed(traffic / safeTime * 1000),
                            Utils.formatTime(time), Utils.formatFileSize(traffic)));
                } else {
                    appendLog("XFER", "xfer", Strings.get("download_complete", Utils.formatSpeed(traffic / safeTime * 1000),
                            Utils.formatTime(time), Utils.formatFileSize(traffic)));
                }
            }

            @Override
            public void onIncomplete() {
                setStatus(Strings.get("gui_status_connected", activeChannelCount), StatusKind.CONNECTED);
                SwingUtilities.invokeLater(() -> liveSpeedPill.setText(Strings.get("gui_live_strip", "0B/s")));
                appendLog("XFER", "xfer", Strings.get("transfer_failed"));
            }
        };
    }

    private ClientCallBack createClientCallback() {
        TransferFileCallback base = createTransferCallback();
        return new ClientCallBack() {
            @Override
            public void onReceiving() {
                SwingUtilities.invokeLater(() -> fileManagerPanel.setExternalTransferActive(true));
                setStatus(Strings.get("gui_status_transferring"), StatusKind.TRANSFERRING);
                appendLog("XFER", "xfer", Strings.get("receiving_files"));
            }

            @Override
            public void onSending() {
                SwingUtilities.invokeLater(() -> fileManagerPanel.setExternalTransferActive(true));
                setStatus(Strings.get("gui_status_transferring"), StatusKind.TRANSFERRING);
                appendLog("XFER", "xfer", Strings.get("sending_files"));
            }

            @Override
            public void onExit() {
                appendLog("LINK", "adb", Strings.get("client_exit"));
            }

            @Override
            public void onFileUploading(String iName, String path, long targetSize, long totalSize) {
                base.onFileUploading(iName, path, targetSize, totalSize);
            }

            @Override
            public void onFileDownloading(String iName, String path, long targetSize, long totalSize) {
                base.onFileDownloading(iName, path, targetSize, totalSize);
            }

            @Override
            public void onSpeedInfo(List<TrafficInfo> trafficInfoList) {
                base.onSpeedInfo(trafficInfoList);
            }

            @Override
            public void onChannelComplete(String iName, long traffic, long time) {
                base.onChannelComplete(iName, traffic, time);
            }

            @Override
            public void onChannelError(String iName, int errorType, String message) {
                base.onChannelError(iName, errorType, message);
            }

            @Override
            public void onReadFileError(String message) {
                base.onReadFileError(message);
            }

            @Override
            public void onWriteFileError(String message) {
                base.onWriteFileError(message);
            }

            @Override
            public void onComplete(boolean isUpload, long traffic, long time) {
                base.onComplete(isUpload, traffic, time);
                SwingUtilities.invokeLater(() -> fileManagerPanel.setExternalTransferActive(false));
            }

            @Override
            public void onIncomplete() {
                base.onIncomplete();
                SwingUtilities.invokeLater(() -> fileManagerPanel.setExternalTransferActive(false));
            }
        };
    }

    private void requestDisconnect() {
        stopRequested = true;
        JdkHFXClient client = activeClient;
        if (client != null) {
            client.disconnect();
        }
        Thread thread = workerThread;
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void setStatus(String text, StatusKind kind) {
        SwingUtilities.invokeLater(() -> applyStatusState(text, kind));
    }

    private void applyStatusState(String text, StatusKind kind) {
        this.currentStatusText = text;
        this.currentStatusKind = kind;
        switch (kind) {
            case BUSY:
            case TRANSFERRING:
                statusPill.setState(text, palette.skyStrong, palette.skyPastel);
                break;
            case WARN:
                statusPill.setState(text, palette.butterStrong, palette.butterPastel);
                break;
            case CONNECTED:
                statusPill.setState(text, palette.mintStrong, palette.mintPastel);
                break;
            default:
                statusPill.setState(text, palette.butterStrong, palette.cardSoft);
                break;
        }
    }

    private void setLogFilter(String filter) {
        this.activeLogFilter = filter;
        updateLogFilterButtons();
        renderLogs();
    }

    private void updateLogFilterButtons() {
        filterAllBtn.setButtonStyle("all".equals(activeLogFilter) ? ToonButton.Style.SKY : ToonButton.Style.CREAM);
        filterAdbBtn.setButtonStyle("adb".equals(activeLogFilter) ? ToonButton.Style.SKY : ToonButton.Style.CREAM);
        filterXferBtn.setButtonStyle("xfer".equals(activeLogFilter) ? ToonButton.Style.SKY : ToonButton.Style.CREAM);
        filterAllBtn.applyTheme(palette);
        filterAdbBtn.applyTheme(palette);
        filterXferBtn.applyTheme(palette);
    }

    private void appendLog(String tag, String cat, String message) {
        String ts = timeFormat.format(new Date());
        SwingUtilities.invokeLater(() -> {
            logEntries.add(new LogEntry(ts, tag, cat, message));
            if (logEntries.size() > 500) {
                logEntries.remove(0);
            }
            if ("all".equals(activeLogFilter) || activeLogFilter.equals(cat)) {
                logArea.append("[" + ts + "] [" + tag + "] " + message + "\n");
                logArea.setCaretPosition(logArea.getDocument().getLength());
            }
        });
    }

    private void renderLogs() {
        StringBuilder sb = new StringBuilder();
        for (LogEntry entry : logEntries) {
            if ("all".equals(activeLogFilter) || activeLogFilter.equals(entry.cat)) {
                sb.append("[").append(entry.time).append("] [").append(entry.tag).append("] ").append(entry.msg).append('\n');
            }
        }
        logArea.setText(sb.toString());
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }
}
