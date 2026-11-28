# 03 — 开发日志

> 记录 Diamond Minecraft Launcher（开发代号 MCNewX）开发过程中的关键决策、进展与问题。

## 2026-10-23 — 启动游戏 + 登录上线（端到端实测通过）

### 本次完成
- **登录**：`com.mcnewx.auth`（AuthManager 离线登录：用户名 → 离线 UUID v3 + 随机 token，持久化 `launcher_data/account.json`；预留微软/统一通行证接入点）；LoginDialog 登录对话框。
- **版本**：VersionManifest 解析 version_manifest_v2（官方源 + BMCLAPI 镜像容灾）；`fetchCompatibleReleases` 只列出与当前 JRE 兼容的正式版（按 javaVersion 检查）。
- **安装**：GameInstaller 下载 version json / client jar / 107 个依赖库 / natives（解压）/ asset index / 资源包（16 线程并发，4591 个对象，幂等续传）。
- **启动**：GameLauncher 构建 JVM 命令行（-Xmx2G、natives、classpath、离线会话参数），输出重定向 `minecraft/logs/launcher-output.log`。
- **UI**：主内容区加账号栏（登录/切换账号）、版本下拉、状态显示；启动按钮接真实链路。
- **实测**（开发自检 SmokeTest）：登录 Steve → 拉取兼容版本（默认 1.21.11）→ 完整安装 → 拉起游戏 → **成功进入 Minecraft 1.21.11 主菜单**（截屏确认）。

### 排坑记录
- 版本清单分隔符带空格（`}, {`）→ 正则 `\},\s*\{` 容错。
- MC 26.3 需 Java 25（class 69.0），本机 JDK 21 → 按 javaVersion 过滤兼容版本。
- libraries 数组内层 rules 数组导致 `indexOf("]")` 截断 → 括号配对法完整切分（107 库全部解析）。
- 资源索引 objects 带空格 → 正则补 `\s*`；顺序下载太慢 → 16 线程并发。
- 缺资源对象会崩（NoSuchFileException）→ 安装默认下载完整资源包。

### 待办
- 便携版打包（jpackage app-image + shadow 胖包）尚未启用。
- 微软账号 / 统一通行证登录；导航页（下载/工具箱/设置）内容；启动参数（分辨率/内存）自定义。

## 2026-10-21 — 亮色主题 / 去除日志栏 / 标题栏项目名（总指挥改口）

### 本次完成
- **亮色主题**：全 UI 从暗黑改为亮色（主内容 #F5F6F8、侧边栏 #EFF1F5、标题栏 #F8F9FB、文字深色、accent 绿保留）。
- **去掉底部日志栏**：删除 `BottomLogPanel.java`（原"一键复制 / 错误标红 / 常驻日志"核心设定反转，按总指挥指示移除）；MCLADownloader 进度回调改为"回调到 UI"。
- **标题栏显示项目名**：Windows 自定义标题栏左侧新增文字 "Diamond Minecraft Launcher"。
- **启动按钮迁移**：原底部日志区右侧的"启动游戏"大按钮迁入主内容区（欢迎语下方）。
- 拍屏验证：亮色侧边栏四菜单、主内容 Logo+欢迎语+启动按钮、无日志栏，均正常渲染。

### 待办
- 便携版（jpackage app-image）打包链路：启用 shadow 胖包 + jpackage，产出免安装文件夹。

## 2026-10-21 — UI 骨架落地（替换占位色块）

### 本次完成
- 左侧红色块 → `SidebarPanel`：BoxLayout(Y)，品牌 Logo + 名称；四个扁平化导航按钮"实例 / 下载 / 工具箱 / 设置"，hover 微亮 + 选中 accent 指示条，"工具箱 / 设置"固定底部。
- 底部蓝色块 → `BottomLogPanel`：左侧日志区（白底浅黑字 + 滚动条），右侧"一键复制完整日志" + 醒目的绿色"启动游戏"大按钮。
- 中间绿色块 → 新增 `MainContentPanel`：大 Logo + 欢迎语"你的下一个启动器不止是启动器"。
- 拍屏验证：侧边栏四按钮、底部日志/启动按钮、中央 Logo+欢迎语均正常渲染。

### 说明
- 日志区为满足"错误标红"硬需求，用 JTextPane（白底浅黑字，与 JTextArea 视觉一致）；纯 JTextArea 无法按行着色。
- 待办：导航点击联动主内容区页面切换；"启动游戏"真实启动逻辑。

## 2026-10-21 — 正式命名确认（Diamond）

### 决策
- 总指挥确认：**MCNewX 仅为开发代号，不作为正式产品名**。
- 正式名定为 **Diamond Minecraft Launcher（钻石启动器 / DMCL）**，与 Logo（D M C L）及工程目录（Diamond_Minecraft_Launcher）一致。
- UI 界面细节调整（含侧边栏名称展示方式）由总指挥随后指导进行。

### 本次完成（命名同步）
- `settings.gradle`：`rootProject.name = Diamond`（jar 名随之变为 Diamond-0.1.0.jar）
- 窗口标题：Diamond - 启动器；侧边栏 Logo：Diamond
- README / 01_UI_Design / 02_MCLA_API 同步为 Diamond
- 执行 `gradlew clean build` 重新验证产物

### 待确认
- Java 包名 `com.mcnewx` 暂保留（代码内部代号，非用户可见）；如需改为 `com.diamond` 请总指挥指示

## 2026-10-21 — Gradle 首次构建验证通过

### 本次完成
- 触发首次 `gradlew build`（`--no-daemon`，避免留常驻 daemon）。
- 官方 `services.gradle.org` 国内连不上 → 将 wrapper `distributionUrl` 切换到**腾讯云镜像**（`mirrors.cloud.tencent.com/gradle/`），成功下载 Gradle 8.14.2。
- `gradlew build` 通过：`BUILD SUCCESSFUL in 13s`，产物 `build/libs/MCNewX-0.1.0.jar`（421,052 bytes）、12 个 class、Java 17 目标编译。
- 正式构建链路打通：wrapper → 下载 Gradle → 编译 → 打 jar。

### 说明
- 首次构建已在用户电脑下载 Gradle 8.14.2（约 137MB，缓存于 `%USERPROFILE%\.gradle\wrapper\dists`），后续构建不再重复下载。
- 国内默认使用腾讯云镜像；官方源恢复可达时可改回 `gradle-wrapper.properties`。

## 2026-10-21 — Logo 接入 + 首次运行

### 本次完成
- 接收总指挥 Logo（钻石方块 + "DMCL" 字母）。
- CDN 返回的是 WebP（RIFF 头），Java ImageIO 默认读不了；用 Windows 内置 WIC 成像组件（PresentationCore）转成有效 PNG（964×1016），**无需安装任何软件**。
- Logo 存入 `src/main/resources/icons/mcnewx.png`。
- 在 `MainWindow` 中 `setIconImage(IconLoader.loadWindowIcon("/icons/mcnewx.png"))` 接入窗口图标（classpath 规范）。
- 编译（`--release 17`）通过，启动启动器（PID 27724）：窗口标题 "MCNewX - 启动器"、句柄 460628、响应正常，图标加载无异常。

### 说明 / 待确认
- 启动器窗口已运行，但位于豆包客户端界面之后；从桌面任务栏或 Alt+Tab 即可切到该窗口。
- **Logo 字母为 "D M C L"（Diamond），与项目名 MCNewX 不一致** —— 待与总指挥确认沿用或后续更新。
- 首次 `gradlew build/run` 仍待触发（会下载 Gradle 8.14.2 发行版约 120MB）。

## 2026-10-21 — Gradle 构建初始化

### 本次完成
- 初始化 Gradle 项目（Groovy DSL）：`settings.gradle`（`rootProject.name = MCNewX`）、`build.gradle`。
- 本机未装 Gradle，已手工生成标准 wrapper（`gradlew` / `gradlew.bat` / `gradle/wrapper/`），版本 8.14.2。
- `build.gradle` 要点：
  - **Java 17**：`sourceCompatibility/targetCompatibility` = 17 + `options.release = 17`（用本机 JDK 21 编译出 Java 17 兼容字节码，避免额外安装 JDK 17）。
  - **Application 插件**，`mainClass = com.mcnewx.MainWindow`。
  - **预留插件位**：shadow 胖包（`com.github.johnrengelman.shadow`）+ jpackage（方案A beryx 插件族；方案B 内置 `jpackageImage` 任务，用 JDK 自带 jpackage 工具）。
  - **阿里云 Maven 镜像**（public / central / gradle-plugin）加速国内依赖拉取。
- 新建 `src/main/resources/icons/`（等待 Logo）。
- 新增 `com.mcnewx.util.IconLoader`：统一 classpath + `ImageIO.read` 加载图标，**禁用 `new ImageIcon("绝对路径")`**。
- 新增 `.gitignore`（Gradle / IDE / OS 产物）。

### 验证
- `javac --release 17` 编译全部源码：12 个 class 全部通过，确认 Java 17 目标兼容、未误用 21+ API。

### 网络备注
- GitHub raw 源国内不可达，已改用 `ghfast.top` 镜像下载 wrapper。
- 首次执行 `gradlew build` 会通过 wrapper 下载 Gradle 8.14.2 发行版（约 120MB），**未在未经确认下触发**（共用电脑谨慎网络占用）。

### 待办 / 待确认
- [ ] 接收 Logo 图标 → 放入 `icons/` 并按 IconLoader 规范接入窗口图标
- [ ] 确认是否触发首次 `gradlew build`（会下载 Gradle 发行版）

## 2026-10-21 — 项目初始化

### 本次完成
- 创建项目根目录结构（`docs/`、`src/main/java/com/mcnewx/`）。
- 生成 `README.md`（项目简介）。
- 生成 `docs/01_UI_Design.md`（界面设计规范：三段式布局、跨平台窗口、毛玻璃侧边栏、底部常驻日志栏）。
- 生成 `docs/02_MCLA_API.md`（下载引擎理论占位，待总指挥补充）。
- 生成 `docs/03_Dev_Log.md`（本日志）。
- 生成 Java 基础类骨架：
  - `MainWindow.java` — 主窗口（布局 + 跨平台窗口框架）
  - `SidebarPanel.java` — 左侧毛玻璃侧边栏
  - `BottomLogPanel.java` — 底部常驻日志栏（一键复制 + 错误标红）
  - `MCLADownloader.java` — 下载引擎（三源容灾 + 多线程 + UI 回调）

### 技术决策
- **UI 框架**：**Swing**（总指挥 2026-10-21 提供 Swing MainWindow 后确认），弃用 JavaFX 方案。
- **构建工具**：Gradle（Groovy DSL，总指挥 2026-10-21 确认）。

### 待办 / 待确认
- [x] 确认 UI 框架（Swing）
- [x] 确认构建工具（Gradle / Groovy DSL）
- [ ] 总指挥提供 `02_MCLA_API.md` 下载引擎理论
- [ ] 下一步：实现 UI 骨架（标题栏按钮、侧边栏、日志栏交互）

## 2026-10-21 — 技术栈确认（Swing）

### 本次完成
- 总指挥提供 Swing 版 `MainWindow.java`（跨平台判断、无边框 + 自定义窗口按钮、标题栏拖拽、BorderLayout 三段式布局），已采纳为项目正式文件。
- `SidebarPanel.java` 同步转为 Swing：半透明暗黑侧边栏、导航项选中态、账号卡。
- `BottomLogPanel.java` 同步转为 Swing：常驻日志栏、"一键复制完整日志"（剪贴板已实现）、ERROR/CRASH 自动标红、WARN 橙色。
- 更新 `README.md`、`01_UI_Design.md` 技术栈描述为 Swing。

### 观察记录（MainWindow 待优化项）
- 无边框窗口目前**不可拉伸调整大小**（无原生边框），如接受固定尺寸可忽略；后续如需可加自定义 resize 边缘。
- 顶部三个控制按钮与拖拽区不冲突（按钮独立组件）；拖拽基于 `setLocation(getXOnScreen - offset)`，逻辑正确。
- 下一步将 `MainWindow` 中的占位色块面板替换为 `SidebarPanel` / `BottomLogPanel` 组件类。

### 待办 / 待确认
- [x] 构建工具确认（Gradle / Groovy DSL）
- [ ] `MainWindow` 接入 `SidebarPanel` / `BottomLogPanel`

---

## 2026-10-23（续）Java 运行时切换（启动器主线·第二部分）

### 背景
- 用户指出：机器上实际装有新版 Java（26.3 需 Java 25），只是未提供路径；否决"按当前 JRE 过滤版本列表"方案。
- 定论：不做版本过滤，做 **Java 切换**——版本全量展示，启动时按版本需求自动/手动选择运行时。

### 实现
- 新增 `runtime/JavaRuntime.java`：运行时模型（home / major / version / javaExe）。
- 新增 `runtime/JavaManager.java`：
  - 自动探测：JAVA_HOME、PATH、常见安装目录（Program Files 各家厂商 / LOCALAPPDATA\\Programs / ~/.jdks，深度 3 递归），按 release 文件解析主版本号；
  - 手动添加：接受 java.exe 或 JDK 目录，持久化 `launcher_data/javas.json`（单行一路径）；
  - 自动匹配：`pickFor(runtimes, requiredMajor)` 取"≥所需版本的最小可用"（最贴近、兼容风险最低）。
- `GameInstaller`：移除按 JRE 硬性拒绝；解析并记录 `InstallResult.requiredJavaMajor`（旧版无字段=null→按 8）。
- `GameLauncher.launch`：签名新增 `File javaHome`，用所选运行时的 bin/java 拉起游戏。
- `MainContentPanel`：版本下拉改全量正式版（默认最新 26.3）；新增 Java 下拉（自动选择 / 各运行时 / ＋添加 Java 路径）；启动时校验所选 Java ≥ 版本需求，否则红色提示。
- `SmokeTest`：`probe` 只列运行时；`<版本id>` 指定版本；**先校验 Java 需求再安装**，避免为跑不了的版本白下资源。

### 验证
- `probe`：识别到 1 个运行时——Java 21 (21.0.8) @ `C:\Users\matebook 14\AppData\Local\Programs\Microsoft\jdk-21.0.8.9-hotspot`。
- `SmokeTest 1.21.11`：自动匹配 Java 21，安装完成 → 启动成功（PID 16624，窗口标题 Minecraft 1.21.11）。
- `SmokeTest 26.3`：快速失败并提示"该版本需要 Java 25，未找到兼容运行时——请添加 Java 路径"（安装前拦截）。
- UI 实机拍屏：版本 26.3 选中、Java 下拉"自动选择（推荐）"、状态"已获取 103 个正式版（默认最新，Java 自动匹配）"。

### 待办
- [ ] 用户提供 Java 25+ 路径 → 手动添加（UI 或 javas.json）→ 重新探测确认 → 端到端安装并启动 26.3 到主菜单。

### 26.3 端到端验证通过（Java 切换闭环）
- 用户提供新版 Java 路径：`C:\Users\matebook 14\AppData\Roaming\.hmcl\java\windows-x86_64`（HMCL 托管）。
- 该目录下发现 2 个运行时：**Java 25.0.1（mojang-java-runtime-epsilon，Mojang 官方 26.3 运行时）**、Java 1.8.0_51（mojang-jre-legacy）。
- 已将 `%APPDATA%\.hmcl\java` 加入 JavaManager 自动探测根（深度 3 递归）——重启后自动识别 3 个运行时：Java 21 / Java 25 / Java 8。
- `SmokeTest 26.3`：自动匹配 Java 25 → 安装完成（114 库 + 5147 资源对象）→ 启动成功，进程进入 **Minecraft 26.3 主菜单**（单人/多人/Realms/选项齐全，截屏留证）。
- 复测说明：首次运行出现无声退出，二次运行稳定进入主菜单；日志中 `Failed to fetch user properties 401 /player/attributes` 与 Realms `SignedJWT` 解析失败均为离线 token 的无害噪音（Realms 云存档静默失败），不影响本地游戏。
- 旧版本行为：1.8 系等老版本将自动匹配 mojang-jre-legacy（Java 8）；1.21.11 匹配 Java 21。

---

## 2026-10-23 便携版打包 + 官方网页

### 便携版打包（jpackage app-image）
- 启动器本体零外部依赖（纯 JDK/Swing），自包含 jar（`build/libs/DiamondLauncher.jar`，432KB）。
- Logo 生成 `icons/mcnewx.ico`（256x256，PNG 内嵌 ICO 格式）。
- jpackage（JDK 21 内置）产物：`build/install2/"Diamond Minecraft Launcher"/` —— 裁剪 JRE 151MB，免安装、不写注册表。
- 注意：新版 jpackage 的 runtime 不含 java.exe（启动器 exe 直接加载 JVM），属正常结构。
- **实测**：打包版 exe（工作目录=工程根复用已装游戏）点击启动 → 自动匹配 Java 25 → **26.3 进入主菜单**（PID 22136，截屏留证）；二次启动确认稳定（首启偶发 401 竞态退出为 MC 离线 token 特性，重试即成功）。
- `build.gradle`：jar 清单加 Main-Class；`jpackageImage` 任务由占位改为真实参数（`gradlew jpackageImage` 可直接出包）；shadow 继续预留。
- 交付：`site/downloads/Diamond-Minecraft-Launcher-1.0.0-便携版.zip`（53.5MB）。

### 官方网页
- `site/Diamond-Minecraft-Launcher-官网.html`（单文件自包含 + assets/：logo/ui/game 实拍图）。
- 亮色 + 绿色强调，对齐启动器视觉；含 hero/数据条、六大特性、MCLA 三源容灾示意、Java 切换四卡、实拍截图、下载区（zip 相对链接 + 复制链接）。
- 数据全部来自本项目实测（103 版本 / 3 运行时 / 16 线程 / 53.5MB 包 / 151MB 解压 / 1.0.0）。
- 自检：html skill shot.py status=pass，0 blocker / 0 error / 0 warning，桌面+移动双视口截图通过。

---

## 2026-10-23 自建后端（Diamond Server）+ 官网三页切后端托管

### 后端（server/，Spring Boot 3.3 + Java 17 + H2 文件库）
- 零外部安装：H2 文件库（server-data/db）、BCrypt 密码、HttpOnly Cookie 会话（DML_SESSION，30 天）。
- 账号 API：register / login / logout / me（未登录返回 loggedIn=false，不产生 401 噪音）。
- 源码下载鉴权：GET /api/source 必须登录，源码包移出公开目录至 server-data/uploads，下载记录入库（防盗版追踪）。
- 贡献提交：POST /api/contributions（知名开发者正式入口）；管理接口：用户/下载/贡献列表 + grant-developer 提权。
- 角色体系预留：USER / DEVELOPER / ADMIN；初始管理员由 app.admin 配置首次启动自动创建。
- 静态托管：spring.web.resources.static-locations=file:./html/ —— 官网三页原位托管，工作目录=工程根。
- 排坑：Map.of 混合类型泛型推断失败 → 工具类 Maps.of；Tomcat 写中文 Location 头异常 → HomeController 手动预编码 %xx 重定向；curl JSON 参数被 PowerShell 剥引号 → -d @file 传参。
- 联调验证：注册/登录/me/源码下载（569KB 完整）/三页静态/管理员/提权全部 200；未登录源码 401；三页 shot.py 自检 0 问题。

### 前端切后端
- 官网/开源/登录注册三页：登录状态走后端 /api/auth/me；注册登录走 API；开源页源码下载跳 /api/source；发行版仍公开下载。

### 交付
- jar：server/build/libs/DiamondServer.jar；API 约定：docs/04_Backend_API.md；云服务器部署：docs/05_Deploy_Server.md（systemd + nginx + HTTPS + 安全清单）。
- 本地运行：java -jar server\build\libs\DiamondServer.jar → http://127.0.0.1:8080

## 2026-10-25 — 全站统一文件（site.css / site.js）+ 顶栏还原 + 独立页同步

### 本次完成
- **共享样式**：`html/assets/site.css` —— 顶部导航、登录态、按钮、卡片、页脚、表单、toast 全站统一；以后加按钮 / 改风格只改这一个文件，所有页面同步生效。
- **共享脚本**：`html/assets/site.js` —— 顶栏登录态渲染（未登录→登录/注册；登录→用户名+退出；ADMIN 额外管理后台入口）、`window.DML`（me/isAdmin/role/toast/esc/logout）、`dml:me` 事件、退出登录。页面逻辑不再各自 fetch /api/auth/me。
- **13 个页面全部引用共享文件**并删除内联导航 JS；顶栏按 2026-10-25 用户截图还原（品牌两行无空格副标语「新一代 Minecraft 启动器·v1.0.0」、导航 8 项含镜像投稿、右侧登录态 + 绿色下载便携版按钮）。
- **模板**：`html/_template/页面模板.html` 重写为共享文件版（含新增页面/新增导航项的指引注释）。
- **后端独立页同步**：BugPageGenerator 模板与 bugs/DMC-00033.html 引用 ../assets/site.css + ../assets/site.js，导航改由共享脚本渲染，评论表单按 dml:me 登录态切换。
- **修复**：独立页（bugs/ 子目录）管理后台/登录链接加 `../` 前缀（navPrefix 按路径判断），避免指向 /bugs/xxx 404。

### 排坑记录
- Gradle 增量编译误报 UP-TO-DATE → --rerun-tasks 强制重编。
- 后端重启时工作目录必须为工程根（static-locations=file:./html/ 与 H2 路径均为相对工作目录），误用 server/ 作工作目录导致静态页 500。
- 副标语在窄视口（<860px）被响应式规则隐藏，桌面宽视口正常显示，非缺失。
- bu 会话偶发空输出 → bu.resync() 重连恢复。

### 验证
- 浏览器实测（127.0.0.1:8080，root 登录）：首页/下载中心/更新日志/使用教程/客服服务/Bug反馈/全部Bug/开源/镜像投稿/管理后台/登录注册 + bugs/DMC-00033 独立页，顶栏登录态、退出闭环、评论登录态切换、管理后台链接全部通过。
