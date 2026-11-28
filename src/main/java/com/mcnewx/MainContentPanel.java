package com.mcnewx;

import com.mcnewx.auth.AccountSession;
import com.mcnewx.auth.AuthManager;
import com.mcnewx.game.GameInstaller;
import com.mcnewx.game.GameLauncher;
import com.mcnewx.game.InstallResult;
import com.mcnewx.runtime.JavaManager;
import com.mcnewx.runtime.JavaRuntime;
import com.mcnewx.ui.FlatSelect;
import com.mcnewx.ui.LoginDialog;
import com.mcnewx.util.DmclPaths;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 主内容区：CardLayout 容器，承载六页——
 * {@code 首页}（选实例 + 选 Java + 启动游戏）、{@code 账户}（账号管理）、
 * {@code 实例}（实例列表 + 游戏文件夹浏览）、{@code 下载}、{@code 工具箱}、{@code 设置}。
 *
 * <p>启动入口只在首页：对齐成熟启动器的「主界面即启动台」习惯，其余页面专管各自的活。
 */
public class MainContentPanel extends JPanel {

    private static final Color BG = new Color(245, 246, 248);
    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color ACCENT_DARK = new Color(22, 163, 74);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color ERROR = new Color(220, 38, 38);
    private static final Color CARD_BORDER = new Color(228, 231, 237);

    private static final String AUTO_JAVA = "自动选择（推荐）";
    private static final String ADD_JAVA = "＋ 添加 Java 路径...";

    /**
     * 游戏目录：标准 {@code .minecraft}，跟随程序目录（便携版友好）。
     * 可见资产、实例都放在这一层（versions / mods / saves / logs / libraries / assets）。
     * 若用户电脑上已有别的启动器的 {@code .minecraft}，可在「实例」页切换过去，共用同一份游戏目录。
     */
    private static final File GAME_DIR_CONFIG = DmclPaths.dataFile("game-dir.txt");
    public static final File DEFAULT_GAME_DIR = DmclPaths.defaultGameDir();
    public static volatile File GAME_DIR = resolveGameDir();

    /** 读取已保存的游戏目录；未配置时用默认 .minecraft。 */
    private static File resolveGameDir() {
        try {
            if (GAME_DIR_CONFIG.isFile()) {
                String path = new String(java.nio.file.Files.readAllBytes(GAME_DIR_CONFIG.toPath()),
                        java.nio.charset.StandardCharsets.UTF_8).trim();
                if (!path.isEmpty()) {
                    File dir = new File(path);
                    if (dir.isDirectory()) {
                        return dir.getAbsoluteFile();
                    }
                }
            }
        } catch (Exception ignored) {
            // 配置读不出来就回退默认目录，不阻断启动
        }
        return DEFAULT_GAME_DIR;
    }

    /** 切换游戏目录并持久化；返回是否成功。 */
    public static boolean setGameDir(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        File abs = dir.getAbsoluteFile();
        GAME_DIR = abs;
        try {
            File parent = GAME_DIR_CONFIG.getAbsoluteFile().getParentFile();
            if (parent != null && !parent.isDirectory()) {
                parent.mkdirs();
            }
            java.nio.file.Files.write(GAME_DIR_CONFIG.toPath(),
                    abs.getPath().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return true;
        } catch (Exception e) {
            return false;
        }
    }


    private static final File ISOLATE_CONFIG = DmclPaths.dataFile("isolate.txt");

    /** 版本隔离：每个实例用自己的游戏目录（mods/config/saves 各自独立）。 */
    public static volatile boolean ISOLATE = readIsolate();

    private static boolean readIsolate() {
        try {
            if (ISOLATE_CONFIG.isFile()) {
                String v = new String(java.nio.file.Files.readAllBytes(ISOLATE_CONFIG.toPath()),
                        java.nio.charset.StandardCharsets.UTF_8).trim();
                return "true".equalsIgnoreCase(v) || "1".equals(v);
            }
        } catch (Exception ignored) {
            // 读不出来就按关闭处理
        }
        return false;
    }

    /** 设置版本隔离并持久化。 */
    public static void setIsolate(boolean on) {
        ISOLATE = on;
        try {
            File parent = ISOLATE_CONFIG.getAbsoluteFile().getParentFile();
            if (parent != null && !parent.isDirectory()) {
                parent.mkdirs();
            }
            java.nio.file.Files.write(ISOLATE_CONFIG.toPath(),
                    (on ? "true" : "false").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // 写不进去就只在本次运行生效
        }
    }

    /** 页面卡容器。 */
    private final CardLayout cards = new CardLayout();
    private final JPanel deck = new JPanel(cards);

    /** 记住首页上次选中的实例，下次打开自动恢复。 */
    private static final File SELECTED_INSTANCE_CONFIG =
            DmclPaths.dataFile("selected-instance.txt");

    private static String readSelectedInstance() {
        try {
            if (SELECTED_INSTANCE_CONFIG.isFile()) {
                return new String(java.nio.file.Files.readAllBytes(SELECTED_INSTANCE_CONFIG.toPath()),
                        java.nio.charset.StandardCharsets.UTF_8).trim();
            }
        } catch (Exception ignored) {
            // 读不出来就当没选过
        }
        return "";
    }

    private static void saveSelectedInstance(String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        try {
            File parent = SELECTED_INSTANCE_CONFIG.getAbsoluteFile().getParentFile();
            if (parent != null && !parent.isDirectory()) {
                parent.mkdirs();
            }
            java.nio.file.Files.write(SELECTED_INSTANCE_CONFIG.toPath(),
                    id.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // 写不进去就只在本次运行生效
        }
    }

    private InstancePanel instancePanel;
    private DownloadPanel downloadPanel;
    private ToolboxPanel toolboxPanel;
    private SettingsPanel settingsPanel;

    // 首页控件
    private FlatSelect<InstalledVersion> instanceBox;
    private JButton startButton;
    private JLabel homeStatus;

    // 账户页控件
    private JLabel accountLabel;
    private JLabel accountDetail;
    private JButton accountBtn;

    public MainContentPanel() {
        setOpaque(false);
        setLayout(new BorderLayout());

        GAME_DIR.mkdirs(); // 首次启动时建出 .minecraft，实例/下载/工具箱都依赖它
        com.mcnewx.game.LauncherConfig.applyMirror(); // 下载源设置同步到下载器

        deck.setOpaque(false);
        add(deck, BorderLayout.CENTER);

        instancePanel = new InstancePanel();
        downloadPanel = new DownloadPanel();
        toolboxPanel = new ToolboxPanel();
        settingsPanel = new SettingsPanel();
        instancePanel.setOnGoDownload(() -> switchTo(SidebarPanel.PAGE_DOWNLOAD));

        deck.add(buildHome(), SidebarPanel.PAGE_HOME);
        deck.add(buildAccount(), SidebarPanel.PAGE_ACCOUNT);
        deck.add(instancePanel, SidebarPanel.PAGE_INSTANCES);
        deck.add(downloadPanel, SidebarPanel.PAGE_DOWNLOAD);
        deck.add(toolboxPanel, SidebarPanel.PAGE_TOOLBOX);
        deck.add(settingsPanel, SidebarPanel.PAGE_SETTINGS);

        switchTo(SidebarPanel.PAGE_HOME);
        refreshAccount();
        refreshInstances();
    }

    /** 内容区磨砂背板：叠在模糊背景上，既透出画面又保证文字可读。 */
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        com.mcnewx.ui.Backdrop.paintGlass(g2, this, new Color(250, 251, 253, 136));
        g2.dispose();
    }

    /** 切换主内容页；进入「实例」页时自动刷新列表。 */
    public void switchTo(String page) {
        if (downloadPanel != null && !SidebarPanel.PAGE_DOWNLOAD.equals(page)) {
            downloadPanel.leaveDownloadPage();
        }
        cards.show(deck, page);
        if (SidebarPanel.PAGE_INSTANCES.equals(page) && instancePanel != null) {
            instancePanel.refreshAll();
        }
        if (SidebarPanel.PAGE_ACCOUNT.equals(page)) {
            refreshAccount();
        }
        if (SidebarPanel.PAGE_SETTINGS.equals(page) && settingsPanel != null) {
            settingsPanel.refreshGameDir();
        }
        if (SidebarPanel.PAGE_HOME.equals(page)) {
            refreshInstances();
        }
    }

    // ================= 首页 =================

    private JPanel buildHome() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(20, 26, 20, 26));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Diamond Minecraft Launcher");
        title.setForeground(TEXT);
        title.setFont(new Font("微软雅黑", Font.BOLD, 20));
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = new JLabel("选择一个实例，然后启动游戏");
        sub.setForeground(SUB);
        sub.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        sub.setAlignmentX(LEFT_ALIGNMENT);
        head.add(title);
        head.add(Box.createVerticalStrut(4));
        head.add(sub);
        page.add(head, BorderLayout.NORTH);

        // 中部：淡淡的品牌水印，避免大片空白
        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        JLabel mark = new JLabel("DIAMOND");
        mark.setForeground(new Color(34, 197, 94, 34));
        mark.setFont(new Font("微软雅黑", Font.BOLD, 64));
        center.add(mark);
        page.add(center, BorderLayout.CENTER);

        // 底部：左 实例/Java，右 大号启动按钮
        JPanel bottom = new JPanel(new BorderLayout(16, 0));
        bottom.setOpaque(false);

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));

        JLabel instL = new JLabel("实例");
        instL.setForeground(SUB);
        instL.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        instL.setAlignmentX(LEFT_ALIGNMENT);
        instanceBox = new FlatSelect<>();
        instanceBox.setPreferredSize(new Dimension(300, 36));
        instanceBox.setMaximumSize(new Dimension(300, 36));
        instanceBox.setAlignmentX(LEFT_ALIGNMENT);
        instanceBox.setPlaceholder("尚未安装任何实例");
        instanceBox.setOnChange(v -> {
            updateHomeHint();
            if (v != null) {
                saveSelectedInstance(v.id);
            }
        });

        left.add(instL);
        left.add(Box.createVerticalStrut(4));
        left.add(instanceBox);

        bottom.add(left, BorderLayout.WEST);

        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        homeStatus = new JLabel(" ");
        homeStatus.setForeground(SUB);
        homeStatus.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        homeStatus.setAlignmentX(RIGHT_ALIGNMENT);
        startButton = new JButton("启动游戏");
        startButton.setFocusPainted(false);
        startButton.setBorderPainted(false);
        startButton.setOpaque(true);
        startButton.setBackground(ACCENT);
        startButton.setForeground(Color.WHITE);
        startButton.setFont(new Font("微软雅黑", Font.BOLD, 16));
        startButton.setPreferredSize(new Dimension(200, 54));
        startButton.setMaximumSize(new Dimension(200, 54));
        startButton.setAlignmentX(RIGHT_ALIGNMENT);
        startButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        startButton.addActionListener(e -> onStart());
        right.add(homeStatus);
        right.add(Box.createVerticalStrut(6));
        right.add(startButton);
        bottom.add(right, BorderLayout.EAST);

        page.add(bottom, BorderLayout.SOUTH);
        return page;
    }

    /** 扫描 versions/ 下已安装的实例。 */
    private List<InstalledVersion> scanInstances() {
        List<InstalledVersion> out = new ArrayList<>();
        File dir = new File(GAME_DIR, "versions");
        File[] subs = dir.listFiles(File::isDirectory);
        if (subs == null) {
            return out;
        }
        for (File d : subs) {
            File json = new File(d, d.getName() + ".json");
            if (!json.isFile()) {
                continue;
            }
            out.add(new InstalledVersion(d.getName(), sizeOfDir(d)));
        }
        out.sort(Comparator.comparing(v -> v.id.toLowerCase()));
        return out;
    }

    private static long sizeOfDir(File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        long total = 0;
        for (File f : files) {
            total += f.isDirectory() ? sizeOfDir(f) : f.length();
        }
        return total;
    }

    /** 刷新实例下拉（安装/删除实例后调用）。 */
    public void refreshInstances() {
        List<InstalledVersion> list = scanInstances();
        InstalledVersion keep = instanceBox.getSelected();
        instanceBox.setItems(list);
        InstalledVersion pick = null;
        if (keep != null && list.contains(keep)) {
            pick = keep;                       // 当前这次运行里选着的优先
        } else {
            String saved = readSelectedInstance();   // 其次恢复上次的选择
            if (!saved.isEmpty()) {
                for (InstalledVersion v : list) {
                    if (v.id.equals(saved)) {
                        pick = v;
                        break;
                    }
                }
            }
            if (pick == null && !list.isEmpty()) {
                pick = list.get(0);
            }
        }
        if (pick != null) {
            instanceBox.setSelectedSilently(pick);
            saveSelectedInstance(pick.id);
        }
        updateHomeHint();
    }

    private void updateHomeHint() {
        if (instanceBox == null || homeStatus == null) {
            return;
        }
        if (instanceBox.getSelected() == null) {
            homeStatus.setForeground(SUB);
            homeStatus.setText("还没有实例，去「下载」装一个");
        } else {
            homeStatus.setForeground(SUB);
            homeStatus.setText("就绪 · 点击右侧启动");
        }
    }

    /** 手动添加 Java 运行时（设置页/实例页需要时仍可手动指定）。 */
    private void onAddJava() {
        File picked = com.mcnewx.ui.FlatFileDialog.chooseOpen(this,
                "选择 Java 运行时（java.exe 或 JDK 目录）", null, true);
        if (picked == null) {
            return;
        }
        JavaRuntime added = JavaManager.INSTANCE.addJava(picked);
        if (added == null) {
            setHomeStatus("所选路径不是有效的 Java 运行时", true);
        } else {
            setHomeStatus("已添加 Java：" + added, false);
        }
    }

    private void setHomeStatus(String text, boolean error) {
        if (homeStatus != null) {
            homeStatus.setForeground(error ? ERROR : SUB);
            homeStatus.setText(text);
        }
    }

    /**
     * 选一个用来跑游戏的 Java。
     *
     * <p>设置页指定了具体运行时就用它（失效会明确报错，不静默回退）；设为自动则按实例
     * json 里要求的 Java 主版本挑最小的可用运行时。绝不假设玩家电脑上装了某个固定版本。
     */
    private JavaRuntime resolveJava(int required) throws IOException {
        List<JavaRuntime> all = JavaManager.INSTANCE.detect();
        String cfg = com.mcnewx.game.LauncherConfig.java();
        if (!com.mcnewx.game.LauncherConfig.AUTO.equalsIgnoreCase(cfg)) {
            File home = new File(cfg).getAbsoluteFile();
            for (JavaRuntime rt : all) {
                if (rt.getHome().getAbsoluteFile().equals(home)) {
                    if (rt.getMajor() > 0 && rt.getMajor() < required) {
                        throw new IOException("设置里指定的 Java " + rt.getMajor()
                                + " 低于该实例要求的 Java " + required + "，请到设置页换一个或改回自动");
                    }
                    return rt;
                }
            }
            JavaRuntime added = JavaManager.INSTANCE.addJava(home);
            if (added != null && (added.getMajor() <= 0 || added.getMajor() >= required)) {
                return added;
            }
            throw new IOException("设置里指定的 Java 不可用：" + home.getPath() + "，请到设置页重新选择");
        }
        JavaRuntime auto = JavaManager.pickFor(all, required);
        if (auto == null) {
            throw new IOException("这台电脑上没有找到可用的 Java " + required
                    + "（或更高版本）——请在设置页「游戏 Java」里指定一个，或先装一个 JDK");
        }
        return auto;
    }

    /** 启动当前选中实例。 */
    private void onStart() {
        InstalledVersion target = instanceBox.getSelected();
        if (target == null) {
            setHomeStatus("还没有可用实例，请先到「下载」安装", true);
            return;
        }
        if (AuthManager.INSTANCE.getCurrent() == null) {
            setHomeStatus("请先登录账号（侧边栏「账户」）", true);
            return;
        }
        startButton.setEnabled(false);
        setHomeStatus("正在启动 " + target.id + " ...", false);
        new Thread(() -> {
            try {
                GameInstaller installer = new GameInstaller(GAME_DIR);
                InstallResult res = installer.resultOf(target.id);

                int required = res.requiredJavaMajor == null ? 8 : res.requiredJavaMajor;
                JavaRuntime chosen = resolveJava(required);

                final JavaRuntime runtime = chosen;
                // 隔离按实例判定：实例目录里有 .isolate 标记就按它，没有就跟随全局默认
                boolean isolated = com.mcnewx.game.InstanceSettings
                        .isIsolated(GAME_DIR, res.versionId, ISOLATE);
                Process p = new GameLauncher().launch(GAME_DIR, res,
                        AuthManager.INSTANCE.getCurrent(), runtime.getHome(), isolated);
                SwingUtilities.invokeLater(() -> {
                    setHomeStatus("已用 Java " + runtime.getMajor() + " 启动 " + target.id
                            + "（PID " + p.pid() + "）", false);
                    startButton.setEnabled(true);
                    if (com.mcnewx.game.LauncherConfig.minimizeAfterLaunch()) {
                        java.awt.Window w = SwingUtilities.getWindowAncestor(this);
                        if (w instanceof java.awt.Frame frame) {
                            frame.setState(java.awt.Frame.ICONIFIED);
                        }
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    setHomeStatus("启动失败：" + ex.getMessage(), true);
                    startButton.setEnabled(true);
                });
            }
        }).start();
    }

    // ================= 账户页 =================

    private JPanel buildAccount() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(20, 26, 20, 26));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("账户");
        title.setForeground(TEXT);
        title.setFont(new Font("微软雅黑", Font.BOLD, 20));
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = new JLabel("管理启动游戏使用的账号");
        sub.setForeground(SUB);
        sub.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        sub.setAlignmentX(LEFT_ALIGNMENT);
        head.add(title);
        head.add(Box.createVerticalStrut(4));
        head.add(sub);
        page.add(head, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(18, 0, 0, 0));

        JPanel card = new JPanel(new BorderLayout(16, 0));
        card.setOpaque(true);
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1),
                BorderFactory.createEmptyBorder(18, 20, 18, 20)));
        card.setMaximumSize(new Dimension(560, 112));
        card.setAlignmentX(LEFT_ALIGNMENT);

        JPanel portrait = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(ACCENT);
                g2.fillOval(0, 0, 48, 48);
                g2.setColor(new Color(255, 255, 255, 235));
                g2.fillOval(16, 10, 16, 16);
                g2.fillArc(8, 24, 32, 32, 0, 180);
                g2.dispose();
            }
        };
        portrait.setOpaque(false);
        portrait.setPreferredSize(new Dimension(48, 48));
        card.add(portrait, BorderLayout.WEST);

        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
        accountLabel = new JLabel();
        accountLabel.setForeground(TEXT);
        accountLabel.setFont(new Font("微软雅黑", Font.BOLD, 15));
        accountLabel.setAlignmentX(LEFT_ALIGNMENT);
        accountDetail = new JLabel();
        accountDetail.setForeground(SUB);
        accountDetail.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        accountDetail.setAlignmentX(LEFT_ALIGNMENT);
        texts.add(Box.createVerticalGlue());
        texts.add(accountLabel);
        texts.add(Box.createVerticalStrut(4));
        texts.add(accountDetail);
        texts.add(Box.createVerticalGlue());
        card.add(texts, BorderLayout.CENTER);

        accountBtn = new JButton();
        accountBtn.setFocusPainted(false);
        accountBtn.setBorderPainted(false);
        accountBtn.setOpaque(true);
        accountBtn.setBackground(ACCENT_DARK);
        accountBtn.setForeground(Color.WHITE);
        accountBtn.setFont(new Font("微软雅黑", Font.BOLD, 13));
        accountBtn.setPreferredSize(new Dimension(108, 34));
        accountBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        accountBtn.addActionListener(e -> openLogin());
        JPanel btnBox = new JPanel(new GridBagLayout());
        btnBox.setOpaque(false);
        btnBox.add(accountBtn);
        card.add(btnBox, BorderLayout.EAST);

        body.add(card);
        body.add(Box.createVerticalStrut(14));

        JLabel note = new JLabel("当前仅支持离线登录（用户名即游戏内昵称，无需密码）。正版 Microsoft 登录待接入。");
        note.setForeground(SUB);
        note.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        note.setAlignmentX(LEFT_ALIGNMENT);
        body.add(note);
        body.add(Box.createVerticalGlue());
        page.add(body, BorderLayout.CENTER);
        return page;
    }

    private void refreshAccount() {
        AccountSession cur = AuthManager.INSTANCE.getCurrent();
        if (cur == null) {
            accountLabel.setText("未登录");
            accountDetail.setText("离线模式 · 点击右侧登录");
            accountBtn.setText("登录");
        } else {
            accountLabel.setText(cur.getUsername());
            accountDetail.setText("离线模式 · 进度保存在本地");
            accountBtn.setText("切换账号");
        }
    }

    private void openLogin() {
        new com.mcnewx.ui.AccountsDialog(SwingUtilities.getWindowAncestor(this), () -> {
            refreshAccount();
            Window w = SwingUtilities.getWindowAncestor(this);
            if (w instanceof MainWindow) {
                ((MainWindow) w).refreshSidebarAccount();
            }
        }).setVisible(true);
    }

    /** 已安装实例（首页下拉里的条目）。 */
    private static final class InstalledVersion {
        final String id;
        final long sizeBytes;

        InstalledVersion(String id, long sizeBytes) {
            this.id = id;
            this.sizeBytes = sizeBytes;
        }

        @Override
        public String toString() {
            return id;
        }
    }
}
