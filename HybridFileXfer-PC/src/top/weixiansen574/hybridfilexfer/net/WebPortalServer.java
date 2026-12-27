/**
 * This program is free software: redistribute it and/or modify it under GPLv3+.
 * See <https://www.gnu.org/licenses/> for full license details.
 */
package top.weixiansen574.hybridfilexfer.net;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import top.weixiansen574.hybridfilexfer.adb.AdbHelper;
import top.weixiansen574.hybridfilexfer.core.Utils;
import top.weixiansen574.hybridfilexfer.core.bean.Directory;
import top.weixiansen574.hybridfilexfer.core.bean.RemoteFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

public class WebPortalServer {
    public static final int DEFAULT_PORT = 5742;

    public interface PortalListener {
        void onAppReady(String phoneIp, int serverPort, String deviceName);

        void onBrowserTransfer(String message);
    }

    public static class LocalNic {
        public final String name;
        public final String ip;
        public final int score;

        public LocalNic(String name, String ip, int score) {
            this.name = name;
            this.ip = ip;
            this.score = score;
        }

        @Override
        public String toString() {
            return ip + " (" + name + ")";
        }
    }

    private HttpServer server;
    private int boundPort = DEFAULT_PORT;
    private final Supplier<String> currentPcDirSupplier;
    private final PortalListener listener;

    public WebPortalServer(Supplier<String> currentPcDirSupplier, PortalListener listener) {
        this.currentPcDirSupplier = currentPcDirSupplier;
        this.listener = listener;
    }

    public static List<LocalNic> listLocalLanIps() {
        List<LocalNic> list = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                String disp = ni.getDisplayName() != null ? ni.getDisplayName() : ni.getName();
                String lower = disp.toLowerCase();
                boolean virtual = lower.contains("virtual") || lower.contains("vmware")
                        || lower.contains("vethernet") || lower.contains("hyper-v")
                        || lower.contains("wsl") || lower.contains("docker") || lower.contains("tun");
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        int score = 0;
                        if (!virtual) score += 100;
                        if (ip.startsWith("192.168.")) score += 50;
                        else if (ip.startsWith("10.")) score += 30;
                        else if (ip.startsWith("172.")) score += 20;
                        list.add(new LocalNic(disp, ip, score));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        list.sort((a, b) -> Integer.compare(b.score, a.score));
        return list;
    }

    public synchronized int start() throws IOException {
        if (server != null) {
            return boundPort;
        }
        try {
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", DEFAULT_PORT), 32);
        } catch (IOException e) {
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", 0), 32);
        }
        boundPort = server.getAddress().getPort();
        server.setExecutor(Executors.newCachedThreadPool());

        server.createContext("/", this::handleRoot);
        server.createContext("/api/files", this::handleListFiles);
        server.createContext("/api/download", this::handleDownload);
        server.createContext("/api/upload", this::handleUpload);
        server.createContext("/api/apk", this::handleDownloadApk);
        server.createContext("/api/app-ready", this::handleAppReady);
        server.start();
        return boundPort;
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    public boolean isRunning() {
        return server != null;
    }

    public int getBoundPort() {
        return boundPort;
    }

    private void handleRoot(HttpExchange ex) throws IOException {
        if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
            sendText(ex, 405, "Method Not Allowed");
            return;
        }
        String hostHeader = ex.getRequestHeaders().getFirst("Host");
        String pcIp = hostHeader != null && hostHeader.contains(":")
                ? hostHeader.substring(0, hostHeader.lastIndexOf(':'))
                : (hostHeader != null ? hostHeader : "127.0.0.1");

        boolean hasApk = AdbHelper.findDefaultApk() != null;
        String initialDir = resolveWritableDir(currentPcDirSupplier != null ? currentPcDirSupplier.get() : "/");
        String html = buildMobilePortalHtml(pcIp, boundPort, initialDir, hasApk);
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void handleAppReady(HttpExchange ex) throws IOException {
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String phoneIp = ex.getRemoteAddress().getAddress().getHostAddress();
        int port = 5740;
        try {
            if (q.containsKey("port")) {
                port = Integer.parseInt(q.get("port"));
            }
        } catch (NumberFormatException ignored) {
        }
        String name = q.getOrDefault("name", "Android");
        sendJson(ex, 200, "{\"ok\":true}");
        if (listener != null) {
            listener.onAppReady(phoneIp, port, name);
        }
    }

    private void handleListFiles(HttpExchange ex) throws IOException {
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String reqPath = q.get("path");
        if (reqPath == null || reqPath.trim().isEmpty()) {
            reqPath = currentPcDirSupplier != null ? currentPcDirSupplier.get() : "/";
        }

        Directory dir = new Directory(reqPath, Directory.getCurrentFileSystem());
        List<RemoteFile> files;
        if ("/".equals(dir.path) && Directory.getCurrentFileSystem() == Directory.FILE_SYSTEM_WINDOWS) {
            files = new ArrayList<>();
            File[] roots = File.listRoots();
            if (roots != null) {
                for (File r : roots) {
                    files.add(new RemoteFile(r.getPath(), r.getPath(), r.lastModified(), 0L, true));
                }
            }
        } else {
            File target = new File(dir.path);
            if (!target.isDirectory()) {
                dir = new Directory(resolveWritableDir("/"), Directory.getCurrentFileSystem());
            }
            files = Utils.listRemoteFiles(dir.path);
            if (files == null) {
                files = new ArrayList<>();
            } else {
                Utils.sortFiles(files);
            }
        }

        Directory parentDir = dir.parent();
        StringBuilder sb = new StringBuilder();
        sb.append("{\"path\":\"").append(jsonEscape(dir.path)).append("\",");
        sb.append("\"parent\":\"").append(jsonEscape(parentDir != null ? parentDir.path : "")).append("\",");
        sb.append("\"items\":[");
        for (int i = 0; i < files.size(); i++) {
            RemoteFile f = files.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"name\":\"").append(jsonEscape(f.getName())).append("\",");
            sb.append("\"path\":\"").append(jsonEscape(f.getPath())).append("\",");
            sb.append("\"dir\":").append(f.isDirectory()).append(',');
            sb.append("\"size\":").append(f.getSize()).append('}');
        }
        sb.append("]}");
        sendJson(ex, 200, sb.toString());
    }

    private void handleDownload(HttpExchange ex) throws IOException {
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String path = q.get("path");
        if (path == null || path.isEmpty()) {
            sendText(ex, 400, "Missing path");
            return;
        }
        File file = new File(path);
        if (!file.isFile()) {
            sendText(ex, 404, "File not found");
            return;
        }
        streamFile(ex, file);
        if (listener != null) {
            listener.onBrowserTransfer("Browser downloaded: " + file.getName() + " (" + Utils.formatFileSize(file.length()) + ")");
        }
    }

    private void handleDownloadApk(HttpExchange ex) throws IOException {
        File apk = AdbHelper.findDefaultApk();
        if (apk == null || !apk.isFile()) {
            sendText(ex, 404, "APK not found");
            return;
        }
        streamFile(ex, apk);
        if (listener != null) {
            listener.onBrowserTransfer("Browser downloaded APK: " + apk.getName());
        }
    }

    private void handleUpload(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendText(ex, 405, "Method Not Allowed");
            return;
        }
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String rawName = q.getOrDefault("name", "upload_" + System.currentTimeMillis());
        String safeName = new File(rawName).getName().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (safeName.isEmpty()) {
            safeName = "upload_" + System.currentTimeMillis();
        }
        String dirStr = resolveWritableDir(q.get("dir"));
        File dir = new File(dirStr);
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        File outFile = new File(dir, safeName);

        long total = 0;
        byte[] buf = new byte[65536];
        try (InputStream is = ex.getRequestBody(); FileOutputStream fos = new FileOutputStream(outFile)) {
            int n;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n);
                total += n;
            }
        }
        sendJson(ex, 200, "{\"ok\":true,\"saved\":\"" + jsonEscape(outFile.getAbsolutePath()) + "\",\"size\":" + total + "}");
        if (listener != null) {
            listener.onBrowserTransfer("Browser uploaded: " + outFile.getName() + " (" + Utils.formatFileSize(total) + ") -> " + dir.getAbsolutePath());
        }
    }

    private static void streamFile(HttpExchange ex, File file) throws IOException {
        String encodedName = URLEncoder.encode(file.getName(), "UTF-8").replace("+", "%20");
        Headers headers = ex.getResponseHeaders();
        headers.set("Content-Type", "application/octet-stream");
        headers.set("Content-Disposition", "attachment; filename*=UTF-8''" + encodedName);
        ex.sendResponseHeaders(200, file.length());
        byte[] buf = new byte[65536];
        try (FileInputStream fis = new FileInputStream(file); OutputStream os = ex.getResponseBody()) {
            int n;
            while ((n = fis.read(buf)) != -1) {
                os.write(buf, 0, n);
            }
        }
    }

    private static String resolveWritableDir(String path) {
        if (path != null && !path.trim().isEmpty() && !"/".equals(path.trim())) {
            File f = new File(path.trim());
            if (f.isDirectory()) {
                return f.getAbsolutePath();
            }
        }
        File dl = new File(System.getProperty("user.home"), "Downloads");
        if (dl.isDirectory()) {
            return dl.getAbsolutePath();
        }
        return System.getProperty("user.home");
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return map;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq >= 0) {
                try {
                    String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                    String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                    map.put(k, v);
                } catch (Exception ignored) {
                }
            }
        }
        return map;
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendText(HttpExchange ex, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String jsonEscape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"':  sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:   sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String buildMobilePortalHtml(String pcIp, int port, String initialDir, boolean hasApk) {
        String deepLink = "hybridfilexfer://connect?pc=" + pcIp + "&http=" + port;
        String apkCard = hasApk
                ? "<div class='card butter'><h3>还没有安装多轨快传 App？</h3><p class='sub'>安装后支持 USB + 多路 Wi-Fi 并发满速传输与双栏文件管理。</p><a class='btn btn-butter' href='/api/apk'>下载 Android 客户端 (.apk)</a></div>"
                : "";
        return "<!DOCTYPE html><html lang='zh-CN'><head><meta charset='UTF-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1'>"
                + "<title>LinkBridge 网页快传助手</title>"
                + "<style>"
                + "body{margin:0;background:#FFF9EE;color:#1E1B2E;font-family:-apple-system,BlinkMacSystemFont,'Microsoft YaHei UI',sans-serif;padding:14px;}"
                + ".wrap{max-width:560px;margin:0 auto;display:flex;flex-direction:column;gap:14px;}"
                + ".card{background:#fff;border:2px solid #1E1B2E;border-radius:16px;padding:14px;box-shadow:3px 3px 0 #1E1B2E;}"
                + ".sky{background:#D6F0FF;}.mint{background:#DCFCE7;}.butter{background:#FEF3C7;}"
                + "h2,h3{margin:0 0 6px 0;font-size:17px;} .sub{margin:0 0 10px 0;font-size:12.5px;color:#554F6E;}"
                + ".btn{display:inline-block;text-align:center;text-decoration:none;border:2px solid #1E1B2E;border-radius:999px;padding:10px 16px;font-weight:800;font-size:14px;color:#1E1B2E;cursor:pointer;box-shadow:2px 2px 0 #1E1B2E;}"
                + ".btn-sky{background:#38BDF8;width:100%;box-sizing:border-box;} .btn-mint{background:#22C55E;color:#fff;width:100%;box-sizing:border-box;} .btn-butter{background:#FDE68A;}"
                + ".btn-sm{padding:6px 12px;font-size:12px;background:#FFF2DC;}"
                + ".row{display:flex;gap:8px;align-items:center;justify-content:space-between;}"
                + ".path{font-family:monospace;font-size:12px;background:#FFF2DC;border:1.5px solid #1E1B2E;border-radius:10px;padding:7px 10px;word-break:break-all;margin-bottom:8px;}"
                + ".list{display:flex;flex-direction:column;gap:6px;max-height:320px;overflow-y:auto;}"
                + ".item{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:9px 10px;background:#FFF9EE;border:1.5px solid #1E1B2E;border-radius:12px;text-decoration:none;color:#1E1B2E;}"
                + ".item-name{font-size:13.5px;font-weight:700;word-break:break-all;} .item-meta{font-size:11px;color:#554F6E;font-family:monospace;shrink:0;}"
                + "#up-prog{font-size:12.5px;font-weight:700;margin-top:8px;color:#1E1B2E;}"
                + "</style></head><body><div class='wrap'>"
                + "<div class='card sky'><h2>LinkBridge 无线快传</h2><p class='sub'>已连接电脑：" + pcIp + "（兼容 App 唤起与无 App 浏览器直传）</p>"
                + "<a class='btn btn-sky' href='" + deepLink + "'>已安装 App？点此一键唤起并多轨连接</a></div>"
                + "<div class='card mint'><h3>发送手机文件到电脑</h3><p class='sub'>无需 App，选择照片/视频/文件直接高速传到下方电脑目录</p>"
                + "<input id='file-input' type='file' multiple style='margin-bottom:10px;width:100%;'>"
                + "<button class='btn btn-mint' onclick='uploadFiles()'>上传到当前电脑目录</button>"
                + "<div id='up-prog'></div></div>"
                + "<div class='card'><div class='row'><h3>浏览与下载电脑文件</h3><button class='btn btn-sm' onclick='goParent()'>上一级</button></div>"
                + "<div id='cur-path' class='path'></div><div id='file-list' class='list'>加载中...</div></div>"
                + apkCard
                + "</div><script>"
                + "let curPath=" + ("\"" + jsonEscape(initialDir) + "\"") + ", parentPath='';"
                + "function fmtSize(b){if(b<1024)return b+'B';if(b<1048576)return (b/1024).toFixed(1)+'KB';if(b<1073741824)return (b/1048576).toFixed(1)+'MB';return (b/1073741824).toFixed(2)+'GB';}"
                + "async function loadDir(p){const r=await fetch('/api/files?path='+encodeURIComponent(p||''));const d=await r.json();curPath=d.path;parentPath=d.parent;document.getElementById('cur-path').textContent=curPath;"
                + "const box=document.getElementById('file-list');box.innerHTML='';"
                + "if(!d.items.length){box.innerHTML='<div class=\"sub\">当前目录为空</div>';return;}"
                + "for(const it of d.items){const a=document.createElement('a');a.className='item';if(it.dir){a.href='javascript:void(0)';a.onclick=()=>loadDir(it.path);a.innerHTML='<span class=\"item-name\">📁 '+it.name+'</span><span class=\"item-meta\">文件夹</span>';}else{a.href='/api/download?path='+encodeURIComponent(it.path);a.innerHTML='<span class=\"item-name\">📄 '+it.name+'</span><span class=\"item-meta\">'+fmtSize(it.size)+'</span>';}box.appendChild(a);}}"
                + "function goParent(){if(parentPath)loadDir(parentPath);}"
                + "async function uploadFiles(){const inp=document.getElementById('file-input');if(!inp.files.length){alert('请先选择要上传的文件');return;}const st=document.getElementById('up-prog');"
                + "for(let i=0;i<inp.files.length;i++){const f=inp.files[i];await new Promise((res,rej)=>{const xhr=new XMLHttpRequest();xhr.open('POST','/api/upload?name='+encodeURIComponent(f.name)+'&dir='+encodeURIComponent(curPath));"
                + "xhr.upload.onprogress=e=>{if(e.lengthComputable){st.textContent='正在上传 ('+(i+1)+'/'+inp.files.length+') '+f.name+' : '+Math.round(e.loaded*100/e.total)+'%';}};"
                + "xhr.onload=()=>res();xhr.onerror=()=>rej();xhr.send(f);});}"
                + "st.textContent='全部 '+inp.files.length+' 个文件上传完成！';loadDir(curPath);}"
                + "loadDir(curPath);"
                + "</script></body></html>";
    }
}
