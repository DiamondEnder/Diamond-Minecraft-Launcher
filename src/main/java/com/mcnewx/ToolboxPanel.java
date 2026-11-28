package com.mcnewx;

import com.mcnewx.util.DmclPaths;

import com.mcnewx.game.ErrorFinder;
import com.mcnewx.ui.Card;
import com.mcnewx.ui.Dialogs;
import com.mcnewx.ui.FlatButton;
import com.mcnewx.ui.FlatDialog;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.Desktop;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 工具箱页：Eind-DX 错误诊断 + 维护工具 + 游戏辅助 + 通用工具。
 *
 * <p><b>Eind-DX</b>：一键扫描日志/崩溃报告做规则诊断，并查看上次报告。
 * <p><b>维护工具</b>：查看启动日志、导出诊断包（logs + crash-reports + javas.json 打包 zip）、
 * 备份设置 / 恢复设置（launcher_data 打包/解包）。
 * <p><b>游戏辅助</b>：备份存档（saves 打包 zip）、整理资源包（列表 + 打开目录）、打开 Mods 目录。
 * <p><b>通用工具</b>：图片尺寸压缩、文件 SHA-1 校验、文本编码转换（非 MC 相关，启动器作为工具集合体）。
 * 耗时操作在工作线程执行；恢复设置与覆盖类操作先弹确认框。
 */
public class ToolboxPanel extends JPanel {

    private static final Color BG = new Color(245, 246, 248);
    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color ERROR = new Color(220, 38, 38);

    private static final File LAUNCHER_DATA = DmclPaths.data();

    /** 游戏目录随时可在「实例」页切换，每次用的时候现取，不缓存成常量。 */
    private static File gameDir() {
        return MainContentPanel.GAME_DIR;
    }

    /**
     * 诊断扫描目录：开启版本隔离后，游戏日志写在 {@code versions/<实例>/logs}，
     * 这里挑最近一次真正启动过的实例，让 Eind-DX 读到的是最新那份日志。
     */
    private static File diagnoseDir() {
        File root = gameDir();
        if (!MainContentPanel.ISOLATE) {
            return root;
        }
        File[] dirs = new File(root, "versions").listFiles(File::isDirectory);
        if (dirs == null) {
            return root;
        }
        File newest = null;
        long newestTime = 0L;
        for (File d : dirs) {
            File log = new File(new File(d, "logs"), "latest.log");
            if (log.isFile() && log.lastModified() > newestTime) {
                newestTime = log.lastModified();
                newest = d;
            }
        }
        return newest != null ? newest : root;
    }

    private final JLabel statusLabel = new JLabel("工具箱");

    public ToolboxPanel() {
        setOpaque(false); // 透出背后毛玻璃
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(18, 24, 12, 24));

        // ---- 标题 ----
        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("工具箱");
        title.setForeground(TEXT);
        title.setFont(new Font("微软雅黑", Font.BOLD, 20));
        title.setAlignmentX(LEFT_ALIGNMENT);
        statusLabel.setForeground(SUB);
        statusLabel.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        statusLabel.setAlignmentX(LEFT_ALIGNMENT);
        head.add(title);
        head.add(Box.createVerticalStrut(4));
        head.add(statusLabel);
        add(head, BorderLayout.NORTH);

        // ---- 工具卡片区 ----
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));

        body.add(sectionLabel("Eind-DX 错误诊断"));
        body.add(Box.createVerticalStrut(8));
        body.add(toolRow(
                toolCard("一键错误诊断",
                        "扫描 latest.log / launcher-output.log / crash-reports，识别 Mod 冲突、"
                                + "依赖缺失、Java 版本、内存、显卡等常见故障并给出处理建议。",
                        button("诊断", () -> diagnose()))));
        body.add(Box.createVerticalStrut(10));
        body.add(toolRow(
                toolCard("查看上次诊断报告",
                        "打开 logs/eind-dx-report.txt（上次一键诊断生成的完整结论）。",
                        button("查看", () -> viewLastReport()))));

        body.add(Box.createVerticalStrut(18));
        body.add(sectionLabel("维护工具"));
        body.add(Box.createVerticalStrut(8));
        body.add(toolRow(
                toolCard("查看启动日志",
                        "读取游戏目录 logs/launcher-output.log，排查启动报错。",
                        button("查看", () -> showLogs()))));
        body.add(Box.createVerticalStrut(10));
        body.add(toolRow(
                toolCard("导出诊断包",
                        "把日志、崩溃报告和 Java 配置打包成 zip，便于反馈问题。",
                        button("导出", () -> exportDiagnostics()))));
        body.add(Box.createVerticalStrut(10));
        body.add(toolRow(
                toolCard("备份 / 恢复设置",
                        "打包 launcher_data（Java 路径等）为 zip；恢复时需重启启动器生效。",
                        button("备份", () -> backupSettings()),
                        button("恢复", () -> restoreSettings()))));

        body.add(Box.createVerticalStrut(18));
        body.add(sectionLabel("游戏辅助"));
        body.add(Box.createVerticalStrut(8));
        body.add(toolRow(
                toolCard("备份存档",
                        "把 minecraft/saves 下所有存档打包成 zip，防止意外丢失。",
                        button("备份", () -> backupSaves()))));
        body.add(Box.createVerticalStrut(10));
        body.add(toolRow(
                toolCard("整理资源包",
                        "查看 minecraft/resourcepacks 下的资源包列表并打开目录。",
                        button("查看", () -> showResourcePacks()))));
        body.add(Box.createVerticalStrut(10));
        body.add(toolRow(
                toolCard("打开 Mods 目录",
                        "直接打开 minecraft/mods 目录，手动放入 Mod 文件。",
                        button("打开", () -> openModsDir()))));

        body.add(Box.createVerticalStrut(18));
        body.add(sectionLabel("通用工具（非 MC）"));
        body.add(Box.createVerticalStrut(8));
        body.add(toolRow(
                toolCard("图片尺寸压缩",
                        "批量把图片长边缩到 1920px 以内，输出到所选目录的 _compressed 子目录。",
                        button("选择目录", () -> compressImages()))));
        body.add(Box.createVerticalStrut(10));
        body.add(toolRow(
                toolCard("文件哈希校验",
                        "计算文件的 SHA-1 并复制到剪贴板，用于校验下载完整性。",
                        button("选择文件", () -> hashFile()))));
        body.add(Box.createVerticalStrut(10));
        body.add(toolRow(
                toolCard("文本编码转换",
                        "在 UTF-8 与 GBK 之间转换文本文件，转换结果另存为新文件。",
                        button("选择文件", () -> convertEncoding()))));

        JScrollPane scroll = new JScrollPane(body);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(scroll, BorderLayout.CENTER);
    }

    // ---------------- 组件 ----------------

    private JLabel sectionLabel(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(TEXT);
        l.setFont(new Font("微软雅黑", Font.BOLD, 15));
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    /** 一行放一到两张卡片（FlowLayout 左对齐，超宽自动换行）。 */
    private JPanel toolRow(JComponent... cards) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        row.setOpaque(false);
        for (JComponent c : cards) {
            row.add(c);
        }
        row.setAlignmentX(LEFT_ALIGNMENT);
        return row;
    }

    private Card toolCard(String name, String desc, JButton... actions) {
        Card card = new Card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setPreferredSize(new Dimension(340, 132));

        JLabel nameL = new JLabel(name);
        nameL.setForeground(TEXT);
        nameL.setFont(new Font("微软雅黑", Font.BOLD, 14));
        nameL.setAlignmentX(LEFT_ALIGNMENT);
        JLabel descL = new JLabel("<html>" + desc.replace("<", "&lt;").replace(">", "&gt;") + "</html>");
        descL.setForeground(SUB);
        descL.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        descL.setAlignmentX(LEFT_ALIGNMENT);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        btnRow.setOpaque(false);
        for (JButton b : actions) {
            btnRow.add(b);
        }
        btnRow.setAlignmentX(LEFT_ALIGNMENT);

        card.add(nameL);
        card.add(Box.createVerticalStrut(6));
        card.add(descL);
        card.add(Box.createVerticalStrut(10));
        card.add(btnRow);
        return card;
    }

    private JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setOpaque(true);
        b.setBackground(new Color(226, 229, 235));
        b.setForeground(TEXT);
        b.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        int w = Math.max(72, text.length() * 16 + 24);
        b.setPreferredSize(new Dimension(w, 28));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> action.run());
        return b;
    }

    // ---------------- Eind-DX 诊断 ----------------

    /** 一键诊断：扫描日志与崩溃报告，生成报告并落盘。 */
    private void diagnose() {
        setStatus("正在扫描日志并诊断...", false);
        new Thread(() -> {
            ErrorFinder.Report report = ErrorFinder.analyze(diagnoseDir());
            File saved = null;
            try {
                saved = ErrorFinder.writeReport(gameDir(), report);
            } catch (IOException ignored) {
                // 报告落盘失败不影响弹窗展示
            }
            final File savedFile = saved;
            SwingUtilities.invokeLater(() -> {
                setStatus("诊断完成：" + report.summary(), false);
                showReportDialog(report.toText(), savedFile);
            });
        }).start();
    }

    /** 查看上次诊断报告（logs/eind-dx-report.txt）。 */
    private void viewLastReport() {
        File report = new File(gameDir(), "logs/eind-dx-report.txt");
        if (!report.isFile()) {
            Dialogs.info(this, "查看诊断报告", "还没有诊断报告，请先点「一键错误诊断」。");
            return;
        }
        try {
            showReportDialog(Files.readString(report.toPath(), StandardCharsets.UTF_8), report);
        } catch (IOException ex) {
            setStatus("读取报告失败：" + ex.getMessage(), true);
        }
    }

    private void showReportDialog(String text, File savedFile) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        area.setBackground(Color.WHITE);
        area.setCaretPosition(0);

        FlatDialog dialog = new FlatDialog(SwingUtilities.getWindowAncestor(this), "Eind-DX 诊断报告");
        JPanel content = dialog.body();
        content.setBorder(BorderFactory.createEmptyBorder(46, 18, 18, 18));
        content.setLayout(new BorderLayout(8, 8));
        content.add(new JScrollPane(area), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        bottom.setOpaque(false);
        if (savedFile != null) {
            JLabel pathL = new JLabel("已保存：" + savedFile.getAbsolutePath());
            pathL.setForeground(SUB);
            pathL.setFont(new Font("微软雅黑", Font.PLAIN, 11));
            bottom.add(pathL);
        }
        JButton copy = flatButton("复制报告");
        copy.addActionListener(e -> {
            area.selectAll();
            area.copy();
        });
        JButton close = flatButton("关闭");
        close.addActionListener(e -> dialog.dispose());
        bottom.add(copy);
        bottom.add(close);
        content.add(bottom, BorderLayout.SOUTH);
        dialog.setSize(820, 620);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    // ---------------- 维护工具 ----------------

    private void showLogs() {
        File log = new File(gameDir(), "logs/launcher-output.log");
        if (!log.isFile()) {
            Dialogs.info(this, "查看启动日志",
                    "还没有启动日志（尚未启动过游戏，或日志文件不存在）。\n路径：" + log.getAbsolutePath());
            return;
        }
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font("Consolas", Font.PLAIN, 12));
        area.setBackground(Color.WHITE);
        loadLogInto(area, log);

        FlatDialog dialog = new FlatDialog(SwingUtilities.getWindowAncestor(this), "启动日志");
        JPanel content = dialog.body();
        content.setBorder(BorderFactory.createEmptyBorder(46, 18, 18, 18));
        content.setLayout(new BorderLayout(8, 8));
        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(224, 227, 233)));
        content.add(scroll, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        bottom.setOpaque(false);
        JButton refresh = flatButton("刷新");
        refresh.addActionListener(e -> loadLogInto(area, log));
        JButton copy = flatButton("复制全部");
        copy.addActionListener(e -> {
            area.selectAll();
            area.copy();
        });
        bottom.add(refresh);
        bottom.add(copy);
        content.add(bottom, BorderLayout.SOUTH);
        dialog.setSize(740, 540);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void loadLogInto(JTextArea area, File log) {
        try {
            String text = Files.readString(log.toPath(), StandardCharsets.UTF_8);
            if (text.length() > 400_000) {
                text = text.substring(text.length() - 400_000)
                        + "\n\n[日志过长，已截断，仅显示末尾 400KB]";
            }
            area.setText(text);
            area.setCaretPosition(0);
        } catch (IOException ex) {
            area.setText("读取日志失败：" + ex.getMessage());
        }
    }

    private void exportDiagnostics() {
        File zip = chooseSave("diamond-diagnostics-" + stamp() + ".zip", "导出诊断包");
        if (zip == null) {
            return;
        }
        runBusy("正在导出诊断包...", () -> {
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip))) {
                addDir(zos, new File(gameDir(), "logs"), "logs");
                addDir(zos, new File(gameDir(), "crash-reports"), "crash-reports");
                File javas = new File(LAUNCHER_DATA, "javas.json");
                if (javas.isFile()) {
                    zos.putNextEntry(new ZipEntry("javas.json"));
                    Files.copy(javas.toPath(), zos);
                    zos.closeEntry();
                }
            }
            SwingUtilities.invokeLater(() -> setStatus("诊断包已导出：" + zip.getAbsolutePath(), false));
        });
    }

    private void backupSettings() {
        File zip = chooseSave("diamond-settings-" + stamp() + ".zip", "备份设置");
        if (zip == null) {
            return;
        }
        runBusy("正在备份设置...", () -> {
            if (!LAUNCHER_DATA.isDirectory()) {
                throw new IOException("没有可备份的设置（launcher_data 不存在）");
            }
            zipDir(LAUNCHER_DATA, zip);
            SwingUtilities.invokeLater(() -> setStatus("设置已备份：" + zip.getAbsolutePath(), false));
        });
    }

    private void restoreSettings() {
        File zip = com.mcnewx.ui.FlatFileDialog.chooseOpen(this, "选择设置备份 zip", null, false);
        if (zip == null) {
            return;
        }
        if (!Dialogs.confirm(this, "恢复设置",
                "恢复设置将覆盖当前 launcher_data 目录（Java 路径列表等），确定继续吗？\n"
                        + "恢复后需要重启启动器生效。")) {
            return;
        }
        runBusy("正在恢复设置...", () -> {
            LAUNCHER_DATA.mkdirs();
            unzipSafe(zip, LAUNCHER_DATA);
            SwingUtilities.invokeLater(() ->
                    setStatus("设置已恢复，重启启动器后生效", false));
        });
    }

    // ---------------- 游戏辅助 ----------------

    private void backupSaves() {
        File saves = new File(gameDir(), "saves");
        if (!saves.isDirectory()) {
            Dialogs.info(this, "备份存档", "还没有存档目录（saves 不存在），无法备份。");
            return;
        }
        File zip = chooseSave("saves-backup-" + stamp() + ".zip", "备份存档");
        if (zip == null) {
            return;
        }
        runBusy("正在备份存档...", () -> {
            zipDir(saves, zip);
            SwingUtilities.invokeLater(() -> setStatus("存档已备份：" + zip.getAbsolutePath(), false));
        });
    }

    private void showResourcePacks() {
        File dir = new File(gameDir(), "resourcepacks");
        dir.mkdirs();
        File[] files = dir.listFiles();
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (files == null || files.length == 0) {
            lines.add("（resourcepacks 目录为空）");
        } else {
            for (File f : files) {
                lines.add(f.isDirectory() ? "[目录] " + f.getName()
                        : f.getName() + "  ·  " + formatSize(f.length()));
            }
        }
        FlatDialog dialog = new FlatDialog(SwingUtilities.getWindowAncestor(this), "资源包列表");
        JPanel content = dialog.body();
        content.setBorder(BorderFactory.createEmptyBorder(46, 18, 18, 18));
        content.setLayout(new BorderLayout(8, 8));
        JTextArea area = new JTextArea(String.join("\n", lines));
        area.setEditable(false);
        area.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        area.setBackground(Color.WHITE);
        content.add(new JScrollPane(area), BorderLayout.CENTER);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        bottom.setOpaque(false);
        JButton open = flatButton("打开目录");
        open.addActionListener(e -> {
            dialog.dispose();
            openInDesktop(dir);
        });
        bottom.add(open);
        content.add(bottom, BorderLayout.SOUTH);
        dialog.setSize(480, 440);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    /** 弹窗里的小按钮：灰底圆角，和白卡同一套语言。 */
    private static JButton flatButton(String text) {
        JButton b = new FlatButton(text, new Color(243, 245, 249), new Color(26, 29, 36), 8, 12);
        int w = b.getFontMetrics(b.getFont()).stringWidth(text) + 34;
        b.setPreferredSize(new Dimension(Math.max(80, w), 32));
        return b;
    }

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

    // ---------------- 通用工具（非 MC） ----------------

    /** 批量把所选目录下图片长边缩到 1920，输出到 _compressed 子目录。 */
    private void compressImages() {
        File dir = com.mcnewx.ui.FlatFileDialog.chooseDir(this, "选择图片文件夹", null);
        if (dir == null) {
            return;
        }
        runBusy("正在压缩图片...", () -> {
            File[] imgs = dir.listFiles((d, n) -> {
                String lower = n.toLowerCase();
                return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                        || lower.endsWith(".bmp");
            });
            if (imgs == null) {
                throw new IOException("目录不可读");
            }
            File outDir = new File(dir, "_compressed");
            outDir.mkdirs();
            int done = 0;
            int skipped = 0;
            for (File img : imgs) {
                BufferedImage src = ImageIO.read(img);
                if (src == null) {
                    continue;
                }
                int max = Math.max(src.getWidth(), src.getHeight());
                if (max <= 1920) {
                    skipped++;
                    continue;
                }
                double scale = 1920.0 / max;
                int w = Math.max(1, (int) (src.getWidth() * scale));
                int h = Math.max(1, (int) (src.getHeight() * scale));
                BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = dst.createGraphics();
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, w, h);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(src, 0, 0, w, h, null);
                g.dispose();
                String name = img.getName();
                int dot = name.lastIndexOf('.');
                String base = dot > 0 ? name.substring(0, dot) : name;
                File out = new File(outDir, base + "-1920.jpg");
                ImageIO.write(dst, "jpg", out);
                done++;
            }
            final int doneN = done;
            final int skippedN = skipped;
            SwingUtilities.invokeLater(() -> setStatus("图片压缩完成：" + doneN + " 张已压缩，"
                    + skippedN + " 张无需处理，输出：" + outDir.getAbsolutePath(), false));
        });
    }

    /** 计算文件 SHA-1 并复制到剪贴板。 */
    private void hashFile() {
        File f = com.mcnewx.ui.FlatFileDialog.chooseOpen(this, "选择要校验的文件", null, false);
        if (f == null) {
            return;
        }
        runBusy("正在计算 SHA-1...", () -> {
            String hash;
            try (InputStream in = new FileInputStream(f)) {
                MessageDigest md = MessageDigest.getInstance("SHA-1");
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    md.update(buf, 0, n);
                }
                StringBuilder sb = new StringBuilder();
                for (byte b : md.digest()) {
                    sb.append(String.format("%02x", b & 0xff));
                }
                hash = sb.toString();
            }
            final String h = hash;
            SwingUtilities.invokeLater(() -> {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new java.awt.datatransfer.StringSelection(h), null);
                setStatus("SHA-1 已复制到剪贴板：" + h, false);
            });
        });
    }

    /** 文本编码转换：UTF-8 → GBK 或 GBK → UTF-8，另存为新文件。 */
    private void convertEncoding() {
        File src = com.mcnewx.ui.FlatFileDialog.chooseOpen(this, "选择文本文件", null, false);
        if (src == null) {
            return;
        }
        int opt = Dialogs.choose(this, "文本编码转换", "选择转换方向：",
                "UTF-8 → GBK", "GBK → UTF-8");
        if (opt < 0) {
            return;
        }
        final boolean toGbk = opt == 0;
        runBusy("正在转换编码...", () -> {
            byte[] bytes = Files.readAllBytes(src.toPath());
            Charset gbk = Charset.forName("GBK");
            String text = new String(bytes, toGbk ? StandardCharsets.UTF_8 : gbk);
            File out = new File(src.getParentFile(),
                    src.getName() + (toGbk ? ".gbk.txt" : ".utf8.txt"));
            Files.writeString(out.toPath(), text, toGbk ? gbk : StandardCharsets.UTF_8);
            SwingUtilities.invokeLater(() ->
                    setStatus("编码转换完成：" + out.getAbsolutePath(), false));
        });
    }

    // ---------------- 通用 ----------------

    private File chooseSave(String defaultName, String title) {
        return com.mcnewx.ui.FlatFileDialog.chooseSave(this, title, null, defaultName);
    }

    /** 后台执行耗时任务；异常统一转状态提示。 */
    private void runBusy(String startMsg, ThrowingRunnable task) {
        setStatus(startMsg, false);
        new Thread(() -> {
            try {
                task.run();
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> setStatus("操作失败：" + ex.getMessage(), true));
            }
        }).start();
    }

    private void setStatus(String text, boolean error) {
        statusLabel.setText(text);
        statusLabel.setForeground(error ? ERROR : SUB);
    }

    private static String stamp() {
        return new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        return String.format("%.1f MB", bytes / 1024.0 / 1024.0);
    }

    /** 将目录打包为 zip（顶层条目为 name）。 */
    static void zipDir(File sourceDir, File zipFile) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            File[] files = sourceDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    addToZip(zos, f, f.getName());
                }
            }
        }
    }

    /** 将目录内容打包进 zip（条目带前缀 prefix）。 */
    private static void addDir(ZipOutputStream zos, File dir, String prefix) throws IOException {
        if (!dir.isDirectory()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                addToZip(zos, f, prefix + "/" + f.getName());
            }
        }
    }

    private static void addToZip(ZipOutputStream zos, File f, String name) throws IOException {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    addToZip(zos, c, name + "/" + c.getName());
                }
            }
        } else {
            zos.putNextEntry(new ZipEntry(name.replace('\\', '/')));
            try (InputStream in = new FileInputStream(f)) {
                in.transferTo(zos);
            }
            zos.closeEntry();
        }
    }

    /** 解压 zip 到目录（带路径穿越防护）。 */
    private static void unzipSafe(File zipFile, File destDir) throws IOException {
        destDir.mkdirs();
        java.nio.file.Path base = destDir.toPath().toAbsolutePath().normalize();
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zis.getNextEntry()) != null) {
                java.nio.file.Path out = destDir.toPath().resolve(e.getName())
                        .toAbsolutePath().normalize();
                if (!out.startsWith(base)) {
                    continue; // 防路径穿越
                }
                if (e.isDirectory()) {
                    Files.createDirectories(out);
                    continue;
                }
                Files.createDirectories(out.getParent());
                try (OutputStream os = Files.newOutputStream(out)) {
                    int n;
                    while ((n = zis.read(buf)) > 0) {
                        os.write(buf, 0, n);
                    }
                }
            }
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
