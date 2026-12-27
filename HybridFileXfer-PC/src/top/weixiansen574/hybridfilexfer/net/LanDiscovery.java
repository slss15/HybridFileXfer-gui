/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.net;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LanDiscovery {
    public static final int DISCOVERY_PORT = 5741;
    public static final String REQUEST_MAGIC = "HFX_DISCOVER";
    public static final String RESPONSE_PREFIX = "HFX_SERVER|";

    public static class DiscoveredServer {
        public final String deviceName;
        public final String ip;
        public final int port;
        public final int versionCode;

        public DiscoveredServer(String deviceName, String ip, int port, int versionCode) {
            this.deviceName = deviceName;
            this.ip = ip;
            this.port = port;
            this.versionCode = versionCode;
        }

        @Override
        public String toString() {
            return deviceName + " (" + ip + ")";
        }
    }

    public static List<DiscoveredServer> discover(int timeoutMs) {
        Map<String, DiscoveredServer> found = new LinkedHashMap<>();
        byte[] reqBytes = REQUEST_MAGIC.getBytes(StandardCharsets.UTF_8);

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            socket.setSoTimeout(250);

            sendBroadcastPackets(socket, reqBytes);

            long deadline = System.currentTimeMillis() + timeoutMs;
            byte[] buf = new byte[512];
            while (System.currentTimeMillis() < deadline) {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(packet);
                } catch (SocketTimeoutException e) {
                    continue;
                }
                String msg = new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8).trim();
                if (!msg.startsWith(RESPONSE_PREFIX)) {
                    continue;
                }
                String[] parts = msg.split("\\|", -1);
                String name = parts.length > 1 && !parts[1].isEmpty() ? parts[1] : "Android";
                int port = parts.length > 2 ? parseInt(parts[2], 5740) : 5740;
                int ver = parts.length > 3 ? parseInt(parts[3], 0) : 0;
                String ip = packet.getAddress().getHostAddress();
                found.putIfAbsent(ip, new DiscoveredServer(name, ip, port, ver));
            }
        } catch (IOException ignored) {
        }

        return new ArrayList<>(found.values());
    }

    private static void sendBroadcastPackets(DatagramSocket socket, byte[] reqBytes) {
        try {
            socket.send(new DatagramPacket(reqBytes, reqBytes.length, InetAddress.getByName("255.255.255.255"), DISCOVERY_PORT));
        } catch (IOException ignored) {
        }
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress broadcast = ia.getBroadcast();
                    if (broadcast != null) {
                        try {
                            socket.send(new DatagramPacket(reqBytes, reqBytes.length, broadcast, DISCOVERY_PORT));
                        } catch (IOException ignored) {
                        }
                    }
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static int parseInt(String val, int fallback) {
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
