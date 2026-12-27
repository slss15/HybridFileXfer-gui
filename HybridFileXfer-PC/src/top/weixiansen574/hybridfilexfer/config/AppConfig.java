/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.config;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

public class AppConfig {
    private static final String CONFIG_DIR = ".hybridfilexfer";
    private static final String CONFIG_FILE = "config.properties";

    private final Properties props = new Properties();
    private final File file;

    private AppConfig() {
        File dir = new File(System.getProperty("user.home"), CONFIG_DIR);
        this.file = new File(dir, CONFIG_FILE);
        load();
    }

    public static AppConfig loadDefault() {
        return new AppConfig();
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (IOException ignored) {
        }
    }

    public synchronized void save() {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            props.store(writer, "HybridFileXfer PC Configuration");
        } catch (IOException ignored) {
        }
    }

    public boolean isAdbMode() {
        return !"network".equalsIgnoreCase(props.getProperty("mode", "adb"));
    }

    public void setAdbMode(boolean adbMode) {
        props.setProperty("mode", adbMode ? "adb" : "network");
    }

    public String getLastIp() {
        return props.getProperty("lastIp", "");
    }

    public void setLastIp(String ip) {
        props.setProperty("lastIp", ip == null ? "" : ip);
    }

    public String getHomeDir() {
        return props.getProperty("homeDir", "/");
    }

    public void setHomeDir(String homeDir) {
        props.setProperty("homeDir", (homeDir == null || homeDir.isEmpty()) ? "/" : homeDir);
    }

    public String getApkPath() {
        return props.getProperty("apkPath", "");
    }

    public void setApkPath(String apkPath) {
        props.setProperty("apkPath", apkPath == null ? "" : apkPath);
    }

    public boolean isAutoInstall() {
        return Boolean.parseBoolean(props.getProperty("autoInstall", "true"));
    }

    public void setAutoInstall(boolean autoInstall) {
        props.setProperty("autoInstall", Boolean.toString(autoInstall));
    }

    public boolean isAutoLaunch() {
        return Boolean.parseBoolean(props.getProperty("autoLaunch", "true"));
    }

    public void setAutoLaunch(boolean autoLaunch) {
        props.setProperty("autoLaunch", Boolean.toString(autoLaunch));
    }

    public int getWindowWidth() {
        return parseInt(props.getProperty("windowWidth"), 860);
    }

    public int getWindowHeight() {
        return parseInt(props.getProperty("windowHeight"), 700);
    }

    public void setWindowSize(int width, int height) {
        props.setProperty("windowWidth", Integer.toString(Math.max(width, 680)));
        props.setProperty("windowHeight", Integer.toString(Math.max(height, 560)));
    }

    public boolean isDarkMode() {
        return Boolean.parseBoolean(props.getProperty("darkMode", "false"));
    }

    public void setDarkMode(boolean darkMode) {
        props.setProperty("darkMode", Boolean.toString(darkMode));
    }

    private static int parseInt(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
