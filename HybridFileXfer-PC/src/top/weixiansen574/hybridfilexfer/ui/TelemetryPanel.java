/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.ui;

import top.weixiansen574.hybridfilexfer.Strings;
import top.weixiansen574.hybridfilexfer.core.Utils;
import top.weixiansen574.hybridfilexfer.core.bean.TrafficInfo;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static top.weixiansen574.hybridfilexfer.ui.ModernWidgets.*;

public class TelemetryPanel extends JPanel {
    private ThemePalette palette = ThemePalette.LIGHT;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss");

    // Fault tolerance banner
    private final ToonCardPanel faultBanner = new ToonCardPanel(new BorderLayout(10, 0), 14, 2);
    private final JLabel faultBannerText = new JLabel();
    private final ToonPillBadge faultBannerBadge = new ToonPillBadge("0/0 ONLINE");

    // KPI Cards
    private final ToonCardPanel kpiSpeedCard = new ToonCardPanel(new BorderLayout(6, 6), 16, 4);
    private final JLabel kpiSpeedTitle = new JLabel(Strings.get("gui_kpi_total_speed"));
    private final JLabel kpiSpeedVal = new JLabel("0");
    private final JLabel kpiSpeedUnit = new JLabel("B/s");
    private final JLabel kpiSpeedSub = new JLabel();

    private final ToonCardPanel kpiPeakCard = new ToonCardPanel(new BorderLayout(6, 6), 16, 4);
    private final JLabel kpiPeakTitle = new JLabel(Strings.get("gui_kpi_peak_speed"));
    private final JLabel kpiPeakVal = new JLabel("0");
    private final JLabel kpiPeakUnit = new JLabel("B/s");
    private final JLabel kpiPeakSub = new JLabel();

    private final ToonCardPanel kpiTotalCard = new ToonCardPanel(new BorderLayout(6, 6), 16, 4);
    private final JLabel kpiTotalTitle = new JLabel(Strings.get("gui_kpi_session_data"));
    private final JLabel kpiTotalVal = new JLabel("0");
    private final JLabel kpiTotalUnit = new JLabel("B");
    private final JLabel kpiTotalSub = new JLabel();

    // Channel list card
    private final ToonCardPanel channelsCard = new ToonCardPanel(new BorderLayout(8, 10), 16, 4);
    private final JLabel channelsHeaderTitle = new JLabel(Strings.get("gui_channels_title"));
    private final ToonPillBadge channelsCountBadge = new ToonPillBadge("0 CHANNELS");
    private final JPanel channelsContainer = new JPanel();
    private JScrollPane channelsScroll;

    // Active files card
    private final ToonCardPanel filesCard = new ToonCardPanel(new BorderLayout(8, 10), 16, 4);
    private final JLabel filesHeaderTitle = new JLabel(Strings.get("gui_active_files_title"));
    private final ToonPillBadge filesCountBadge = new ToonPillBadge("IDLE");
    private final JPanel filesContainer = new JPanel();
    private JScrollPane filesScroll;

    // Runtime state
    private final Map<String, ChannelState> channelStates = new LinkedHashMap<>();
    private final Map<String, ActiveFileState> activeFiles = new LinkedHashMap<>();
    private final List<String> skippedChannelNames = new ArrayList<>();

    private long peakBytesPerSec = 0L;
    private String peakTimeStr = "--:--:--";
    private long sessionTotalBytes = 0L;
    private int completedBatches = 0;

    private static class ChannelState {
        final String name;
        long uploadBps;
        long downloadBps;
        String statusKey = "gui_channel_connected";
        boolean skipped = false;
        boolean error = false;

        ChannelState(String name) {
            this.name = name;
        }
    }

    private static class ActiveFileState {
        final String channelName;
        String path;
        boolean upload;
        long doneBytes;
        long totalBytes;

        ActiveFileState(String channelName) {
            this.channelName = channelName;
        }
    }

    public TelemetryPanel() {
        setOpaque(false);
        setLayout(new BorderLayout(12, 14));

        // Fault banner (hidden initially)
        faultBanner.setBorder(new EmptyBorder(10, 14, 10, 14));
        faultBanner.setVisible(false);
        faultBannerText.setFont(ThemePalette.uiFont(Font.BOLD, 12.5f));
        faultBanner.add(faultBannerText, BorderLayout.CENTER);
        faultBanner.add(faultBannerBadge, BorderLayout.EAST);

        // Top KPI Row
        JPanel kpiRow = new JPanel(new GridLayout(1, 3, 14, 0));
        kpiRow.setOpaque(false);
        buildKpiCard(kpiSpeedCard, kpiSpeedTitle, kpiSpeedVal, kpiSpeedUnit, kpiSpeedSub);
        buildKpiCard(kpiPeakCard, kpiPeakTitle, kpiPeakVal, kpiPeakUnit, kpiPeakSub);
        buildKpiCard(kpiTotalCard, kpiTotalTitle, kpiTotalVal, kpiTotalUnit, kpiTotalSub);
        kpiRow.add(kpiSpeedCard);
        kpiRow.add(kpiPeakCard);
        kpiRow.add(kpiTotalCard);

        JPanel topStack = new JPanel(new BorderLayout(0, 12));
        topStack.setOpaque(false);
        topStack.add(faultBanner, BorderLayout.NORTH);
        topStack.add(kpiRow, BorderLayout.CENTER);
        add(topStack, BorderLayout.NORTH);

        // Middle 2-Column split
        JPanel midGrid = new JPanel(new GridLayout(1, 2, 14, 0));
        midGrid.setOpaque(false);

        buildListCard(channelsCard, channelsHeaderTitle, channelsCountBadge, channelsContainer);
        channelsScroll = new JScrollPane(channelsContainer);
        channelsCard.add(channelsScroll, BorderLayout.CENTER);

        buildListCard(filesCard, filesHeaderTitle, filesCountBadge, filesContainer);
        filesScroll = new JScrollPane(filesContainer);
        filesCard.add(filesScroll, BorderLayout.CENTER);

        midGrid.add(channelsCard);
        midGrid.add(filesCard);
        add(midGrid, BorderLayout.CENTER);

        refreshAllViews();
    }

    private void buildKpiCard(ToonCardPanel card, JLabel title, JLabel val, JLabel unit, JLabel sub) {
        card.setBorder(new EmptyBorder(12, 14, 12, 14));
        title.setFont(ThemePalette.uiFont(Font.BOLD, 12.5f));
        val.setFont(ThemePalette.monoFont(Font.BOLD, 26f));
        unit.setFont(ThemePalette.monoFont(Font.BOLD, 13f));
        sub.setFont(ThemePalette.uiFont(Font.BOLD, 11.5f));

        JPanel valueLine = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        valueLine.setOpaque(false);
        valueLine.add(val);
        valueLine.add(unit);

        card.add(title, BorderLayout.NORTH);
        card.add(valueLine, BorderLayout.CENTER);
        card.add(sub, BorderLayout.SOUTH);
    }

    private void buildListCard(ToonCardPanel card, JLabel title, ToonPillBadge badge, JPanel container) {
        card.setBorder(new EmptyBorder(12, 14, 12, 14));
        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.setOpaque(false);
        title.setFont(ThemePalette.uiFont(Font.BOLD, 14.5f));
        head.add(title, BorderLayout.WEST);
        head.add(badge, BorderLayout.EAST);
        card.add(head, BorderLayout.NORTH);

        container.setOpaque(false);
        container.setLayout(new BoxLayout(container, BoxLayout.Y_AXIS));
    }

    public void applyTheme(ThemePalette palette) {
        this.palette = palette;

        faultBanner.applyTheme(palette);
        faultBanner.setCustomBackground(palette.butterPastel, true);
        faultBannerText.setForeground(palette.pastelInk);
        faultBannerBadge.setColors(palette.cardBg, palette.pastelInk, palette.ink);

        kpiSpeedCard.applyTheme(palette);
        kpiSpeedCard.setCustomBackground(palette.skyPastel, true);
        kpiSpeedTitle.setForeground(palette.pastelInk);
        kpiSpeedVal.setForeground(palette.pastelInk);
        kpiSpeedUnit.setForeground(palette.pastelInk);
        kpiSpeedSub.setForeground(palette.pastelMuted);

        kpiPeakCard.applyTheme(palette);
        kpiPeakCard.setCustomBackground(palette.berryPastel, true);
        kpiPeakTitle.setForeground(palette.pastelInk);
        kpiPeakVal.setForeground(palette.pastelInk);
        kpiPeakUnit.setForeground(palette.pastelInk);
        kpiPeakSub.setForeground(palette.pastelMuted);

        kpiTotalCard.applyTheme(palette);
        kpiTotalCard.setCustomBackground(palette.mintPastel, true);
        kpiTotalTitle.setForeground(palette.pastelInk);
        kpiTotalVal.setForeground(palette.pastelInk);
        kpiTotalUnit.setForeground(palette.pastelInk);
        kpiTotalSub.setForeground(palette.pastelMuted);

        channelsCard.applyTheme(palette);
        channelsHeaderTitle.setForeground(palette.textPrimary);
        channelsCountBadge.setColors(palette.lavenderPastel, palette.pastelInk, palette.ink);
        styleScrollPane(channelsScroll, palette);

        filesCard.applyTheme(palette);
        filesHeaderTitle.setForeground(palette.textPrimary);
        filesCountBadge.setColors(palette.berryPastel, palette.pastelInk, palette.ink);
        styleScrollPane(filesScroll, palette);

        refreshAllViews();
    }

    public void reset() {
        channelStates.clear();
        activeFiles.clear();
        skippedChannelNames.clear();
        peakBytesPerSec = 0L;
        peakTimeStr = "--:--:--";
        sessionTotalBytes = 0L;
        completedBatches = 0;
        faultBanner.setVisible(false);
        refreshAllViews();
    }

    public void initChannels(List<String> connectedChannels, List<String> skippedChannels) {
        channelStates.clear();
        activeFiles.clear();
        skippedChannelNames.clear();
        for (String name : connectedChannels) {
            channelStates.put(name, new ChannelState(name));
        }
        if (skippedChannels != null) {
            for (String sName : skippedChannels) {
                if (!channelStates.containsKey(sName)) {
                    ChannelState st = new ChannelState(sName);
                    st.skipped = true;
                    st.statusKey = "gui_channel_skipped";
                    channelStates.put(sName, st);
                    skippedChannelNames.add(sName);
                }
            }
        }
        if (!skippedChannelNames.isEmpty()) {
            int okCount = connectedChannels.size();
            int totalCount = okCount + skippedChannelNames.size();
            faultBannerText.setText(Strings.get("gui_fault_banner", String.join(", ", skippedChannelNames), okCount));
            faultBannerBadge.setText(okCount + "/" + totalCount + " ONLINE");
            faultBanner.setVisible(true);
        } else {
            faultBanner.setVisible(false);
        }
        refreshAllViews();
    }

    public void updateSpeeds(List<TrafficInfo> trafficList) {
        long tickBytes = 0L;
        for (TrafficInfo info : trafficList) {
            ChannelState st = channelStates.computeIfAbsent(info.iName, ChannelState::new);
            st.uploadBps = Math.max(0L, info.uploadTraffic);
            st.downloadBps = Math.max(0L, info.downloadTraffic);
            st.error = false;
            st.skipped = false;
            st.statusKey = "gui_channel_transferring";
            tickBytes += st.uploadBps + st.downloadBps;
        }
        if (tickBytes > peakBytesPerSec) {
            peakBytesPerSec = tickBytes;
            peakTimeStr = timeFormat.format(new Date());
        }
        sessionTotalBytes += tickBytes;
        refreshAllViews();
    }

    public void updateFileProgress(String channelName, String path, boolean upload, long doneBytes, long totalBytes) {
        ActiveFileState file = activeFiles.computeIfAbsent(channelName, ActiveFileState::new);
        file.path = path;
        file.upload = upload;
        file.doneBytes = doneBytes;
        file.totalBytes = totalBytes;
        rebuildActiveFilesUI();
    }

    public void markChannelComplete(String channelName) {
        ChannelState st = channelStates.get(channelName);
        if (st != null) {
            st.uploadBps = 0;
            st.downloadBps = 0;
            st.statusKey = "gui_channel_complete";
        }
        activeFiles.remove(channelName);
        refreshAllViews();
    }

    public void markChannelError(String channelName) {
        ChannelState st = channelStates.get(channelName);
        if (st != null) {
            st.uploadBps = 0;
            st.downloadBps = 0;
            st.error = true;
            st.statusKey = "gui_channel_error";
        }
        activeFiles.remove(channelName);
        refreshAllViews();
    }

    public void markTransferBatchComplete(long traffic) {
        completedBatches++;
        if (traffic > sessionTotalBytes) {
            sessionTotalBytes = traffic;
        }
        activeFiles.clear();
        for (ChannelState st : channelStates.values()) {
            if (!st.skipped && !st.error) {
                st.uploadBps = 0;
                st.downloadBps = 0;
                st.statusKey = "gui_channel_connected";
            }
        }
        refreshAllViews();
    }

    private void refreshAllViews() {
        long totalUp = 0L;
        long totalDown = 0L;
        for (ChannelState st : channelStates.values()) {
            totalUp += st.uploadBps;
            totalDown += st.downloadBps;
        }
        long combined = totalUp + totalDown;

        String[] curParts = splitFormattedValue(Utils.formatSpeed(combined));
        kpiSpeedVal.setText(curParts[0]);
        kpiSpeedUnit.setText(curParts[1]);
        kpiSpeedSub.setText(Strings.get("gui_kpi_speed_sub", Utils.formatSpeed(totalDown), Utils.formatSpeed(totalUp)));

        String[] peakParts = splitFormattedValue(Utils.formatSpeed(peakBytesPerSec));
        kpiPeakVal.setText(peakParts[0]);
        kpiPeakUnit.setText(peakParts[1]);
        kpiPeakSub.setText(Strings.get("gui_kpi_peak_sub", peakTimeStr));

        String[] totalParts = splitFormattedValue(Utils.formatFileSize(sessionTotalBytes));
        kpiTotalVal.setText(totalParts[0]);
        kpiTotalUnit.setText(totalParts[1]);
        kpiTotalSub.setText(Strings.get("gui_kpi_total_sub", completedBatches));

        rebuildChannelsUI(combined);
        rebuildActiveFilesUI();
    }

    private void rebuildChannelsUI(long totalCombined) {
        channelsContainer.removeAll();
        channelsCountBadge.setText(channelStates.size() + " CHANNELS");

        if (channelStates.isEmpty()) {
            JLabel empty = new JLabel(Strings.get("gui_channels_empty"));
            empty.setFont(ThemePalette.uiFont(Font.PLAIN, 12f));
            empty.setForeground(palette.textMuted);
            empty.setBorder(new EmptyBorder(16, 6, 16, 6));
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            channelsContainer.add(empty);
        } else {
            int idx = 0;
            for (ChannelState st : channelStates.values()) {
                long chTotal = st.uploadBps + st.downloadBps;
                int pct = totalCombined > 0 ? (int) Math.round((chTotal * 100.0) / totalCombined) : 0;
                Color barColor = st.skipped ? palette.butterStrong
                        : (st.error ? palette.berryStrong : ThemePalette.CHANNEL_COLORS[idx % ThemePalette.CHANNEL_COLORS.length]);

                ToonCardPanel card = new ToonCardPanel(new BorderLayout(6, 6), 12, 0);
                card.setCustomBackground(palette.cardSoft, false);
                card.applyTheme(palette);
                card.setBorder(new EmptyBorder(9, 11, 9, 11));
                card.setAlignmentX(Component.LEFT_ALIGNMENT);
                card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 84));

                JPanel top = new JPanel(new BorderLayout(6, 0));
                top.setOpaque(false);
                JLabel nameLbl = new JLabel(st.name);
                nameLbl.setFont(ThemePalette.uiFont(Font.BOLD, 12.5f));
                nameLbl.setForeground(palette.textPrimary);

                String badgeText = totalCombined > 0 && !st.skipped && !st.error
                        ? Strings.get(st.statusKey) + " · " + pct + "%"
                        : Strings.get(st.statusKey);
                ToonPillBadge stateBadge = new ToonPillBadge(badgeText);
                Color badgeBg = st.skipped ? palette.butterPastel
                        : (st.error ? palette.berryPastel : palette.mintPastel);
                stateBadge.setColors(badgeBg, palette.pastelInk, palette.ink);
                top.add(nameLbl, BorderLayout.CENTER);
                top.add(stateBadge, BorderLayout.EAST);

                ToonProgressBar bar = new ToonProgressBar(barColor);
                bar.applyTheme(palette);
                bar.setProgress(st.skipped || st.error ? 0 : pct, barColor);

                JPanel foot = new JPanel(new BorderLayout());
                foot.setOpaque(false);
                JLabel dlLbl = new JLabel("↓ " + Utils.formatSpeed(st.downloadBps));
                dlLbl.setFont(ThemePalette.monoFont(Font.BOLD, 11f));
                dlLbl.setForeground(palette.textMuted);
                JLabel ulLbl = new JLabel("↑ " + Utils.formatSpeed(st.uploadBps));
                ulLbl.setFont(ThemePalette.monoFont(Font.BOLD, 11f));
                ulLbl.setForeground(palette.textMuted);
                foot.add(dlLbl, BorderLayout.WEST);
                foot.add(ulLbl, BorderLayout.EAST);

                card.add(top, BorderLayout.NORTH);
                card.add(bar, BorderLayout.CENTER);
                card.add(foot, BorderLayout.SOUTH);

                channelsContainer.add(card);
                channelsContainer.add(Box.createVerticalStrut(8));
                idx++;
            }
        }
        channelsContainer.revalidate();
        channelsContainer.repaint();
    }

    private void rebuildActiveFilesUI() {
        filesContainer.removeAll();
        filesCountBadge.setText(activeFiles.isEmpty() ? "IDLE" : activeFiles.size() + " ACTIVE");

        if (activeFiles.isEmpty()) {
            JLabel empty = new JLabel(Strings.get("gui_active_files_empty"));
            empty.setFont(ThemePalette.uiFont(Font.PLAIN, 12f));
            empty.setForeground(palette.textMuted);
            empty.setBorder(new EmptyBorder(16, 6, 16, 6));
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            filesContainer.add(empty);
        } else {
            int idx = 0;
            for (ActiveFileState af : activeFiles.values()) {
                int pct = af.totalBytes > 0
                        ? (int) Math.min(100, Math.round((af.doneBytes * 100.0) / af.totalBytes))
                        : 100;
                Color barColor = af.upload ? palette.skyStrong : palette.mintStrong;

                ToonCardPanel card = new ToonCardPanel(new BorderLayout(6, 6), 12, 0);
                card.setCustomBackground(palette.cardSoft, false);
                card.applyTheme(palette);
                card.setBorder(new EmptyBorder(9, 11, 9, 11));
                card.setAlignmentX(Component.LEFT_ALIGNMENT);
                card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 84));

                JPanel top = new JPanel(new BorderLayout(6, 0));
                top.setOpaque(false);
                String shortName = extractFileName(af.path);
                JLabel nameLbl = new JLabel((af.upload ? "↑ " : "↓ ") + shortName);
                nameLbl.setToolTipText(af.path);
                nameLbl.setFont(ThemePalette.monoFont(Font.BOLD, 12f));
                nameLbl.setForeground(palette.textPrimary);

                ToonPillBadge pctBadge = new ToonPillBadge(pct + "%");
                pctBadge.setColors(palette.skyPastel, palette.pastelInk, palette.ink);
                top.add(nameLbl, BorderLayout.CENTER);
                top.add(pctBadge, BorderLayout.EAST);

                ToonProgressBar bar = new ToonProgressBar(barColor);
                bar.applyTheme(palette);
                bar.setProgress(pct, barColor);

                JPanel foot = new JPanel(new BorderLayout());
                foot.setOpaque(false);
                JLabel sizeLbl = new JLabel(Utils.formatFileSize(af.doneBytes) + " / " + Utils.formatFileSize(af.totalBytes));
                sizeLbl.setFont(ThemePalette.monoFont(Font.BOLD, 11f));
                sizeLbl.setForeground(palette.textMuted);
                JLabel chLbl = new JLabel(af.channelName);
                chLbl.setFont(ThemePalette.monoFont(Font.BOLD, 11f));
                chLbl.setForeground(palette.textMuted);
                foot.add(sizeLbl, BorderLayout.WEST);
                foot.add(chLbl, BorderLayout.EAST);

                card.add(top, BorderLayout.NORTH);
                card.add(bar, BorderLayout.CENTER);
                card.add(foot, BorderLayout.SOUTH);

                filesContainer.add(card);
                filesContainer.add(Box.createVerticalStrut(8));
                idx++;
            }
        }
        filesContainer.revalidate();
        filesContainer.repaint();
    }

    private static String extractFileName(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 && slash < path.length() - 1 ? path.substring(slash + 1) : path;
    }

    private static String[] splitFormattedValue(String formatted) {
        if (formatted == null) {
            return new String[]{"0", "B"};
        }
        int idx = 0;
        while (idx < formatted.length()) {
            char c = formatted.charAt(idx);
            if ((c >= '0' && c <= '9') || c == '.') {
                idx++;
            } else {
                break;
            }
        }
        String num = idx > 0 ? formatted.substring(0, idx) : formatted;
        String unit = idx < formatted.length() ? formatted.substring(idx) : "";
        return new String[]{num, unit};
    }
}
