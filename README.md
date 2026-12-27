# 多轨快传（HybridFileXfer · 电脑端 GUI 增强版）

多轨快传（原双轨快传），一个可以同时使用 **USB (ADB)** 和 **多张 Wi-Fi / 以太网卡** 并发传输文件的高速跨平台传输工具，充分榨干手机与电脑的一切可用 IO 通道。

- USB 2.0 + Wi-Fi 6（千兆网口）可跑到 **150 MB/s**（约 40 + 110 MB/s）
- USB 2.0 + Wi-Fi 6 5GHz (160MHz) + 2.4GHz (40MHz) 可跑到 **200+ MB/s**

> 本分支在原项目基础上新增了 **LinkBridge 电脑端图形界面（Q版桌面端）**、**左右双栏文件管理器（电脑 <-> 手机双向互传）**、**ADB 一键自动安装/升级/唤起服务**、**局域网自动发现** 以及 **多通道容错保护**。

---

## 新增特性（电脑端 GUI & 自动化）

1. **电脑端图形界面（LinkBridge 传输小助手）**
   - 内置日间（奶油糖果）/ 夜间（暗夜紫）双主题切换，自动持久化保存连接模式、上次 IP、本地目录、APK 路径、自动化开关与窗口尺寸（`~/.hybridfilexfer/config.properties`）。
   - 支持直接运行 [start-gui.bat](HybridFileXfer-PC/start-gui.bat)、[HybridFileXferLauncher.exe](HybridFileXfer-PC/HybridFileXferLauncher.exe) 或无参运行 `java -jar HybridFileXfer.jar` 启动。
2. **左右双栏文件管理器（电脑 <-> 手机）**
   - **左栏（电脑端）**：浏览盘符/目录、快捷跳转（盘符 / 桌面 / 下载 / 打开目录）、多选、双击进入目录、新建/删除文件夹，点击 **「发送到手机 ->」** 发送到手机当前目录；也支持直接从系统资源管理器拖放文件到右栏发送。
   - **右栏（手机端）**：基于协议 `301` 的独立控制通道（兼容 Shizuku 正常 / ROOT / ADB 模式权限），支持快捷跳转（内部存储 / `Download` / `DCIM` / `Pictures`）、新建/删除、以及点击 **「<- 接收到电脑」** 下载到电脑当前目录。
3. **ADB 模式全自动连接**
   - 自动检测在线 ADB 设备并读取设备名称。
   - **自动安装/升级 APK**：若手机未安装多轨快传（或版本低于当前协议版本 `301`），自动使用指定或探测到的 `.apk` 执行 `adb install -r -g`，并尝试自动授予 `MANAGE_EXTERNAL_STORAGE` 存储权限。
   - **自动唤起并启动服务**：通过 ADB 启动手机端 `MainActivity`（携带 `auto_start=true`）自动点击启动服务，完成 `5740` 端口转发后自动轮询重连直到就绪。
4. **局域网自动发现与扫码直连（兼容 App 与无 App 浏览器）**
   - **UDP 自动发现**：手机端等待连接时在 UDP `5741` 端口响应局域网探测，电脑端在「局域网直连」模式下点击 **「扫描局域网」** 即可列出在线手机设备并点选填入 IP。
   - **二维码直连（双兼容）**：电脑端在「局域网直连」模式下自动生成局域网二维码并启动内置 HTTP 网页服务（`5742` 端口）：
     - **手机无 App**：使用微信/系统相机/任意手机浏览器扫码后，可直接打开网页端上传手机文件到电脑、浏览与下载电脑端文件，或一键下载安装 Android APK。
     - **手机有 App**：在扫码打开的网页中点击「已安装 App？点此一键唤起并多轨连接」（`hybridfilexfer://connect`），手机端会自动开启服务并回传 IP 给电脑端，电脑端随之自动建立 `301` 多通道连接。
5. **多通道容错与实时遥测**
   - 辅助传输通道连接超时（3 秒）或失败时自动跳过并提示容错保护，只要至少一条通道连通即可继续高速传输。
   - 实时展示**合并总速率**、**峰值速率**、**本次累计传输量**、**各通道上传/下载速率与负载占比**、**单文件传输进度**以及按「全部 / ADB 与连接 / 文件传输」分类过滤的运行日志。

---

## 速度测试（USB 2.0 + Wi-Fi 6：GbE）

![PixPin_2024-04-15_20-42-19](docs/images/PixPin_2024-04-15_20-42-19.png)

![PixPin_2024-04-15_20-45-49](docs/images/PixPin_2024-04-15_20-45-49.png)

---

## 目录结构

```text
HybridFileXfer/
├── HybridFileXfer-Android/          # Android 端源码（Gradle 工程）
├── HybridFileXfer-PC/               # 电脑端 Java 工程（JDK 8+）
│   ├── src/                         # Java 源码、多语言资源与图标资源
│   │   └── top/weixiansen574/hybridfilexfer/
│   │       ├── adb/                 # ADB 设备枚举、APK 安装/升级、唤起与端口转发
│   │       ├── config/              # 用户配置持久化（AppConfig）
│   │       ├── core/                # 多通道核心传输与双向控制协议（v301）
│   │       ├── jdkcore/             # PC 端 NIO FileChannel 读写实现
│   │       ├── net/                 # 局域网 UDP 自动发现（LanDiscovery）
│   │       └── ui/                  # LinkBridge Q版桌面 GUI 与双栏文件管理器
│   ├── adb/                         # 内置 Windows adb.exe 与 DLL
│   ├── legacy/                      # 旧版 C 语言启动器存档
│   ├── build.ps1                    # 一键编译打包 JAR / jpackage 独立应用脚本
│   ├── start-gui.bat                # Windows 一键无黑框启动 GUI（失败时保留报错）
│   ├── HybridFileXferLauncher.exe   # Windows 启动器（Native AOT）
│   └── HybridFileXfer.jar           # 电脑端可执行 JAR（含 GUI 与 CLI）
├── HybridFileXferLauncher/          # .NET 启动器源码
├── script/                          # 命令行快捷脚本（ADB / 网络 / 手机对传转发）
└── docs/
    ├── images/                      # 文档截图与说明图片
    └── stitch/                      # UI 设计参考稿与资源
```

---

## 快速开始

### 1. 电脑端图形界面（推荐）

确保已安装 **Java 8 及以上环境**（推荐 JDK 17）：
- **Windows**：直接双击 `HybridFileXfer-PC/start-gui.bat` 或 `HybridFileXfer-PC/HybridFileXferLauncher.exe`。
- **Linux / macOS**：在 `HybridFileXfer-PC` 目录下执行：
  ```bash
  java -Dfile.encoding=UTF-8 -jar HybridFileXfer.jar
  ```
- **USB ADB 一键连通**：手机开启 USB 调试并插上数据线 -> 电脑端选择对应设备 -> 点击 **「发起连接」**，程序会自动完成 APK 安装/升级、唤起手机端服务、端口转发与通道连接，随后即可在右侧双栏文件管理器中双向互传。

> **注意**：由于本项目在通信协议 `301` 中新增了电脑端主动控制通道与 `auto_start` / UDP 自动发现能力，首次使用请确保手机端已安装配套编译的新版 APK（开启「未安装时自动安装 APK」后，ADB 连接时会自动检测并升级）。

### 2. 源码编译与打包

**编译电脑端 JAR（Windows PowerShell）**
```powershell
powershell -ExecutionPolicy Bypass -File HybridFileXfer-PC\build.ps1
```
如需使用 JDK 17+ `jpackage` 打包成免 Java 环境的独立应用目录：
```powershell
powershell -ExecutionPolicy Bypass -File HybridFileXfer-PC\build.ps1 -PackageApp
```

**编译 Android 端 APK**
```powershell
cd HybridFileXfer-Android
.\gradlew.bat assembleDebug
```
编译生成的 `HybridFileXfer-Android/app/build/outputs/apk/debug/app-debug.apk` 会被电脑端自动识别用于 ADB 安装与升级。

### 3. GitHub Actions 云端自动打包

仓库内置 `.github/workflows/build.yml`，每次推送到 `main` 分支或手动触发时，云端会自动并行构建并产出以下构建物（Artifacts）：
- `android-apk`：Android Debug / Release APK
- `pc-windows`：`HybridFileXfer-PC-Windows-Portable.zip`（含 JAR / 启动器 / `adb/`）与 `HybridFileXfer-PC-Windows-Standalone.zip`（`jpackage` 免 Java 独立运行版）
- `pc-linux`：`HybridFileXfer-PC-Linux-x64.tar.gz`

推送 `v*` 标签（如 `git tag v3.1.0 && git push fork v3.1.0`）还会自动创建 **GitHub Release** 并附上全平台安装包。

---

# 详细使用说明

## 模式

IO 服务的启动模式，可选正常、ROOT、ADB，依靠 Shizuku 启动。

- **ROOT**：可访问 `/data` 等受限目录，权限最高。
- **ADB**：权限高于普通应用（如访问部分外置 SD 卡目录）。
- 注意：`~/Android/data/` 目录需要 ROOT 模式，ADB 做不到。

## 网卡与通道

选择要用于传输的网卡，一个网卡一个通道。只要能被识别为网卡的都会显示在列表中：

- 连接一个 Wi-Fi / 双 WLAN 加速的辅助 Wi-Fi
- 手机开启热点 / 电脑热点
- USB 网络共享
- 物理以太网口
- VPN 软件的 TUN 网卡（**请勿选择**）
- ~~蜂窝网络~~（已过滤，若有需要请修改源码）

`USB_ADB` 通过 `adb forward tcp:<port> tcp:<port>` 将手机端口转发到本机 `127.0.0.1` 进行 USB 通道传输。

## 手机端与传统命令行连接

### 手机端

插上数据线并连接 Wi-Fi（需与电脑处在同一局域网内，推荐电脑网线直连路由器）。USB_ADB 需在开发者选项中开启 USB 调试（如无法使用 ADB 可改用 USB 网络共享）。

|                        选择模式与网卡                        |                           电脑连接                           |
| :----------------------------------------------------------: | :----------------------------------------------------------: |
| ![Screenshot_2024-10-13-13-21-20-325_top.weixiansen574.hybridfilexfer](docs/images/Screenshot_2024-10-13-13-21-20-325_top.weixiansen574.hybridfilexfer.jpg) | ![Screenshot_2024-10-13-13-20-59-747_top.weixiansen574.hybridfilexfer](docs/images/Screenshot_2024-10-13-13-20-59-747_top.weixiansen574.hybridfilexfer.jpg) |

### 电脑命令行模式（向后兼容）

无参数或传入 `-g` / `--gui` 时启动 GUI；传入 `-c` 参数则以纯命令行模式运行：

```text
Usage: HybirdFileXfer [OPTION]...
	使用多 I/O 通道（如 USB 和 WiFi）加速从手机到电脑的文件传输。

Mandatory arguments:
	-c, --connect=ADDRESS	指定连接方式:
				adb      = 使用 ADB 连接
				IP_ADDR  = 使用网络直连 (如 192.168.1.114)
	-s, --device=ID		指定 USB 设备 ID
	-d, --dir=DIRECTORY	设置电脑接收目录 (默认: /)

Other options:
	-g, --gui		启动图形界面
	-h, --help		显示此帮助信息
	-v, --version		显示版本信息
```

示例：
```bash
java -jar HybridFileXfer.jar                  # 启动 GUI 界面
java -jar HybridFileXfer.jar -c adb           # ADB 命令行连接（支持自动安装/唤起）
java -jar HybridFileXfer.jar -c adb -s abcd1234
java -jar HybridFileXfer.jar -c 192.168.1.2 -d D:\Transfer\Files
```

### 技巧

- **双 Wi-Fi 加速**：如小米手机「WLAN -> WLAN助理 -> 双WLAN加速」同时连接 5GHz + 2.4GHz Wi-Fi，连上后刷新网卡列表即可并发加速。
- **无路由器组网**：可使用手机或电脑无线网卡开启不同频段热点建立直连局域网。
- **双千兆有线网卡分流**：两条网线接入同一路由时，可在手机端设置『电脑指定网卡IP』将双 WLAN 流量分别绑定到电脑不同网卡 IP。

## 其他设备

### Linux 电脑

支持 Linux x86 电脑（可自行放置对应架构的 `adb` 到同级或 `adb/` 目录）：
```bash
java -jar HybridFileXfer.jar
```

### ArchLinux 通过 AUR 安装

> **重要提示**：本项目的 issue 跟踪器仅用于讨论项目本身的 Bug 和功能请求，请勿在此提交与 AUR 打包或 `PKGBUILD` 相关的问题。

```bash
yay -S hybridfilexfer-git
# 或
paru -S hybridfilexfer-git
```

### 安卓手机对传

手机端主页右上角「连接手机服务端」支持手机对传。如需通过 USB 通道进行手机对传，可将两台手机同时接入电脑后运行 `script/USB-forward.bat`（或 `script/USB-forward_中文.bat` / `script/USB-forward.sh`）完成 `forward` + `reverse` 转发：

![手机对传](docs/images/手机对传.jpg)

## 手机端双排传输 & 书签功能

手机端同样内置双排文件管理器（左手机 / 右电脑）与书签功能，长按条目即可选择并确认传输方向。

|                                                              |                                                              |
| ------------------------------------------------------------ | ------------------------------------------------------------ |
| ![Screenshot_2024-10-13-13-59-51-358_top.weixiansen574.hybridfilexfer](docs/images/Screenshot_2024-10-13-13-59-51-358_top.weixiansen574.hybridfilexfer.jpg) | ![Screenshot_2024-10-13-14-00-12-221_top.weixiansen574.hybridfilexfer](docs/images/Screenshot_2024-10-13-14-00-12-221_top.weixiansen574.hybridfilexfer.jpg) |

| 右上角菜单                                                   | 添加书签                                                     | 书签列表                                                     |
| ------------------------------------------------------------ | ------------------------------------------------------------ | ------------------------------------------------------------ |
| ![Screenshot_2024-10-13-14-16-19-518_top.weixiansen574.hybridfilexfer](docs/images/Screenshot_2024-10-13-14-16-19-518_top.weixiansen574.hybridfilexfer.jpg) | ![Screenshot_2024-10-13-14-16-22-997_top.weixiansen574.hybridfilexfer](docs/images/Screenshot_2024-10-13-14-16-22-997_top.weixiansen574.hybridfilexfer.jpg) | ![Screenshot_2024-10-13-14-20-12-558_top.weixiansen574.hybridfilexfer](docs/images/Screenshot_2024-10-13-14-20-12-558_top.weixiansen574.hybridfilexfer.jpg) |

*演示中的 `~/Android/data/……` 目录需要 ROOT 访问（Android 11 以上）*

---

# 原理

发送方有一个读文件线程和多个网络发送线程，接收方有一个写文件线程和多个网络接收线程。文件读取线程将文件切分为 1MB 分块放入队列，多个传输线程并发取块通过各自网卡发送；接收端各通道将接收到的块写入各自队列，写入线程按递增块索引顺序合并落盘。

---

# 魔法

禁止以任何形式在飞机杯社区（酷安）分享本软件，否则后果自负！

![酷安真正的logo](docs/images/飞机杯社区（迫真）.svg)

![IMG_20241125_235527](docs/images/IMG_20241125_235527.jpg)

酷安斐济杯文章来源：[https://mp.weixin.qq.com/s/gt8DiwC3kWmyzjLCze1TRg](https://mp.weixin.qq.com/s/gt8DiwC3kWmyzjLCze1TRg)

# 赞助

喜欢原项目可以支持原作者：[查看赞助名单](./赞助名单.md)

![1706328825823](docs/images/1706328825823.jpg)

## 许可证

本项目使用的 JDK 来源于 **Dragonwell JDK**，该部分代码受到 **GNU General Public License version 2 (GPL-2.0)**，并且附加 **Classpath Exception** 的保护。

本项目整体使用 **GNU General Public License version 3 (GPL-3.0)**，许可证文件可以在 [LICENSE](./LICENSE.txt) 文件中找到。

## Star History

[![Star History Chart](https://star-history.dera.page/svg?repos=weixiansen574/HybridFileXfer&type=Date)](https://star-history.dera.page/#weixiansen574/HybridFileXfer&Date)
