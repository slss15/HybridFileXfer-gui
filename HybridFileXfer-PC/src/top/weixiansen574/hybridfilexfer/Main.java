/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer;

import top.weixiansen574.hybridfilexfer.adb.AdbHelper;
import top.weixiansen574.hybridfilexfer.core.Utils;
import top.weixiansen574.hybridfilexfer.core.bean.TrafficInfo;
import top.weixiansen574.hybridfilexfer.core.callback.ClientCallBack;
import top.weixiansen574.hybridfilexfer.core.callback.ConnectServerCallback;
import top.weixiansen574.hybridfilexfer.core.callback.TransferFileCallback;
import top.weixiansen574.hybridfilexfer.jdkcore.JdkHFXClient;
import top.weixiansen574.hybridfilexfer.ui.MainFrame;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public class Main {
    private static final ConnectServerCallback connectServerCallback = new ConnectServerCallback() {
        @Override
        public void onConnectingControlChannel(String address, int port) {
            Strings.printf("connecting_control_channel", address);
        }

        @Override
        public void onVersionMismatch(int localVersion, int remoteVersion) {
            Strings.printf("version_mismatch", localVersion, remoteVersion);
        }

        @Override
        public void onConnectControlFailed() {
            Strings.printf("connect_control_failed");
        }

        @Override
        public void onConnectingTransferChannel(String name, InetAddress inetAddress, InetAddress bindAddress) {
            Strings.printf("connecting_transfer_channel", name, inetAddress.getHostAddress(),
                    bindAddress == null ? "null" : bindAddress.getHostAddress());
        }

        @Override
        public void onConnectTransferChannelFailed(String name, InetAddress inetAddress, Exception e) {
            Strings.printf("connect_transfer_failed", name, inetAddress.getHostAddress(), e.toString());
        }

        @Override
        public void onOOM(int createdBuffers, int requiredBuffers, long maxMemoryMB, String osArch) {
            Strings.printf("out_of_memory", createdBuffers, requiredBuffers, maxMemoryMB);
            if (osArch != null && !osArch.contains("64")) {
                Strings.printf("java_32bit_warning");
            }
        }

        @Override
        public void onRemoteOOM() {
            Strings.printf("remote_out_of_memory");
        }

        @Override
        public void onConnectSuccess(List<String> channelNames) {
            Strings.printf("connect_success");
        }
    };

    private static final ClientCallBack clientCallBack = new ClientCallBack() {
        @Override
        public void onReceiving() {
            Strings.printf("receiving_files");
        }

        @Override
        public void onSending() {
            Strings.printf("sending_files");
        }

        @Override
        public void onExit() {
            Strings.printf("client_exit");
        }

        @Override
        public void onFileUploading(String iName, String path, long targetSize, long totalSize) {

        }

        @Override
        public void onFileDownloading(String iName, String path, long targetSize, long totalSize) {

        }

        @Override
        public void onSpeedInfo(List<TrafficInfo> trafficInfoList) {

        }

        @Override
        public void onChannelComplete(String iName, long traffic, long time) {
            Strings.printf("channel_complete", iName, time == 0 ? "∞" : Utils.formatSpeed(traffic / time * 1000));
        }

        @Override
        public void onChannelError(String iName, int errorType, String message) {
            switch (errorType) {
                case TransferFileCallback.ERROR_TYPE_EXCEPTION:
                    Strings.printf("channel_error_exception", iName, message);
                    break;
                case TransferFileCallback.ERROR_TYPE_INTERRUPT:
                    Strings.printf("channel_error_interrupt", iName);
                    break;
                case TransferFileCallback.ERROR_TYPE_READ_ERROR:
                    Strings.printf("channel_error_read", iName);
                    break;
                case TransferFileCallback.ERROR_TYPE_WRITE_ERROR:
                    Strings.printf("channel_error_write", iName);
                    break;
            }
        }

        @Override
        public void onReadFileError(String message) {
            Strings.printf("file_read_error", message);
        }

        @Override
        public void onWriteFileError(String message) {
            Strings.printf("file_write_error", message);
        }

        @Override
        public void onComplete(boolean isUpload, long traffic, long time) {
            if (isUpload) {
                Strings.printf("upload_complete", Utils.formatSpeed(traffic / time * 1000), Utils.formatTime(time), Utils.formatFileSize(traffic));
            } else {
                Strings.printf("download_complete", Utils.formatSpeed(traffic / time * 1000), Utils.formatTime(time), Utils.formatFileSize(traffic));
            }
        }

        @Override
        public void onIncomplete() {
            Strings.printf("transfer_failed");
        }
    };

    /**主函数*/
    public static void main(String[] args) throws Exception {
        // 无参数或显式指定 --gui 时启动图形界面（非无头环境）
        if (args.length == 0) {
            if (!GraphicsEnvironment.isHeadless()) {
                MainFrame.launch();
            } else {
                Strings.printf("help_pages");
            }
            return;
        }

        Map<String, String> paramMap = new HashMap<>();
        parseArguments(paramMap, args);

        if (paramMap.containsKey("--gui")) {
            MainFrame.launch();
            return;
        }

        // 打印版本号
        if (paramMap.containsKey("-v")) {
            Strings.printf("version");
            return;
        }

        // 打印帮助
        if (paramMap.containsKey("-h") || paramMap.isEmpty()) {
            Strings.printf("help_pages");
            return;
        }

        // 解析命令行参数
        final String connect = paramMap.get("-c");
        String homeDir = paramMap.get("-d");  //因为会修改为默认位置，所以不可以设置为不可变变量
        final String device = paramMap.get("-s");

        // 指定默认目录
        if (homeDir == null) {
            homeDir = "/";
        }

        // 未指定连接方式时显示 help Page
        if (connect == null || connect.isEmpty()) {
            System.err.println(Strings.get("control_chanel_null"));
            Strings.printf("see_help");
            return;
        }

        // 设置服务器地址
        final String serverAddress;
        boolean adbAutoLaunched = false;
        if (connect.equals("adb")) {
            if (!AdbHelper.isAdbAvailable()) {
                System.err.println(Strings.get("adb_not_found"));
                return;
            }
            if (!AdbHelper.isAppInstalled(device)) {
                System.out.println(Strings.get("adb_app_not_installed"));
                File apk = AdbHelper.findDefaultApk();
                if (apk != null) {
                    System.out.println(Strings.get("adb_installing_apk", apk.getAbsolutePath()));
                    if (!AdbHelper.installApk(device, apk, System.out::println)) {
                        System.err.println(Strings.get("adb_install_failed"));
                        return;
                    }
                    System.out.println(Strings.get("adb_install_success"));
                } else {
                    System.err.println(Strings.get("adb_apk_not_found"));
                    return;
                }
            }
            System.out.println(Strings.get("adb_launching_app"));
            adbAutoLaunched = AdbHelper.launchApp(device, true, System.out::println);

            if (executeAdbForwardCommand(5740, device)) {
                System.out.println(Strings.get("adb_forward_succeed"));
                serverAddress = "127.0.0.1";
            } else {
                return;
            }
        } else {
            serverAddress = connect;
        }

        JdkHFXClient hfxClient = new JdkHFXClient(serverAddress, 5740, homeDir);
        if (connectClient(hfxClient, adbAutoLaunched)) {
            hfxClient.start(clientCallBack);
        }
    }

    /**
     * 将所有命令行标签转化为 String 键值对
     * @param paramMap 参数键值对
     * @param args 所有命令行参数
     * @author nlsdt 2025-7-15
     */
    private static void parseArguments(Map<String, String> paramMap, String[] args) {
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];

            if (arg.startsWith("-")) {


                String value = null;
                String key = arg;

                // 有等号拆为键值对
                if (arg.contains("=")) {
                    final int eqPos = arg.indexOf('=');
                    if (eqPos < arg.length() - 1) {
                        value = arg.substring(eqPos + 1);
                    }
                    key = arg.substring(0, eqPos);
                }   // 无等号获取下一个参数为值，跳过下一个参数
                else if (i + 1 < args.length && !args[i + 1].startsWith("-")) {
                    value = args[i + 1];
                    i++;
                }

                // 长参数短参数转换

                switch (key){
                    case "--connect":       key = "-c"; break;
                    case "--switch-device": key = "-s"; break;
                    case "--dir":           key = "-d"; break;
                    case "--help":          key = "-h"; break;
                    case "--version":       key = "-v"; break;
                    case "--gui":           break;
                    case "-g":              key = "--gui"; break;
                    case "-c":
                    case "-s":
                    case "-d":
                    case "-h":
                    case "-v":
                        break;
                    default: // 非法参数处理
                        if (arg.startsWith("-")) {
                            Strings.printf("unknown_option", key);
                        } else {
                            Strings.printf("invalid_argument", key);
                        }
                        Strings.printf("see_help");
                        System.exit(1);
                }
                paramMap.put(key, value);
            }
        }
    }

    private static boolean connectClient(JdkHFXClient hfxClient, boolean allowRetry) throws Exception {
        int maxAttempts = allowRetry ? 12 : 1;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            AtomicBoolean controlFailed = new AtomicBoolean(false);
            AtomicBoolean fatalError = new AtomicBoolean(false);
            int currentAttempt = attempt;

            ConnectServerCallback callback = new ConnectServerCallback() {
                @Override
                public void onConnectingControlChannel(String address, int port) {
                    if (currentAttempt == 1) {
                        connectServerCallback.onConnectingControlChannel(address, port);
                    }
                }

                @Override
                public void onVersionMismatch(int localVersion, int remoteVersion) {
                    fatalError.set(true);
                    connectServerCallback.onVersionMismatch(localVersion, remoteVersion);
                }

                @Override
                public void onConnectControlFailed() {
                    controlFailed.set(true);
                    if (currentAttempt == maxAttempts) {
                        connectServerCallback.onConnectControlFailed();
                    }
                }

                @Override
                public void onConnectingTransferChannel(String name, InetAddress inetAddress, InetAddress bindAddress) {
                    connectServerCallback.onConnectingTransferChannel(name, inetAddress, bindAddress);
                }

                @Override
                public void onConnectTransferChannelFailed(String name, InetAddress inetAddress, Exception e) {
                    connectServerCallback.onConnectTransferChannelFailed(name, inetAddress, e);
                }

                @Override
                public void onOOM(int createdBuffers, int requiredBuffers, long maxMemoryMB, String osArch) {
                    fatalError.set(true);
                    connectServerCallback.onOOM(createdBuffers, requiredBuffers, maxMemoryMB, osArch);
                }

                @Override
                public void onRemoteOOM() {
                    fatalError.set(true);
                    connectServerCallback.onRemoteOOM();
                }

                @Override
                public void onConnectSuccess(List<String> channelNames) {
                    connectServerCallback.onConnectSuccess(channelNames);
                }
            };

            if (hfxClient.connect(callback)) {
                return true;
            }
            if (fatalError.get() || !controlFailed.get() || attempt == maxAttempts) {
                return false;
            }
            if (attempt == 1) {
                System.out.println(Strings.get("adb_waiting_server"));
            }
            Thread.sleep(800);
        }
        return false;
    }

    public static boolean executeAdbForwardCommand(int port, String device) {
        try {
            return AdbHelper.forwardPort(device, port, System.out::println);
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

}
