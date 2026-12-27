/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.adb;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class AdbHelper {
    public static final String ANDROID_PACKAGE = "top.weixiansen574.hybridfilexfer";
    public static final String ANDROID_MAIN_ACTIVITY = ANDROID_PACKAGE + "/.MainActivity";

    public static class AdbDevice {
        public final String id;
        public final String state;
        public final String name;

        public AdbDevice(String id, String state, String name) {
            this.id = id;
            this.state = state;
            this.name = name;
        }

        public boolean isOnline() {
            return "device".equals(state);
        }

        @Override
        public String toString() {
            if (name != null && !name.isEmpty()) {
                return id + " (" + name + ")" + (isOnline() ? "" : " [" + state + "]");
            }
            return id + (isOnline() ? "" : " [" + state + "]");
        }
    }

    public static class CommandResult {
        public final int exitCode;
        public final String output;

        public CommandResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }

    public static String resolveAdbExecutable() {
        File baseDir = getBaseDir();
        File userDir = new File(System.getProperty("user.dir"));
        String os = System.getProperty("os.name", "").toLowerCase();
        String localName = os.contains("win") ? "adb.exe" : "adb";

        File[] candidates = new File[]{
                new File(new File(baseDir, "adb"), localName),
                new File(baseDir, localName),
                new File(new File(userDir, "adb"), localName),
                new File(userDir, localName)
        };
        for (File candidate : candidates) {
            if (candidate.isFile()) {
                return candidate.getAbsolutePath();
            }
        }
        return "adb";
    }

    public static File getBaseDir() {
        try {
            File location = new File(AdbHelper.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (location.isFile()) {
                return location.getParentFile();
            }
            return location;
        } catch (URISyntaxException | SecurityException e) {
            return new File(System.getProperty("user.dir"));
        }
    }

    public static boolean isAdbAvailable() {
        try {
            CommandResult result = runCommand(null, resolveAdbExecutable(), "version");
            return result.exitCode == 0;
        } catch (IOException | InterruptedException e) {
            return false;
        }
    }

    public static List<AdbDevice> listDevices() throws IOException, InterruptedException {
        String adb = resolveAdbExecutable();
        CommandResult result = runCommand(null, adb, "devices", "-l");
        List<AdbDevice> devices = new ArrayList<>();
        if (result.exitCode != 0) {
            return devices;
        }
        String[] lines = result.output.split("\\r?\\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("List of devices")) {
                continue;
            }
            String[] parts = line.split("\\s+");
            if (parts.length < 2) {
                continue;
            }
            String id = parts[0];
            String state = parts[1];
            String model = extractTokenValue(parts, "model:");
            if ("device".equals(state)) {
                String deviceName = queryDeviceName(adb, id);
                if (deviceName != null && !deviceName.isEmpty() && !"null".equals(deviceName)) {
                    model = deviceName;
                }
            }
            devices.add(new AdbDevice(id, state, model));
        }
        return devices;
    }

    private static String extractTokenValue(String[] parts, String prefix) {
        for (String part : parts) {
            if (part.startsWith(prefix)) {
                return part.substring(prefix.length()).replace('_', ' ');
            }
        }
        return "";
    }

    private static String queryDeviceName(String adb, String deviceId) {
        try {
            CommandResult res = runCommand(null, adb, "-s", deviceId, "shell", "settings", "get", "global", "device_name");
            if (res.exitCode == 0) {
                String trimmed = res.output.trim();
                if (!trimmed.isEmpty() && !"null".equals(trimmed)) {
                    return trimmed;
                }
            }
        } catch (IOException | InterruptedException ignored) {
        }
        return "";
    }

    public static boolean isAppInstalled(String deviceId) throws IOException, InterruptedException {
        List<String> cmd = buildBaseAdbCommand(deviceId);
        cmd.add("shell");
        cmd.add("pm");
        cmd.add("path");
        cmd.add(ANDROID_PACKAGE);
        CommandResult result = runCommand(null, cmd.toArray(new String[0]));
        return result.exitCode == 0 && result.output.contains("package:");
    }

    public static int getInstalledVersionCode(String deviceId) throws IOException, InterruptedException {
        List<String> cmd = buildBaseAdbCommand(deviceId);
        cmd.add("shell");
        cmd.add("dumpsys");
        cmd.add("package");
        cmd.add(ANDROID_PACKAGE);
        CommandResult result = runCommand(null, cmd.toArray(new String[0]));
        if (result.exitCode != 0) {
            return -1;
        }
        for (String line : result.output.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("versionCode=")) {
                String after = trimmed.substring("versionCode=".length());
                int space = after.indexOf(' ');
                String num = space > 0 ? after.substring(0, space) : after;
                try {
                    return Integer.parseInt(num.trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1;
    }

    public static File findDefaultApk() {
        List<File> searchDirs = new ArrayList<>();
        File baseDir = getBaseDir();
        searchDirs.add(baseDir);
        searchDirs.add(new File(baseDir, "apk"));
        File userDir = new File(System.getProperty("user.dir"));
        if (!userDir.equals(baseDir)) {
            searchDirs.add(userDir);
            searchDirs.add(new File(userDir, "apk"));
        }
        searchDirs.add(new File(userDir, "HybridFileXfer-Android/app/build/outputs/apk/release"));
        searchDirs.add(new File(userDir, "HybridFileXfer-Android/app/build/outputs/apk/debug"));
        searchDirs.add(new File(userDir, "../HybridFileXfer-Android/app/build/outputs/apk/release"));
        searchDirs.add(new File(userDir, "../HybridFileXfer-Android/app/build/outputs/apk/debug"));

        for (File dir : searchDirs) {
            if (!dir.isDirectory()) {
                continue;
            }
            File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".apk"));
            if (files != null && files.length > 0) {
                for (File f : files) {
                    if (f.getName().toLowerCase().contains("hybridfilexfer")) {
                        return f;
                    }
                }
                return files[0];
            }
        }
        return null;
    }

    public static boolean installApk(String deviceId, File apkFile, Consumer<String> logger)
            throws IOException, InterruptedException {
        if (apkFile == null || !apkFile.isFile()) {
            return false;
        }
        List<String> cmd = buildBaseAdbCommand(deviceId);
        cmd.add("install");
        cmd.add("-r");
        cmd.add("-g");
        cmd.add(apkFile.getAbsolutePath());
        CommandResult result = runCommand(logger, cmd.toArray(new String[0]));
        if (result.exitCode != 0) {
            return false;
        }

        // Best-effort grant MANAGE_EXTERNAL_STORAGE on Android 11+
        List<String> appopsCmd = buildBaseAdbCommand(deviceId);
        appopsCmd.add("shell");
        appopsCmd.add("appops");
        appopsCmd.add("set");
        appopsCmd.add(ANDROID_PACKAGE);
        appopsCmd.add("MANAGE_EXTERNAL_STORAGE");
        appopsCmd.add("allow");
        try {
            runCommand(null, appopsCmd.toArray(new String[0]));
        } catch (IOException | InterruptedException ignored) {
        }
        return true;
    }

    public static boolean launchApp(String deviceId, boolean autoStart, Consumer<String> logger)
            throws IOException, InterruptedException {
        List<String> cmd = buildBaseAdbCommand(deviceId);
        cmd.add("shell");
        cmd.add("am");
        cmd.add("start");
        cmd.add("-n");
        cmd.add(ANDROID_MAIN_ACTIVITY);
        cmd.add("--activity-single-top");
        if (autoStart) {
            cmd.add("--ez");
            cmd.add("auto_start");
            cmd.add("true");
        }
        CommandResult result = runCommand(logger, cmd.toArray(new String[0]));
        return result.exitCode == 0 && !result.output.contains("Error:");
    }

    public static boolean forwardPort(String deviceId, int port, Consumer<String> logger)
            throws IOException, InterruptedException {
        List<String> cmd = buildBaseAdbCommand(deviceId);
        cmd.add("forward");
        cmd.add("tcp:" + port);
        cmd.add("tcp:" + port);
        CommandResult result = runCommand(logger, cmd.toArray(new String[0]));
        return result.exitCode == 0;
    }

    private static List<String> buildBaseAdbCommand(String deviceId) {
        List<String> cmd = new ArrayList<>();
        cmd.add(resolveAdbExecutable());
        if (deviceId != null && !deviceId.trim().isEmpty()) {
            cmd.add("-s");
            cmd.add(deviceId.trim());
        }
        return cmd;
    }

    public static CommandResult runCommand(Consumer<String> logger, String... command)
            throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(getBaseDir());
        pb.redirectErrorStream(true);
        Process process = pb.start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append('\n');
                if (logger != null && !line.trim().isEmpty()) {
                    logger.accept("adb: " + line);
                }
            }
        }
        int exitCode = process.waitFor();
        return new CommandResult(exitCode, output.toString());
    }
}
