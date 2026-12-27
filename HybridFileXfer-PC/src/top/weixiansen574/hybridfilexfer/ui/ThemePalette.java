/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.ui;

import java.awt.*;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class ThemePalette {
    public final boolean dark;

    // Surfaces
    public final Color canvasBg;
    public final Color sidebarBg;
    public final Color cardBg;
    public final Color cardSoft;

    // Outlines & Shadows
    public final Color ink;
    public final Color border;
    public final Color shadow;

    // Text
    public final Color textPrimary;
    public final Color textMuted;
    public final Color pastelInk;
    public final Color pastelMuted;

    // Pastel & Strong accents (shared across Q-cute day/night cards for crisp cartoon pop)
    public final Color skyPastel;
    public final Color skyStrong;
    public final Color berryPastel;
    public final Color berryStrong;
    public final Color butterPastel;
    public final Color butterStrong;
    public final Color mintPastel;
    public final Color mintStrong;
    public final Color lavenderPastel;
    public final Color lavenderStrong;

    // Inputs & Logs
    public final Color inputBg;
    public final Color logBg;
    public final Color scrollThumb;

    public static final Color[] CHANNEL_COLORS = new Color[]{
            new Color(56, 189, 248),  // sky-strong
            new Color(139, 92, 246),  // lavender-strong
            new Color(34, 197, 94),   // mint-strong
            new Color(245, 158, 11),  // butter-strong
            new Color(251, 113, 133)  // berry-strong
    };

    private static final String UI_FONT_NAME = pickAvailableFont(
            "Microsoft YaHei UI", "PingFang SC", "Noto Sans CJK SC", Font.SANS_SERIF);
    private static final String MONO_FONT_NAME = Font.MONOSPACED;

    public static final ThemePalette LIGHT = new ThemePalette(
            false,
            new Color(255, 249, 238), // #FFF9EE cream
            new Color(255, 242, 220), // #FFF2DC cream-soft
            new Color(255, 255, 255), // #FFFFFF cream-card
            new Color(255, 242, 220), // #FFF2DC cream-soft
            new Color(30, 27, 46),    // #1E1B2E ink
            new Color(30, 27, 46),    // #1E1B2E border
            new Color(30, 27, 46),    // #1E1B2E toon shadow
            new Color(30, 27, 46),    // textPrimary
            new Color(85, 79, 110),   // #554F6E ink-muted
            new Color(255, 255, 255), // inputBg
            new Color(255, 242, 220), // logBg
            new Color(199, 191, 224)  // scrollThumb
    );

    public static final ThemePalette DARK = new ThemePalette(
            true,
            new Color(31, 27, 46),    // #1F1B2E night-bg
            new Color(54, 48, 79),    // #36304F night-soft
            new Color(43, 38, 64),    // #2B2640 night-card
            new Color(54, 48, 79),    // #36304F night-soft
            new Color(30, 27, 46),    // #1E1B2E ink
            new Color(255, 248, 238), // #FFF8EE night-ink border
            new Color(13, 11, 20),    // #0D0B14 toon-dark shadow
            new Color(255, 248, 238), // #FFF8EE night-ink
            new Color(199, 191, 224), // #C7BFE0 night-muted
            new Color(31, 27, 46),    // inputBg
            new Color(31, 27, 46),    // logBg
            new Color(108, 97, 148)   // scrollThumb
    );

    private ThemePalette(
            boolean dark,
            Color canvasBg, Color sidebarBg, Color cardBg, Color cardSoft,
            Color ink, Color border, Color shadow,
            Color textPrimary, Color textMuted,
            Color inputBg, Color logBg, Color scrollThumb) {
        this.dark = dark;
        this.canvasBg = canvasBg;
        this.sidebarBg = sidebarBg;
        this.cardBg = cardBg;
        this.cardSoft = cardSoft;
        this.ink = ink;
        this.border = border;
        this.shadow = shadow;
        this.textPrimary = textPrimary;
        this.textMuted = textMuted;
        this.pastelInk = new Color(30, 27, 46);
        this.pastelMuted = new Color(85, 79, 110);

        this.skyPastel = new Color(214, 240, 255);      // #D6F0FF
        this.skyStrong = new Color(56, 189, 248);       // #38BDF8
        this.berryPastel = new Color(255, 226, 236);    // #FFE2EC
        this.berryStrong = new Color(251, 113, 133);    // #FB7185
        this.butterPastel = new Color(254, 243, 199);   // #FEF3C7
        this.butterStrong = new Color(245, 158, 11);    // #F59E0B
        this.mintPastel = new Color(220, 252, 231);     // #DCFCE7
        this.mintStrong = new Color(34, 197, 94);       // #22C55E
        this.lavenderPastel = new Color(237, 233, 254); // #EDE9FE
        this.lavenderStrong = new Color(139, 92, 246);  // #8B5CF6

        this.inputBg = inputBg;
        this.logBg = logBg;
        this.scrollThumb = scrollThumb;
    }

    public static ThemePalette of(boolean dark) {
        return dark ? DARK : LIGHT;
    }

    public static Font uiFont(int style, float size) {
        return new Font(UI_FONT_NAME, style, Math.round(size)).deriveFont(size);
    }

    public static Font monoFont(int style, float size) {
        return new Font(MONO_FONT_NAME, style, Math.round(size)).deriveFont(size);
    }

    public static void applyQualityHints(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static String pickAvailableFont(String... candidates) {
        try {
            String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
            Set<String> set = new HashSet<>(Arrays.asList(available));
            for (String c : candidates) {
                if (set.contains(c)) {
                    return c;
                }
            }
        } catch (Throwable ignored) {
        }
        return candidates[candidates.length - 1];
    }
}
