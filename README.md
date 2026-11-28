# Diamond Minecraft Launcher

一个用 Java Swing 手写的 Minecraft 启动器。轻、干净，界面不像 Java 写的。

- **单文件 exe 约 9.2 MB**，双击就能跑，不需要先装 Java（缺运行时才会去下载）
- **jar 跨平台**，Windows / Linux / macOS 装上 Java 17 及以上就能 `java -jar` 起
- 浅色界面 + 绿主色（`#22C55E`），无边框窗口、侧栏毛玻璃、背景图居中铺满

官网：<https://diamondender.github.io/Diamond-Minecraft-Launcher/>

## 长什么样

<img src="screenshots/home.jpg" width="49%" align="top"> <img src="screenshots/download.jpg" width="49%" align="top">

## 下载

到 [Releases](../../releases/latest) 拿最新版，三个文件按需挑一个：

| 文件 | 适用 | 说明 |
|---|---|---|
| `Diamond-Minecraft-Launcher-1.0.0.exe` | Windows x64 | 单文件，双击即用，不依赖已装 Java |
| `Diamond-Minecraft-Launcher-1.0.0.jar` | Windows / Linux / macOS | 需本机 Java 17+，`java -jar` 启动 |
| `Diamond-Minecraft-Launcher-1.0.0-windows-x64.zip` | Windows x64 | 便携版，自带裁剪过的 JRE 21，解压即用 |

exe 没有代码签名，Windows 可能提示「未知发布者」，点「仍要运行」即可。

## 功能

**首页**：选实例、点启动。中间是版本下拉，右下是启动按钮。

**实例**：支持版本隔离。开启后每个实例的模组、存档、配置各走各的目录；切换实例时 `--gameDir` 与子进程工作目录保持一致。

**下载中心**：游戏、模组、资源包、光影四类资源，数据来自 Modrinth 公开接口，不经过私有服务器。没有 `icon.png` 的项目（比如 FerriteCore）用字母块兜底，不会渲染成一排空白方块。

**账号**：离线多账号并存；微软正版登录零配置——走 `login.live.com` 的标准 MSA 流程，用的是官方启动器公开的 client id，不需要自己去 Azure 注册应用。

**工具箱**（11 项）：

- Eind-DX 错误诊断、查看上次诊断报告
- 查看启动日志、导出诊断包、备份 / 恢复设置
- 备份存档、整理资源包、打开 Mods 目录
- 图片尺寸压缩、文件哈希校验、文本编码转换

**Java 运行时**：自动探测本机已装的 JRE，也可以手动指定路径，还能按 MC 版本挑合适的版本；找不到就下载 Adoptium 的裁剪版到数据目录。

## 构建

需要 JDK 17 及以上（本仓库用 JDK 21 编译，`options.release = 17` 输出 Java 17 字节码）。

```bash
# jar
./gradlew jar
# → build/libs/Diamond-Minecraft-Launcher-1.0.0.jar

# 便携版 app-image（自带裁剪 JRE）
./gradlew jpackageImage
# → build/install/Diamond Minecraft Launcher/
```

单文件 exe 用 PyInstaller 把 jar 塞进一个 Python 启动器外壳里：

```bash
python -m PyInstaller --noconfirm --onefile --windowed \
  --name "Diamond Minecraft Launcher" \
  --icon "src/main/resources/icons/mcnewx.ico" \
  --add-data "build/libs/Diamond-Minecraft-Launcher-1.0.0.jar;." \
  --distpath build/single tools/launcher/launcher.py
```

## 数据目录

优先级：`-Ddmcl.home` 指定的路径 → jpackage 的 `app-path` 父目录 → 进程工作目录。都不可写时回退到 `%APPDATA%`，所以便携版不会把配置写进系统目录。

## 目录

```
src/main/java/com/mcnewx/    主代码
  auth/                      离线账号 + 微软正版登录
  game/                      版本清单、安装器、启动器、Modrinth、镜像容灾
  runtime/                   Java 运行时探测与下载
  ui/                        Flat 系列控件、毛玻璃、无边框窗口
  util/                      路径、图标加载、JSON、文本
  ToolboxPanel.java 等       各功能页
src/main/resources/icons/    图标与背景图
tools/                       开发期验证工具（离屏截图、页面自检等）
tools/launcher/launcher.py   单文件 exe 的启动器外壳
docs/                        官网静态页（GitHub Pages 从这里发布，只放站点文件）
design/                      设计、接口、开发日志（不参与站点发布）
```

## 已知限制

- 没有数字签名，SmartScreen 和杀软可能提示未知发布者
- 单文件 exe 不含 JRE，首次启动要下载运行时，快慢取决于网速
- 下载中心的搜索源只有 Modrinth，没有接 CurseForge
- 微软登录只做了标准 MSA 端点，没有设备码登录的图形引导

## 许可

[MIT](LICENSE)。随意取用、修改、再分发，保留版权声明就行。
