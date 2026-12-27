# 多轨快传 · LinkBridge（HybridFileXfer GUI 增强版）

> 基于 [weixiansen574/HybridFileXfer](https://github.com/weixiansen574/HybridFileXfer) 二次开发与重构：保留底层**多网卡并发 + 零拷贝 DirectBuffer** 高速传输引擎，全面新增 **LinkBridge 电脑端 Q 版桌面 GUI**、**电脑 <-> 手机左右双栏文件管理器**、**ADB 自动安装/升级与唤起服务**、**局域网二维码直连（兼容有 App 与无 App 浏览器）**、**Android 端 Q 版 UI 改版** 及 **GitHub Actions 全平台云端打包**。

- **USB 2.0 + Wi-Fi 6（千兆网口）**：可达 **150 MB/s**（约 40 + 110 MB/s）
- **USB 2.0 + Wi-Fi 6 5GHz (160MHz) + 2.4GHz (40MHz)**：可达 **200+ MB/s**

---

## 核心特性

### 1. 电脑端图形界面（LinkBridge 传输小助手）
- **Q 版卡通工作台 + 日/夜间双主题**：奶油糖果日间主题与暗夜紫夜间主题一键切换，支持记住连接模式、上次 IP、本地目录、APK 路径、自动化开关与窗口尺寸（保存于 `~/.hybridfilexfer/config.properties`）。
- **左右双栏文件管理器（电脑 <-> 手机双向互传）**：
  - **左栏（电脑端）**：浏览盘符/目录、快捷跳转（盘符 / 桌面 / 下载 / 打开目录）、多选、双击进目录、新建/删除文件夹，点击 **「发送到手机 ->」** 发送到手机当前目录；也支持直接从资源管理器拖放文件到右栏发送。
  - **右栏（手机端）**：基于协议 `v301` 独立控制通道（继承手机端 Shizuku 正常 / ROOT / ADB 权限），快捷跳转（内部存储 / `Download` / `DCIM` / `Pictures`）、新建/删除，点击 **「<- 接收到电脑」** 下载到电脑当前目录。
- **多通道容错与实时遥测**：
  - 辅助传输通道连接超时（3 秒）或失败时自动跳过并展示容错横幅，只要至少一条通道可用即可继续传输。
  - 实时统计**合并总速率**、**峰值速率**、**本次累计传输量**、**各通道速率与负载占比**、**单文件传输进度**，支持按「全部 / ADB 与连接 / 文件传输」过滤运行日志。

### 2. ADB 模式全自动连接
- 自动枚举在线 ADB 设备并读取设备名称。
- **自动检测安装/升级 APK**：若手机端未安装或版本低于当前协议版本 `301`，自动查找本地 APK（或使用用户指定路径）执行 `adb install -r -g`，并尝试自动授予 `MANAGE_EXTERNAL_STORAGE` 权限。
- **自动唤起 App 并开启服务**：通过 ADB 传入 `auto_start=true` 启动手机端 `MainActivity` 自动开启服务端，完成 `5740` 端口转发后自动轮询重连直到就绪。

### 3. 局域网直连：UDP 自动发现 + 二维码双兼容（App / 浏览器）
- **UDP 自动发现**：手机端等待连接时在 UDP `5741` 端口响应广播，电脑端点击 **「扫描局域网」** 即可自动列出在线手机端。
- **二维码直连（`5742` 端口内置网页服务）**：电脑端切换至「局域网直连」后自动生成局域网二维码（支持多网卡 IP 切换与放大弹窗）：
  - **手机无 App（纯浏览器直传）**：任意手机浏览器/相机扫码即可在网页中上传手机文件到电脑当前目录、浏览并下载电脑文件，或一键下载安装 Android `.apk`。
  - **手机有 App（一键唤起多轨连接）**：点击网页顶部的深链按钮（`hybridfilexfer://connect`），自动唤起手机端开启多通道服务并回调 `/api/app-ready` 通知电脑端，电脑端随之自动建立 `v301` 多通道连接。

### 4. Android 端 Q 版 UI 改版
- 重写主界面与传输列表视觉风格（奶油/暗夜紫卡片、2dp 描边、状态胶囊、独立网卡绑定输入框，修复暗黑模式下加载文案对比度问题），并同步支持 `hybridfilexfer://connect` 深链与 `auto_start` 自动启服。

---

## 目录结构

```text
HybridFileXfer-gui/
├── .github/workflows/build.yml        # GitHub Actions 云端打包（Android + Win + Linux + Release）
├── HybridFileXfer-Android/            # Android 端工程（Gradle / AGP 8.1.3，协议 v301）
├── HybridFileXfer-PC/                 # 电脑端 Java 工程（JDK 8+ 兼容编译）
│   ├── src/
│   │   ├── assets/                    # 内置 Q 版吉祥物图标资源
│   │   ├── messages_*.properties      # 多语言资源（zh_CN / en / zh_TW / ja / ko）
│   │   └── top/weixiansen574/hybridfilexfer/
│   │       ├── adb/                   # AdbHelper（设备发现、APK 安装/升级、唤起、转发）
│   │       ├── config/                # AppConfig（本地配置与主题持久化）
│   │       ├── core/                  # 多通道核心传输与双向控制协议（v301）
│   │       ├── jdkcore/               # PC 端 NIO FileChannel 读写实现
│   │       ├── net/                   # LanDiscovery、QrCodeGenerator、WebPortalServer
│   │       └── ui/                    # MainFrame、DualPaneFileManagerPanel、TelemetryPanel 等
│   ├── adb/                           # Windows adb.exe 及依赖库
│   ├── legacy/                        # 旧版 C 语言启动器存档
│   ├── build.ps1                      # 一键编译 JAR / jpackage 免 Java 独立包脚本
│   ├── start-gui.bat                  # Windows 一键启动 GUI（失败时暂停显示报错）
│   ├── HybridFileXferLauncher.exe     # Windows Native AOT 启动器
│   └── HybridFileXfer.jar             # 开箱即用的电脑端可执行 JAR（GUI + CLI）
├── HybridFileXferLauncher/            # .NET 启动器源码
├── script/                            # 命令行快捷脚本（ADB / 网络 / 手机对传转发）
└── docs/
    ├── images/                        # 测速与功能截图
    └── stitch/                        # Stitch UI 设计稿与资源
```

---

## 快速开始

### 方式一：直接下载 / 使用预设产物
1. 前往仓库 [Actions](https://github.com/slss15/HybridFileXfer-gui/actions) 或 [Releases](https://github.com/slss15/HybridFileXfer-gui/releases) 下载对应平台打包产物：
   - **Windows 免 Java 独立版**：`HybridFileXfer-PC-Windows-Standalone.zip`（解压后直接运行，内置精简 JRE 与 `adb`）
   - **Windows 便携版**：`HybridFileXfer-PC-Windows-Portable.zip`（需本机 Java 8+）
   - **Linux x64 版**：`HybridFileXfer-PC-Linux-x64.tar.gz`
   - **Android 客户端**：`HybridFileXfer-Android-debug.apk` / `HybridFileXfer-Android-release-unsigned.apk`
2. 仓库内 `HybridFileXfer-PC/` 也自带已编译好的 [HybridFileXfer.jar](HybridFileXfer-PC/HybridFileXfer.jar)，在已安装 Java 8+ 的电脑上可直接双击 [start-gui.bat](HybridFileXfer-PC/start-gui.bat) 或 [HybridFileXferLauncher.exe](HybridFileXfer-PC/HybridFileXferLauncher.exe) 启动；Linux/macOS 可运行：
   ```bash
   java -Dfile.encoding=UTF-8 -jar HybridFileXfer-PC/HybridFileXfer.jar
   ```

> **提示**：由于新增了电脑端主动控制通道（协议版本 `301`）、`auto_start`、深链唤起和 UDP 自动发现，请确保手机端安装本仓库编译的新版 APK（ADB 模式下开启「未安装时自动安装 APK」时，检测到旧版本也会自动提示升级覆盖安装）。

### 方式二：从源码编译打包

**电脑端（Windows PowerShell）**
```powershell
# 编译并生成 HybridFileXfer.jar（目标字节码 Java 8，兼容 JDK 8~21）
powershell -ExecutionPolicy Bypass -File HybridFileXfer-PC\build.ps1

# 使用 JDK 17+ jpackage 打包免 Java 环境的独立应用目录（输出至 HybridFileXfer-PC\dist\）
powershell -ExecutionPolicy Bypass -File HybridFileXfer-PC\build.ps1 -PackageApp
```

**Android 端**
```bash
cd HybridFileXfer-Android
./gradlew assembleDebug
```
编译产物位于 `HybridFileXfer-Android/app/build/outputs/apk/debug/app-debug.apk`，电脑端会自动识别该路径用于 ADB 安装/升级。

**云端 CI 自动打包**
- 推送到 `main` 分支或在 GitHub Actions 手动触发，会自动构建 Android APK、Windows 便携版/独立版及 Linux 包。
- 推送 `v*` 标签（如 `git tag v3.1.0 && git push origin v3.1.0`）会自动创建 GitHub Release 并附带全平台安装包。

---

## 进阶使用与命令行兼容

### 手机端工作模式（Shizuku）
- **正常模式**：访问常规内部存储目录。
- **ADB 模式**：依靠 Shizuku（ADB 授权），可访问部分外置存储目录。
- **ROOT 模式**：依靠 Shizuku（ROOT 授权），可访问 `/data` 及 `~/Android/data/` 等受限目录。

### 多网卡与传输技巧
- **选择网卡**：支持 Wi-Fi、双 WLAN 加速辅助 Wi-Fi、热点、USB 网络共享、物理以太网口；请勿勾选 VPN 的 TUN 虚拟网卡。若部分辅助网卡不可达，新版客户端会自动容错跳过。
- **双 Wi-Fi 并发**：开启手机双 WLAN 加速同时连接 5GHz + 2.4GHz 后刷新网卡列表即可叠加带宽。
- **双千兆有线分流**：电脑插双网线接入同一路由时，可在手机端为对应通道填写「对方指定网卡 IP」实现物理网卡分流。
- **手机对传**：手机端右上角支持连接另一台手机的服务端；双手机接入电脑通过 `script/USB-forward.bat`（或 `USB-forward_中文.bat` / `USB-forward.sh`）可执行 `forward + reverse` 走 USB 通道对传。

### 命令行参数（向后兼容）
无参或 `-g` / `--gui` 启动图形界面；传入 `-c` 则以命令行模式运行：
```bash
java -jar HybridFileXfer.jar                    # 启动 GUI
java -jar HybridFileXfer.jar -c adb             # ADB 命令行连接（支持自动安装/唤起）
java -jar HybridFileXfer.jar -c adb -s <设备ID>  # 指定 ADB 设备
java -jar HybridFileXfer.jar -c 192.168.1.114 -d D:\Transfer\Files
```

---

## 速度测试与原项目参考截图

![PixPin_2024-04-15_20-42-19](docs/images/PixPin_2024-04-15_20-42-19.png)
![PixPin_2024-04-15_20-45-49](docs/images/PixPin_2024-04-15_20-45-49.png)

<details>
<summary>原版手机端连接与双排传输截图</summary>

| 选择模式与网卡 | 电脑连接 | 手机端双排文件管理 |
| :---: | :---: | :---: |
| ![模式](docs/images/Screenshot_2024-10-13-13-21-20-325_top.weixiansen574.hybridfilexfer.jpg) | ![连接](docs/images/Screenshot_2024-10-13-13-20-59-747_top.weixiansen574.hybridfilexfer.jpg) | ![传输](docs/images/Screenshot_2024-10-13-13-59-51-358_top.weixiansen574.hybridfilexfer.jpg) |

</details>

---

## 传输原理

发送方采用单读文件线程 + 多网络发送线程，将文件切分为 1MB 分块入队并由多张网卡并发发送；接收方采用多网络接收线程 + 单写文件线程，按递增块索引顺序合并写入磁盘，兼顾多路并发带宽与顺序落盘效率。

---

## 上游致谢与许可证

- 上游原项目：[weixiansen574/HybridFileXfer](https://github.com/weixiansen574/HybridFileXfer)（[赞助名单](./赞助名单.md)）
- 本项目整体基于 **GNU General Public License v3.0 (GPL-3.0)** 开源，详见 [LICENSE.txt](./LICENSE.txt)。
- 所含 Dragonwell JDK 相关分发遵循 **GPL-2.0 with Classpath Exception**。
