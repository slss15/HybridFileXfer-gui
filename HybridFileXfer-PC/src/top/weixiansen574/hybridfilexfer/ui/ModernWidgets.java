/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.ui;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class ModernWidgets {

    public static class ToonCardPanel extends JPanel {
        private final int arc;
        private final int shadowOffset;
        private Color customBg = null;
        private boolean useInkBorder = false;
        private ThemePalette palette = ThemePalette.LIGHT;

        public ToonCardPanel(LayoutManager layout, int arc, int shadowOffset) {
            super(layout);
            this.arc = arc;
            this.shadowOffset = shadowOffset;
            setOpaque(false);
        }

        public void setCustomBackground(Color customBg, boolean useInkBorder) {
            this.customBg = customBg;
            this.useInkBorder = useInkBorder;
            repaint();
        }

        public void applyTheme(ThemePalette palette) {
            this.palette = palette;
            repaint();
        }

        @Override
        public Insets getInsets() {
            Insets base = super.getInsets();
            return new Insets(base.top, base.left, base.bottom + shadowOffset, base.right + shadowOffset);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int w = getWidth() - shadowOffset;
            int h = getHeight() - shadowOffset;
            if (w > 2 && h > 2) {
                if (shadowOffset > 0) {
                    g2.setColor(useInkBorder ? palette.ink : palette.shadow);
                    g2.fill(new RoundRectangle2D.Float(shadowOffset, shadowOffset, w - 1f, h - 1f, arc, arc));
                }
                g2.setColor(customBg != null ? customBg : palette.cardBg);
                g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, arc, arc));
                g2.setColor(useInkBorder ? palette.ink : palette.border);
                g2.setStroke(new BasicStroke(2f));
                g2.draw(new RoundRectangle2D.Float(1f, 1f, w - 2.5f, h - 2.5f, arc, arc));
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class ToonPillBadge extends JLabel {
        private Color bg = new Color(254, 243, 199);
        private Color fg = new Color(30, 27, 46);
        private Color borderCol = new Color(30, 27, 46);

        public ToonPillBadge(String text) {
            super(text);
            setOpaque(false);
            setFont(ThemePalette.monoFont(Font.BOLD, 11f));
            setBorder(new EmptyBorder(3, 10, 3, 10));
        }

        public void setColors(Color bg, Color fg, Color borderCol) {
            this.bg = bg;
            this.fg = fg;
            this.borderCol = borderCol;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, h, h));
            g2.setColor(borderCol);
            g2.setStroke(new BasicStroke(1.8f));
            g2.draw(new RoundRectangle2D.Float(0.9f, 0.9f, w - 1.8f, h - 1.8f, h, h));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class ToonButton extends JButton {
        public enum Style { SKY, BERRY, BUTTER, MINT, LAVENDER, CREAM }

        private Style style;
        private ThemePalette palette = ThemePalette.LIGHT;
        private final int shadowOffset;
        private final boolean pill;
        private boolean hovered = false;
        private boolean pressed = false;

        public ToonButton(String text, Style style, boolean pill, int shadowOffset) {
            super(text);
            this.style = style;
            this.pill = pill;
            this.shadowOffset = shadowOffset;
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(ThemePalette.uiFont(Font.BOLD, 12.5f));
            setMargin(new Insets(6, 12, 6 + shadowOffset, 12 + shadowOffset));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    pressed = false;
                    repaint();
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    if (isEnabled()) {
                        pressed = true;
                        repaint();
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    pressed = false;
                    repaint();
                }
            });
        }

        public void setButtonStyle(Style style) {
            this.style = style;
            repaint();
        }

        public void applyTheme(ThemePalette palette) {
            this.palette = palette;
            repaint();
        }

        private Color resolveFill() {
            switch (style) {
                case SKY:      return palette.skyStrong;
                case BERRY:    return palette.berryPastel;
                case BUTTER:   return palette.butterPastel;
                case MINT:     return palette.mintPastel;
                case LAVENDER: return palette.lavenderPastel;
                default:       return palette.cardSoft;
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);

            int w = getWidth() - shadowOffset;
            int h = getHeight() - shadowOffset;
            int arc = pill ? h : 14;
            int dx = pressed ? shadowOffset : 0;
            int dy = pressed ? shadowOffset : 0;

            if (!pressed && shadowOffset > 0 && isEnabled()) {
                g2.setColor(palette.ink);
                g2.fill(new RoundRectangle2D.Float(shadowOffset, shadowOffset, w - 1f, h - 1f, arc, arc));
            }

            Color fill = resolveFill();
            if (!isEnabled()) {
                fill = palette.cardSoft;
            } else if (hovered && !pressed) {
                fill = blend(fill, Color.WHITE, 0.14f);
            }

            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Float(dx, dy, w - 1f, h - 1f, arc, arc));
            g2.setColor(palette.ink);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Float(dx + 1f, dy + 1f, w - 2.5f, h - 2.5f, arc, arc));

            setForeground(isEnabled() ? palette.pastelInk : palette.textMuted);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class StatusPill extends JPanel {
        private final JLabel label = new JLabel();
        private Color dotColor = new Color(34, 197, 94);
        private Color bg = new Color(220, 252, 231);
        private Color inkColor = new Color(30, 27, 46);

        public StatusPill(String text) {
            setOpaque(false);
            setLayout(new BorderLayout());
            setBorder(new EmptyBorder(5, 13, 7, 15));
            label.setFont(ThemePalette.uiFont(Font.BOLD, 12.5f));
            label.setIconTextGap(7);
            label.setIcon(new Icon() {
                @Override
                public void paintIcon(Component c, Graphics g, int x, int y) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    ThemePalette.applyQualityHints(g2);
                    g2.setColor(dotColor);
                    g2.fillOval(x, y, 10, 10);
                    g2.setColor(inkColor);
                    g2.setStroke(new BasicStroke(1.3f));
                    g2.drawOval(x, y, 10, 10);
                    g2.dispose();
                }

                @Override
                public int getIconWidth() { return 10; }

                @Override
                public int getIconHeight() { return 10; }
            });
            label.setText(text);
            label.setForeground(inkColor);
            add(label, BorderLayout.CENTER);
        }

        public void setState(String text, Color dot, Color bg) {
            this.dotColor = dot;
            this.bg = bg;
            label.setText(text);
            label.setForeground(inkColor);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int w = getWidth() - 2;
            int h = getHeight() - 2;
            g2.setColor(inkColor);
            g2.fill(new RoundRectangle2D.Float(2, 2, w - 1f, h - 1f, h, h));
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, h, h));
            g2.setColor(inkColor);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Float(1f, 1f, w - 2.5f, h - 2.5f, h, h));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class ToonSegmentedTabs extends JPanel {
        private final List<JButton> buttons = new ArrayList<>();
        private int selectedIndex = 0;
        private ThemePalette palette = ThemePalette.LIGHT;
        private IntConsumer onChange;

        public ToonSegmentedTabs(String... items) {
            setOpaque(false);
            setLayout(new GridLayout(1, items.length, 4, 0));
            setBorder(new EmptyBorder(4, 4, 4, 4));
            for (int i = 0; i < items.length; i++) {
                final int idx = i;
                JButton btn = new JButton(items[i]) {
                    @Override
                    protected void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        ThemePalette.applyQualityHints(g2);
                        boolean active = (idx == selectedIndex);
                        int w = getWidth();
                        int h = getHeight();
                        if (active) {
                            g2.setColor(palette.ink);
                            g2.fill(new RoundRectangle2D.Float(2, 2, w - 3f, h - 3f, h, h));
                            g2.setColor(palette.skyStrong);
                            g2.fill(new RoundRectangle2D.Float(0, 0, w - 3f, h - 3f, h, h));
                            g2.setColor(palette.ink);
                            g2.setStroke(new BasicStroke(2f));
                            g2.draw(new RoundRectangle2D.Float(1f, 1f, w - 4.5f, h - 4.5f, h, h));
                            setForeground(palette.pastelInk);
                        } else {
                            setForeground(palette.textMuted);
                        }
                        g2.dispose();
                        super.paintComponent(g);
                    }
                };
                btn.setOpaque(false);
                btn.setContentAreaFilled(false);
                btn.setBorderPainted(false);
                btn.setFocusPainted(false);
                btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                btn.setFont(ThemePalette.uiFont(Font.BOLD, 12.5f));
                btn.setBorder(new EmptyBorder(7, 10, 7, 10));
                btn.addActionListener(e -> setSelectedIndex(idx, true));
                buttons.add(btn);
                add(btn);
            }
        }

        public void setOnChange(IntConsumer onChange) {
            this.onChange = onChange;
        }

        public int getSelectedIndex() {
            return selectedIndex;
        }

        public void setSelectedIndex(int index, boolean notify) {
            if (index < 0 || index >= buttons.size()) {
                return;
            }
            this.selectedIndex = index;
            repaint();
            if (notify && onChange != null) {
                onChange.accept(index);
            }
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            for (JButton b : buttons) {
                b.setEnabled(enabled);
            }
        }

        public void applyTheme(ThemePalette palette) {
            this.palette = palette;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(palette.cardSoft);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, h, h));
            g2.setColor(palette.border);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Float(1f, 1f, w - 2.5f, h - 2.5f, h, h));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class ToonToggleSwitch extends JComponent {
        private boolean selected;
        private ThemePalette palette = ThemePalette.LIGHT;
        private Consumer<Boolean> onToggle;

        public ToonToggleSwitch(boolean initial) {
            this.selected = initial;
            setPreferredSize(new Dimension(48, 28));
            setMinimumSize(new Dimension(48, 28));
            setMaximumSize(new Dimension(48, 28));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (!isEnabled()) {
                        return;
                    }
                    selected = !selected;
                    repaint();
                    if (onToggle != null) {
                        onToggle.accept(selected);
                    }
                }
            });
        }

        public boolean isSelected() {
            return selected;
        }

        public void setSelected(boolean selected) {
            this.selected = selected;
            repaint();
        }

        public void setOnToggle(Consumer<Boolean> onToggle) {
            this.onToggle = onToggle;
        }

        public void applyTheme(ThemePalette palette) {
            this.palette = palette;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int w = getWidth();
            int h = getHeight();
            Color track = !isEnabled()
                    ? palette.cardSoft
                    : (selected ? palette.mintStrong : palette.cardSoft);
            g2.setColor(track);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, h, h));
            g2.setColor(palette.ink);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Float(1f, 1f, w - 2.5f, h - 2.5f, h, h));

            int knobSize = h - 8;
            int knobX = selected ? (w - knobSize - 4) : 4;
            int knobY = 4;
            g2.setColor(Color.WHITE);
            g2.fillOval(knobX, knobY, knobSize, knobSize);
            g2.setColor(palette.ink);
            g2.drawOval(knobX, knobY, knobSize, knobSize);
            g2.dispose();
        }
    }

    public static class ToonTextField extends JTextField {
        private ThemePalette palette = ThemePalette.LIGHT;
        private boolean focused = false;

        public ToonTextField(String text) {
            super(text);
            setOpaque(false);
            setFont(ThemePalette.monoFont(Font.BOLD, 12f));
            setBorder(new EmptyBorder(6, 10, 6, 10));
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    focused = true;
                    repaint();
                }

                @Override
                public void focusLost(FocusEvent e) {
                    focused = false;
                    repaint();
                }
            });
        }

        public void applyTheme(ThemePalette palette) {
            this.palette = palette;
            setForeground(palette.textPrimary);
            setCaretColor(palette.textPrimary);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(isEnabled() ? palette.inputBg : palette.cardSoft);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, 12, 12));
            g2.setColor(focused && isEnabled() ? palette.skyStrong : palette.border);
            g2.setStroke(new BasicStroke(focused && isEnabled() ? 2.4f : 2f));
            g2.draw(new RoundRectangle2D.Float(1f, 1f, w - 2.5f, h - 2.5f, 12, 12));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class ToonProgressBar extends JComponent {
        private int percent = 0;
        private Color fillColor = new Color(56, 189, 248);
        private ThemePalette palette = ThemePalette.LIGHT;

        public ToonProgressBar(Color fillColor) {
            this.fillColor = fillColor;
            setPreferredSize(new Dimension(100, 12));
            setMinimumSize(new Dimension(40, 12));
        }

        public void setProgress(int percent, Color fillColor) {
            this.percent = Math.max(0, Math.min(100, percent));
            this.fillColor = fillColor;
            repaint();
        }

        public void applyTheme(ThemePalette palette) {
            this.palette = palette;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(Color.WHITE);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, h, h));

            if (percent > 0) {
                Shape oldClip = g2.getClip();
                g2.setClip(new RoundRectangle2D.Float(1.5f, 1.5f, w - 3f, h - 3f, h, h));
                int fillW = Math.max(4, Math.round(((w - 3f) * percent) / 100f));
                g2.setColor(fillColor);
                g2.fillRect(1, 1, fillW, h - 2);
                g2.setClip(oldClip);
            }

            g2.setColor(palette.ink);
            g2.setStroke(new BasicStroke(1.8f));
            g2.draw(new RoundRectangle2D.Float(0.9f, 0.9f, w - 1.8f, h - 1.8f, h, h));
            g2.dispose();
        }
    }

    public static class SelectableDeviceCard extends JPanel {
        private final JLabel titleLabel = new JLabel();
        private final JLabel subLabel = new JLabel();
        private final ToonPillBadge badge;
        private boolean selected;
        private ThemePalette palette = ThemePalette.LIGHT;

        public SelectableDeviceCard(String title, String subtitle, String badgeText, boolean selected, Runnable onClick) {
            this.selected = selected;
            setOpaque(false);
            setLayout(new BorderLayout(8, 2));
            setBorder(new EmptyBorder(8, 10, 10, 12));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            JPanel textStack = new JPanel(new GridLayout(2, 1, 0, 2));
            textStack.setOpaque(false);
            titleLabel.setText(title);
            titleLabel.setFont(ThemePalette.uiFont(Font.BOLD, 12.5f));
            subLabel.setText(subtitle);
            subLabel.setFont(ThemePalette.monoFont(Font.PLAIN, 11f));
            textStack.add(titleLabel);
            textStack.add(subLabel);
            add(textStack, BorderLayout.CENTER);

            badge = new ToonPillBadge(badgeText);
            JPanel rightWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 2));
            rightWrap.setOpaque(false);
            rightWrap.add(badge);
            add(rightWrap, BorderLayout.EAST);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (isEnabled() && onClick != null) {
                        onClick.run();
                    }
                }
            });
            refreshColors();
        }

        public void setSelected(boolean selected, String badgeText) {
            this.selected = selected;
            badge.setText(badgeText);
            refreshColors();
            repaint();
        }

        public void applyTheme(ThemePalette palette) {
            this.palette = palette;
            refreshColors();
            repaint();
        }

        private void refreshColors() {
            if (selected) {
                titleLabel.setForeground(palette.pastelInk);
                subLabel.setForeground(palette.pastelMuted);
                badge.setColors(palette.cardBg, palette.pastelInk, palette.ink);
            } else {
                titleLabel.setForeground(palette.textPrimary);
                subLabel.setForeground(palette.textMuted);
                badge.setColors(palette.cardSoft, palette.textPrimary, palette.border);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int off = selected ? 2 : 0;
            int w = getWidth() - 2;
            int h = getHeight() - 2;
            if (selected) {
                g2.setColor(palette.ink);
                g2.fill(new RoundRectangle2D.Float(off, off, w - 1f, h - 1f, 14, 14));
                g2.setColor(palette.skyPastel);
            } else {
                g2.setColor(palette.canvasBg);
            }
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, 14, 14));
            g2.setColor(selected ? palette.ink : palette.border);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Float(1f, 1f, w - 2.5f, h - 2.5f, 14, 14));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static void styleScrollPane(JScrollPane scrollPane, ThemePalette palette) {
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        applyScrollBarUI(scrollPane.getVerticalScrollBar(), palette);
        applyScrollBarUI(scrollPane.getHorizontalScrollBar(), palette);
    }

    private static void applyScrollBarUI(JScrollBar bar, ThemePalette palette) {
        if (bar == null) {
            return;
        }
        bar.setPreferredSize(new Dimension(7, 7));
        bar.setOpaque(false);
        bar.setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                thumbColor = palette.scrollThumb;
                trackColor = palette.cardSoft;
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return zeroButton();
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return zeroButton();
            }

            private JButton zeroButton() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }

            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle trackBounds) {
            }

            @Override
            protected void paintThumb(Graphics g, JComponent c, Rectangle thumbBounds) {
                if (thumbBounds.isEmpty() || !bar.isEnabled()) {
                    return;
                }
                Graphics2D g2 = (Graphics2D) g.create();
                ThemePalette.applyQualityHints(g2);
                g2.setColor(palette.scrollThumb);
                g2.fillRoundRect(thumbBounds.x + 1, thumbBounds.y + 1,
                        Math.max(4, thumbBounds.width - 2), Math.max(4, thumbBounds.height - 2), 6, 6);
                g2.dispose();
            }
        });
    }

    public static Image loadMascotImage(int size) {
        try (InputStream is = ModernWidgets.class.getResourceAsStream("/assets/linkbridge_mascot_q.jpg")) {
            if (is != null) {
                BufferedImage src = ImageIO.read(is);
                if (src != null) {
                    BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g2 = scaled.createGraphics();
                    ThemePalette.applyQualityHints(g2);
                    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g2.setClip(new RoundRectangle2D.Float(0, 0, size, size, size * 0.28f, size * 0.28f));
                    g2.drawImage(src, 0, 0, size, size, null);
                    g2.dispose();
                    return scaled;
                }
            }
        } catch (Exception ignored) {
        }
        BufferedImage fallback = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = fallback.createGraphics();
        ThemePalette.applyQualityHints(g2);
        g2.setColor(new Color(56, 189, 248));
        g2.fillRoundRect(0, 0, size, size, size / 3, size / 3);
        g2.dispose();
        return fallback;
    }

    public static class MascotAvatar extends JComponent {
        private final Image img;
        private ThemePalette palette = ThemePalette.LIGHT;

        public MascotAvatar(int size) {
            this.img = loadMascotImage(size);
            setPreferredSize(new Dimension(size + 2, size + 2));
            setMinimumSize(new Dimension(size + 2, size + 2));
        }

        public void applyTheme(ThemePalette palette) {
            this.palette = palette;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            ThemePalette.applyQualityHints(g2);
            int w = getWidth() - 2;
            int h = getHeight() - 2;
            g2.setColor(palette.shadow);
            g2.fill(new RoundRectangle2D.Float(2, 2, w - 1f, h - 1f, 14, 14));
            g2.setColor(palette.skyPastel);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1f, h - 1f, 14, 14));
            g2.drawImage(img, 2, 2, w - 4, h - 4, null);
            g2.setColor(palette.border);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Float(1f, 1f, w - 2.5f, h - 2.5f, 14, 14));
            g2.dispose();
        }
    }

    public static Icon createThemeIcon(boolean isDark) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                ThemePalette.applyQualityHints(g2);
                g2.setColor(new Color(30, 27, 46));
                if (isDark) {
                    int cx = x + 7;
                    int cy = y + 7;
                    g2.fillOval(cx - 3, cy - 3, 6, 6);
                    g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4.0;
                        g2.drawLine(
                                cx + (int) Math.round(Math.cos(a) * 5),
                                cy + (int) Math.round(Math.sin(a) * 5),
                                cx + (int) Math.round(Math.cos(a) * 6.8),
                                cy + (int) Math.round(Math.sin(a) * 6.8));
                    }
                } else {
                    g2.fillOval(x + 2, y + 2, 10, 10);
                    g2.setColor(new Color(237, 233, 254));
                    g2.fillOval(x + 5, y + 1, 9, 9);
                }
                g2.dispose();
            }

            @Override
            public int getIconWidth() { return 14; }

            @Override
            public int getIconHeight() { return 14; }
        };
    }

    private static Color blend(Color a, Color b, float ratio) {
        float inv = 1f - ratio;
        return new Color(
                Math.min(255, Math.round(a.getRed() * inv + b.getRed() * ratio)),
                Math.min(255, Math.round(a.getGreen() * inv + b.getGreen() * ratio)),
                Math.min(255, Math.round(a.getBlue() * inv + b.getBlue() * ratio))
        );
    }
}
