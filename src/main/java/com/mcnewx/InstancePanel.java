package com.mcnewx;

import com.mcnewx.util.DmclPaths;

import com.mcnewx.game.GameInstaller;
import com.mcnewx.game.VersionManifest;
import com.mcnewx.ui.Card;
import com.mcnewx.ui.Dialogs;
import com.mcnewx.ui.FlatButton;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 实例页：左边是游戏文件夹（.minecraft 级别），右边是选中文件夹里的实例。
 *
 * <p>文件夹来源：本启动器自带的 {@code .minecraft}、按系统路径自动找到的官方启动器目录
 * （{@code %APPDATA%\.minecraft}，不写死绝对路径）、以及用户手动添加的目录（持久化在
 * {@code launcher_data/game-dirs.txt}）。切换文件夹即切换当前游戏目录，右边实例列表随之刷新。
 * <p>下方保留文件浏览，可直接看该文件夹里的 versions / mods / saves / logs 等结构。
 */
public class InstancePanel extends JPanel {

    private static final Color BG = new Color(245, 246, 248);
    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color ERROR_COLOR = new Color(220, 38, 38);
    private static final Color RELEASE = new Color(34, 197, 94);
    private static final Color SNAPSHOT = new Color(234, 88, 12);
    private static final Color OLD_BETA = new Color(147, 114, 239);

    private static final File GAME_DIRS_FILE = DmclPaths.dataFile("game-dirs.txt");

    /** 已安装实例。 */
    static final class InstalledVersion {
        final String id;
        final String type;
        final File dir;
        final long size;
        final long lastModified;

        InstalledVersion(String id, String type, File dir, long size, long lastModified) {
            this.id = id;
            this.type = type;
            this.dir = dir;
            this.size = size;
            this.lastModified = lastModified;
        }
    }

    /** 一个游戏文件夹。 */
    static final class GameFolder {
        final File dir;
        final String label;
        final int count;

        GameFolder(File dir, String label, int count) {
            this.dir = dir;
            this.label = label;
            this.count = count;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final DefaultListModel<GameFolder> folderModel = new DefaultListModel<>();
    private final JList<GameFolder> folderList = new JList<>(folderModel);
    private final DefaultListModel<InstalledVersion> model = new DefaultListModel<>();
    private final JList<InstalledVersion> list = new JList<>(model);
    private final JLabel statusLabel = new JLabel("正在扫描实例...");
    private final JButton refreshBtn = new JButton("刷新");

    private final JLabel detailTitle = new JLabel("还没有实例");
    private final JLabel detailPath = new JLabel(" ");
    private final JButton openBtn = flatButton("打开目录", TEXT);
    private final JButton modsBtn = flatButton("Mods 目录", TEXT);
    private final JButton reinstallBtn = flatButton("重装", TEXT);
    private final JButton deleteBtn = flatButton("删除", ERROR_COLOR);
    private final JButton goDownloadBtn = flatButton("去下载页", ACCENT);

    private File selectedInstanceDir;
    private Runnable onGoDownload;
    private boolean syncingFolders;

    public InstancePanel() {
        setOpaque(false); // 透出背后毛玻璃
        setLayout(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(18, 24, 12, 24));

        // ---- 标题区 ----
        JPanel head = new JPanel(new BorderLayout(12, 0));
        head.setOpaque(false);
        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("实例");
        title.setForeground(TEXT);
        title.setFont(new Font("微软雅黑", Font.BOLD, 20));
        title.setAlignmentX(LEFT_ALIGNMENT);
        statusLabel.setForeground(SUB);
        statusLabel.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        statusLabel.setAlignmentX(LEFT_ALIGNMENT);
        titleBox.add(title);
        titleBox.add(Box.createVerticalStrut(4));
        titleBox.add(statusLabel);
        head.add(titleBox, BorderLayout.WEST);

        refreshBtn.setFocusPainted(false);
        refreshBtn.setBorderPainted(false);
        refreshBtn.setOpaque(true);
        refreshBtn.setBackground(new Color(226, 229, 235));
        refreshBtn.setForeground(TEXT);
        refreshBtn.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        refreshBtn.setPreferredSize(new Dimension(72, 32));
        refreshBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        refreshBtn.addActionListener(e -> refreshAll());
        head.add(refreshBtn, BorderLayout.EAST);
        add(head, BorderLayout.NORTH);

        // ---- 左：游戏文件夹 ----
        JPanel leftBox = new JPanel(new BorderLayout(0, 8));
        leftBox.setOpaque(false);
        leftBox.setPreferredSize(new Dimension(236, 0));

        JLabel foldersTitle = new JLabel("游戏文件夹");
        foldersTitle.setForeground(SUB);
        foldersTitle.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        leftBox.add(foldersTitle, BorderLayout.NORTH);

        folderList.setFixedCellHeight(58);
        folderList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        folderList.setCellRenderer(new FolderCell());
        folderList.setBackground(Color.WHITE);
        folderList.setOpaque(false);
        folderList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !syncingFolders) {
                onFolderSelected();
            }
        });
        JScrollPane folderScroll = new JScrollPane(folderList);
        folderScroll.setBorder(null);
        folderScroll.setOpaque(false);
        folderScroll.getViewport().setOpaque(false);
        Card folderCard = new Card();
        folderCard.add(folderScroll, BorderLayout.CENTER);
        leftBox.add(folderCard, BorderLayout.CENTER);

        JButton addFolderBtn = flatButton("＋ 添加游戏文件夹", TEXT);
        addFolderBtn.setPreferredSize(new Dimension(236, 34));
        addFolderBtn.addActionListener(e -> addFolder());
        JPanel addWrap = new JPanel(new BorderLayout());
        addWrap.setOpaque(false);
        addWrap.add(addFolderBtn, BorderLayout.CENTER);
        leftBox.add(addWrap, BorderLayout.SOUTH);

        // ---- 右上：实例列表 ----
        JPanel instBox = new JPanel(new BorderLayout(0, 6));
        instBox.setOpaque(false);

        JPanel instHead = new JPanel(new BorderLayout(8, 0));
        instHead.setOpaque(false);
        JPanel detailBox = new JPanel();
        detailBox.setOpaque(false);
        detailBox.setLayout(new BoxLayout(detailBox, BoxLayout.Y_AXIS));
        detailTitle.setForeground(TEXT);
        detailTitle.setFont(new Font("微软雅黑", Font.BOLD, 14));
        detailTitle.setAlignmentX(LEFT_ALIGNMENT);
        detailPath.setForeground(SUB);
        detailPath.setFont(new Font("微软雅黑", Font.PLAIN, 11));
        detailPath.setAlignmentX(LEFT_ALIGNMENT);
        detailBox.add(detailTitle);
        detailBox.add(Box.createVerticalStrut(3));
        detailBox.add(detailPath);
        instHead.add(detailBox, BorderLayout.CENTER);
        instBox.add(instHead, BorderLayout.NORTH);

        list.setFixedCellHeight(62);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new VersionCell());
        list.setBackground(Color.WHITE);
        list.setOpaque(false);
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !syncingFolders) {
                onSelectInstance();
            }
        });
        JScrollPane instScroll = new JScrollPane(list);
        instScroll.setBorder(null);
        instScroll.setOpaque(false);
        instScroll.getViewport().setOpaque(false);
        Card instCard = new Card();
        instCard.add(instScroll, BorderLayout.CENTER);
        instBox.add(instCard, BorderLayout.CENTER);

        JPanel ops = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        ops.setOpaque(false);
        ops.add(openBtn);
        ops.add(modsBtn);
        ops.add(reinstallBtn);
        ops.add(deleteBtn);
        ops.add(goDownloadBtn);
        instBox.add(ops, BorderLayout.SOUTH);

        // ---- 左 文件夹 / 右 实例 ----
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftBox, instBox);
        com.mcnewx.ui.FlatTheme.flatSplit(mainSplit, 10);   // 去掉默认那条厚重 3D 分割边
        mainSplit.setDividerLocation(236);
        add(mainSplit, BorderLayout.CENTER);

        // ---- 按钮 ----
        openBtn.addActionListener(e -> {
            if (selectedInstanceDir != null) {
                openInDesktop(selectedInstanceDir);
            } else {
                openInDesktop(MainContentPanel.GAME_DIR);
            }
        });
        modsBtn.addActionListener(e -> openModsDir());
        reinstallBtn.addActionListener(e -> {
            InstalledVersion v = list.getSelectedValue();
            if (v != null) {
                reinstall(v.id);
            }
        });
        deleteBtn.addActionListener(e -> {
            InstalledVersion v = list.getSelectedValue();
            if (v != null) {
                deleteVersion(v);
            }
        });
        goDownloadBtn.addActionListener(e -> {
            if (onGoDownload != null) {
                onGoDownload.run();
            }
        });

        setDetailEnabled(false);
        refreshAll();
    }

    /** 设置"去下载页"引导回调（由主内容区注入）。 */
    public void setOnGoDownload(Runnable cb) {
        this.onGoDownload = cb;
    }

    private static File gameDir() {
        return MainContentPanel.GAME_DIR;
    }

    // ---------------- 刷新 ----------------

    /** 重建文件夹列表 + 扫当前文件夹的实例 + 刷新文件浏览。 */
    public void refreshAll() {
        List<File> candidates = discoverFolders();
        List<GameFolder> folders = new ArrayList<>();
        for (File f : candidates) {
            folders.add(new GameFolder(f, labelFor(f), countInstances(f)));
        }

        syncingFolders = true;
        folderModel.clear();
        int select = -1;
        for (int i = 0; i < folders.size(); i++) {
            folderModel.addElement(folders.get(i));
            if (sameDir(folders.get(i).dir, gameDir())) {
                select = i;
            }
        }
        if (select >= 0) {
            folderList.setSelectedIndex(select);
        }
        syncingFolders = false;

        detailPath.setText(gameDir().getAbsolutePath());
        scanInstances();
    }

    /** 发现可用的游戏文件夹：本启动器 + 系统里能找得到的官方/其它目录 + 用户添加过的。 */
    private static List<File> discoverFolders() {
        List<File> out = new ArrayList<>();
        Set<String> seen = new java.util.LinkedHashSet<>();

        addCandidate(out, seen, MainContentPanel.DEFAULT_GAME_DIR, false);
        addCandidate(out, seen, gameDir(), false);

        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isEmpty()) {
            addCandidate(out, seen, new File(appData, ".minecraft"), true);
        }
        String home = System.getProperty("user.home");
        if (home != null && !home.isEmpty()) {
            addCandidate(out, seen, new File(home, ".minecraft"), true);
        }

        for (File f : readSavedFolders()) {
            addCandidate(out, seen, f, true);
        }
        return out;
    }

    private static void addCandidate(List<File> out, Set<String> seen, File dir, boolean mustExist) {
        if (dir == null) {
            return;
        }
        File abs = dir.getAbsoluteFile();
        String key = abs.getAbsolutePath().toLowerCase();
        if (!seen.add(key)) {
            return;
        }
        if (mustExist && !abs.isDirectory()) {
            return;
        }
        out.add(abs);
    }

    private static String labelFor(File dir) {
        if (sameDir(dir, MainContentPanel.DEFAULT_GAME_DIR)) {
            return "本启动器";
        }
        String appData = System.getenv("APPDATA");
        if (appData != null && sameDir(dir, new File(appData, ".minecraft"))) {
            return "官方启动器";
        }
        String name = dir.getName();
        return name.isEmpty() ? dir.getAbsolutePath() : name;
    }

    private static boolean sameDir(File a, File b) {
        return a != null && b != null
                && a.getAbsolutePath().equalsIgnoreCase(b.getAbsolutePath());
    }

    /** 只数 versions 下"目录 + 同名 json"的实例，不做全量大小统计，保证切文件夹不卡。 */
    private static int countInstances(File dir) {
        File[] subs = new File(dir, "versions").listFiles(File::isDirectory);
        if (subs == null) {
            return 0;
        }
        int n = 0;
        for (File d : subs) {
            if (new File(d, d.getName() + ".json").isFile()) {
                n++;
            }
        }
        return n;
    }

    private void scanInstances() {
        List<InstalledVersion> found = scanInstalled(gameDir());
        syncingFolders = true;
        model.clear();
        for (InstalledVersion v : found) {
            model.addElement(v);
        }
        list.clearSelection();
        syncingFolders = false;

        if (found.isEmpty()) {
            selectedInstanceDir = null;
            detailTitle.setText("这个文件夹里还没有实例");
            setDetailEnabled(false);
            setStatus("没有实例——去「下载」页新建一个", false);
        } else {
            setStatus("共 " + found.size() + " 个实例（同一版本可改名并存多份）", false);
            list.setSelectedIndex(0);
            onSelectInstance();
        }
    }

    /** 切换文件夹后重新扫描并选中第一个文件夹。 */
    private void onFolderSelected() {
        GameFolder f = folderList.getSelectedValue();
        if (f == null) {
            return;
        }
        if (sameDir(f.dir, gameDir())) {
            return;
        }
        if (!MainContentPanel.setGameDir(f.dir)) {
            setStatus("切换失败：该文件夹不可用", true);
            return;
        }
        refreshAll();
    }

    /** 添加文件夹：选一个 .minecraft，记下来并切过去。 */
    private void addFolder() {
        File dir = com.mcnewx.ui.FlatFileDialog.chooseDir(this,
                "选择游戏文件夹（.minecraft）", gameDir());
        if (dir == null) {
            return;
        }
        if (!dir.isDirectory()) {
            return;
        }
        List<File> saved = readSavedFolders();
        if (!contains(saved, dir)) {
            saved.add(dir.getAbsoluteFile());
            writeSavedFolders(saved);
        }
        if (!MainContentPanel.setGameDir(dir)) {
            setStatus("切换失败：该文件夹不可写", true);
            return;
        }
        setStatus("已切换到 " + dir.getName(), false);
        refreshAll();
    }

    private static boolean contains(List<File> list, File dir) {
        for (File f : list) {
            if (sameDir(f, dir)) {
                return true;
            }
        }
        return false;
    }

    private static List<File> readSavedFolders() {
        List<File> out = new ArrayList<>();
        if (!GAME_DIRS_FILE.isFile()) {
            return out;
        }
        try {
            for (String line : Files.readAllLines(GAME_DIRS_FILE.toPath(), StandardCharsets.UTF_8)) {
                String p = line.trim();
                if (p.isEmpty()) {
                    continue;
                }
                File f = new File(p);
                if (f.isDirectory()) {
                    out.add(f.getAbsoluteFile());
                }
            }
        } catch (IOException ignored) {
            // 读不出来就当没有历史记录
        }
        return out;
    }

    private static void writeSavedFolders(List<File> dirs) {
        try {
            File parent = GAME_DIRS_FILE.getAbsoluteFile().getParentFile();
            if (parent != null && !parent.isDirectory()) {
                parent.mkdirs();
            }
            StringBuilder sb = new StringBuilder();
            for (File f : dirs) {
                sb.append(f.getAbsolutePath()).append('\n');
            }
            Files.write(GAME_DIRS_FILE.toPath(),
                    sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // 写失败不影响当前会话
        }
    }

    // ---------------- 扫描 / 元数据 ----------------

    private static List<InstalledVersion> scanInstalled(File gameDir) {
        File[] dirs = new File(gameDir, "versions").listFiles(File::isDirectory);
        List<InstalledVersion> out = new ArrayList<>();
        if (dirs == null) {
            return out;
        }
        for (File dir : dirs) {
            String id = dir.getName();
            File json = new File(dir, id + ".json");
            if (!json.isFile()) {
                continue;
            }
            out.add(new InstalledVersion(id, readType(json), dir, folderSize(dir), dir.lastModified()));
        }
        out.sort((a, b) -> b.lastModified != a.lastModified
                ? Long.compare(b.lastModified, a.lastModified)
                : a.id.compareTo(b.id));
        return out;
    }

    private static String readType(File json) {
        try {
            String text = Files.readString(json.toPath(), StandardCharsets.UTF_8);
            String t = com.mcnewx.util.TextUtil.grep(text,
                    "\"type\"\\s*:\\s*\"(release|snapshot|old_beta|old_alpha)\"");
            return t == null ? "" : t;
        } catch (IOException e) {
            return "";
        }
    }

    private static long folderSize(File dir) {
        long total = 0;
        File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        for (File f : files) {
            total += f.isDirectory() ? folderSize(f) : f.length();
        }
        return total;
    }

    // ---------------- 选中 / 浏览 ----------------

    private void setDetailEnabled(boolean enabled) {
        openBtn.setEnabled(true);
        modsBtn.setEnabled(enabled);
        reinstallBtn.setEnabled(enabled);
        deleteBtn.setEnabled(enabled);
    }

    private void onSelectInstance() {
        InstalledVersion v = list.getSelectedValue();
        if (v == null) {
            return;
        }
        selectedInstanceDir = v.dir;
        detailTitle.setText(v.id + "  ·  " + typeText(v.type));
        detailPath.setText(gameDir().getAbsolutePath());
        modsBtn.setEnabled(true);
        reinstallBtn.setEnabled(true);
        deleteBtn.setEnabled(true);
    }

    // ---------------- 渲染 ----------------

    /** 文件夹行：名称 + 路径 + 实例数。 */
    private static final class FolderCell extends JPanel implements ListCellRenderer<GameFolder> {
        private final JLabel nameL = new JLabel();
        private final JLabel pathL = new JLabel();
        private final JLabel countL = new JLabel();

        FolderCell() {
            setLayout(new BorderLayout(6, 0));
            setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 10));
            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            nameL.setFont(new Font("微软雅黑", Font.BOLD, 13));
            pathL.setFont(new Font("微软雅黑", Font.PLAIN, 10));
            text.add(nameL);
            text.add(Box.createVerticalStrut(2));
            text.add(pathL);
            add(text, BorderLayout.CENTER);
            countL.setFont(new Font("微软雅黑", Font.PLAIN, 10));
            countL.setForeground(SUB);
            add(countL, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends GameFolder> l,
                                                      GameFolder f, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            nameL.setText(f.label);
            nameL.setForeground(TEXT);
            pathL.setText(abbreviate(f.dir.getAbsolutePath(), 26));
            pathL.setForeground(SUB);
            countL.setText(f.count + " 个");
            setBackground(isSelected ? new Color(220, 245, 228) : Color.WHITE);
            return this;
        }
    }

    /** 实例行：id + 类型 + 大小/时间。 */
    private static final class VersionCell extends JPanel implements ListCellRenderer<InstalledVersion> {
        private final JLabel idL = new JLabel();
        private final JLabel typeL = new JLabel();
        private final JLabel metaL = new JLabel();

        VersionCell() {
            setLayout(new BorderLayout(0, 2));
            setBorder(BorderFactory.createEmptyBorder(7, 12, 7, 12));
            JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            top.setOpaque(false);
            idL.setFont(new Font("微软雅黑", Font.BOLD, 14));
            typeL.setFont(new Font("微软雅黑", Font.PLAIN, 11));
            top.add(idL);
            top.add(typeL);
            metaL.setFont(new Font("微软雅黑", Font.PLAIN, 11));
            add(top, BorderLayout.NORTH);
            add(metaL, BorderLayout.SOUTH);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends InstalledVersion> l,
                                                      InstalledVersion v, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            idL.setText(v.id);
            idL.setForeground(TEXT);
            typeL.setText(typeText(v.type));
            typeL.setForeground(typeColor(v.type));
            metaL.setText(formatSize(v.size) + "  ·  " + formatTime(v.lastModified)
                    + (com.mcnewx.game.InstanceSettings.isMarked(v.dir) ? "  ·  版本隔离" : ""));
            metaL.setForeground(SUB);
            setBackground(isSelected ? new Color(220, 245, 228) : Color.WHITE);
            return this;
        }
    }

    // ---------------- 操作 ----------------

    private void openModsDir() {
        File mods = new File(gameDir(), "mods");
        mods.mkdirs();
        openInDesktop(mods);
    }

    private void openInDesktop(File f) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(f);
            } else {
                setStatus("当前系统不支持打开目录", true);
            }
        } catch (IOException ex) {
            setStatus("打开失败：" + ex.getMessage(), true);
        }
    }

    private void reinstall(String id) {
        setStatus("正在准备重装 " + id + " ...", false);
        new Thread(() -> {
            try {
                VersionManifest.Version target = null;
                for (VersionManifest.Version v : VersionManifest.fetchAll()) {
                    if (v.id.equals(id)) {
                        target = v;
                        break;
                    }
                }
                if (target == null) {
                    SwingUtilities.invokeLater(() -> setStatus(
                            "版本清单中没有「" + id + "」——自定义实例名无法按清单重装，"
                                    + "可在下载页用同名重新安装", true));
                    return;
                }
                GameInstaller installer = new GameInstaller(gameDir());
                installer.install(target, id, true,
                        msg -> SwingUtilities.invokeLater(() -> setStatus("重装 " + id + "：" + msg, false)));
                SwingUtilities.invokeLater(() -> {
                    setStatus("重装完成：" + id, false);
                    refreshAll();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> setStatus("重装失败：" + ex.getMessage(), true));
            }
        }).start();
    }

    private void deleteVersion(InstalledVersion v) {
        if (!Dialogs.confirm(this, "删除实例",
                "确定删除实例「" + v.id + "」吗？\n"
                        + "将删除目录：" + v.dir.getAbsolutePath() + "\n"
                        + "（游戏存档保存在 saves 目录，不受影响）")) {
            return;
        }
        setStatus("正在删除 " + v.id + " ...", false);
        new Thread(() -> {
            try {
                deleteRecursively(v.dir);
                SwingUtilities.invokeLater(() -> {
                    setStatus("已删除：" + v.id, false);
                    refreshAll();
                });
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> setStatus("删除失败：" + ex.getMessage(), true));
            }
        }).start();
    }

    private static void deleteRecursively(File dir) throws IOException {
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) {
                    deleteRecursively(f);
                } else {
                    Files.deleteIfExists(f.toPath());
                }
            }
        }
        Files.deleteIfExists(dir.toPath());
    }

    // ---------------- 小工具 ----------------

    private static String abbreviate(String text, int max) {
        if (text == null) {
            return "";
        }
        if (text.length() <= max) {
            return text;
        }
        int head = (max - 3) / 2;
        int tail = max - 3 - head;
        return text.substring(0, head) + "..." + text.substring(text.length() - tail);
    }

    private static JButton flatButton(String text, Color fg) {
        JButton b = new FlatButton(text, new Color(226, 229, 235), fg, 8, 12);
        b.setPreferredSize(new Dimension(86, 28));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    private static String typeText(String type) {
        switch (type) {
            case "release":
                return "正式版";
            case "snapshot":
                return "快照";
            case "old_beta":
                return "旧测试版";
            case "old_alpha":
                return "旧预览版";
            default:
                return type;
        }
    }

    private static Color typeColor(String type) {
        switch (type) {
            case "release":
                return RELEASE;
            case "snapshot":
                return SNAPSHOT;
            case "old_beta":
            case "old_alpha":
                return OLD_BETA;
            default:
                return SUB;
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024 * 1024) {
            return String.format("%.1f MB", bytes / 1024.0 / 1024.0);
        }
        return String.format("%.1f GB", bytes / 1024.0 / 1024.0 / 1024.0);
    }

    private static String formatTime(long millis) {
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm");
        return fmt.format(new java.util.Date(millis));
    }

    private void setStatus(String text, boolean error) {
        statusLabel.setText(text);
        statusLabel.setForeground(error ? ERROR_COLOR : SUB);
    }
}
