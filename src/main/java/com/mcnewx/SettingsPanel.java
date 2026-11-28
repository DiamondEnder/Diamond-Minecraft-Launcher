package com.mcnewx;

import com.mcnewx.util.DmclPaths;

import com.mcnewx.game.LauncherConfig;
import com.mcnewx.runtime.JavaManager;
import com.mcnewx.runtime.JavaRuntime;
import com.mcnewx.ui.Dialogs;
import com.mcnewx.ui.FlatButton;
import com.mcnewx.ui.FlatSelect;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 设置页：按 HMCL 的"分组卡片 + 一行一项 + 右侧控件"结构做，紧凑排版。
 *
 * <p>每一项都真正生效：游戏目录落盘到 {@code launcher_data/game-dir.txt}，Java、内存、
 * 窗口尺寸、下载源、启动后行为落到 {@link LauncherConfig} 的小文件里，下次启动照旧。
 */
public class SettingsPanel extends JPanel {

    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color HINT = new Color(150, 155, 165);
    private static final Color ERROR_COLOR = new Color(220, 38, 38);
    private static final Color LINE = new Color(238, 240, 244);

    private static final Font F_TITLE = new Font("微软雅黑", Font.BOLD, 13);
    private static final Font F_DESC = new Font("微软雅黑", Font.PLAIN, 11);
    private static final Font F_SECTION = new Font("微软雅黑", Font.BOLD, 12);

    /** 游戏目录 / 数据目录：只读但可选中、可复制。 */
    private JTextField gameDirField;
    private FlatSelect<String> javaSelect;
    private final Map<String, String> javaHomeOf = new HashMap<>();
    private JLabel javaHint;

    public SettingsPanel() {
        setOpaque(false);
        setLayout(new BorderLayout());

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        head.setBorder(BorderFactory.createEmptyBorder(18, 26, 10, 26));
        JLabel title = new JLabel("设置");
        title.setForeground(TEXT);
        title.setFont(new Font("微软雅黑", Font.BOLD, 20));
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = new JLabel("游戏怎么跑、下载走哪个源，都在这里");
        sub.setForeground(SUB);
        sub.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        sub.setAlignmentX(LEFT_ALIGNMENT);
        head.add(title);
        head.add(Box.createVerticalStrut(3));
        head.add(sub);
        add(head, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(2, 26, 20, 26));

        body.add(section("基本设置", rows(
                gameDirRow(),
                isolateRow()
        )));
        body.add(Box.createVerticalStrut(14));

        body.add(section("游戏设置", rows(
                javaRow(),
                memoryRow(),
                windowRow()
        )));
        body.add(Box.createVerticalStrut(14));

        body.add(section("启动器设置", rows(
                mirrorRow(),
                visibilityRow()
        )));
        body.add(Box.createVerticalStrut(14));

        body.add(section("关于", rows(
                aboutRow(),
                dataDirRow()
        )));

        JScrollPane scroll = new JScrollPane(body);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(22);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        add(scroll, BorderLayout.CENTER);

        refreshFromConfig();
    }

    // ================= 对外刷新 =================

    /** 切到本页时刷新（目录可能在实例页被改过）。 */
    public void refreshGameDir() {
        refreshFromConfig();
    }

    /** 把所有控件的显示值对齐到当前配置。 */
    public void refreshFromConfig() {
        if (gameDirField == null) {
            return;
        }
        gameDirField.setText(MainContentPanel.GAME_DIR.getAbsolutePath());
        gameDirField.setCaretPosition(0);
        reloadJavaSelect();
    }

    // ================= 分组与行 =================

    private JPanel section(String name, JPanel rows) {
        JPanel wrap = new JPanel();
        wrap.setOpaque(false);
        wrap.setLayout(new BoxLayout(wrap, BoxLayout.Y_AXIS));
        wrap.setAlignmentX(LEFT_ALIGNMENT);

        JLabel label = new JLabel(name);
        label.setFont(F_SECTION);
        label.setForeground(HINT);
        label.setAlignmentX(LEFT_ALIGNMENT);
        label.setBorder(BorderFactory.createEmptyBorder(0, 4, 5, 0));

        Card card = new Card();
        card.add(rows);

        wrap.add(label);
        wrap.add(card);
        return wrap;
    }

    private JPanel rows(JPanel... items) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                p.add(divider());
            }
            p.add(items[i]);
        }
        return p;
    }

    private JPanel divider() {
        JPanel line = new JPanel();
        line.setOpaque(false);
        line.setPreferredSize(new Dimension(0, 1));
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        line.setBorder(BorderFactory.createMatteBorder(1, 14, 0, 14, LINE));
        return line;
    }

    /** 一行设置：左侧标题（可带说明），右侧控件。 */
    private JPanel row(String title, String desc, JComponent control) {
        JPanel p = new JPanel(new BorderLayout(16, 0));
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 14));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        JLabel t = new JLabel(title);
        t.setFont(F_TITLE);
        t.setForeground(TEXT);
        t.setAlignmentX(LEFT_ALIGNMENT);
        left.add(t);
        if (desc != null) {
            JLabel d = new JLabel(desc);
            d.setFont(F_DESC);
            d.setForeground(SUB);
            d.setAlignmentX(LEFT_ALIGNMENT);
            left.add(Box.createVerticalStrut(1));
            left.add(d);
        }

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        right.setOpaque(false);
        if (control != null) {
            right.add(control);
        }

        p.add(left, BorderLayout.CENTER);
        p.add(right, BorderLayout.EAST);
        int h = desc == null ? 40 : 52;
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
        p.setPreferredSize(new Dimension(0, h));
        return p;
    }

    private FlatSelect<String> select(List<String> items, String current, java.util.function.Consumer<String> onChange) {
        FlatSelect<String> s = new FlatSelect<>();
        s.setItems(items);
        s.setSelectedSilently(current);
        s.setPreferredSize(new Dimension(184, 30));
        s.setOnChange(onChange);
        return s;
    }

    private JButton small(String text) {
        JButton b = new FlatButton(text, new Color(232, 235, 240), TEXT, 8, 12);
        b.setPreferredSize(new Dimension(86, 30));
        return b;
    }

    // ================= 基本设置 =================

    private JPanel gameDirRow() {
        gameDirField = new JTextField();
        gameDirField.setEditable(false);
        gameDirField.setOpaque(false);
        gameDirField.setBorder(null);
        gameDirField.setForeground(SUB);
        gameDirField.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        gameDirField.setToolTipText("可以直接选中这一行，Ctrl+C 复制路径");
        gameDirField.setText(MainContentPanel.GAME_DIR.getAbsolutePath());

        JPanel holder = new JPanel(new BorderLayout(6, 0));
        holder.setOpaque(false);
        holder.setPreferredSize(new Dimension(300, 28));
        holder.add(gameDirField, BorderLayout.CENTER);

        JButton change = small("更改…");
        change.addActionListener(e -> chooseGameDir());

        JPanel ctrl = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        ctrl.setOpaque(false);
        ctrl.add(holder);
        ctrl.add(change);

        return row("游戏目录", "装哪个目录的版本就在这里玩；路径可选中复制", ctrl);
    }

    private void chooseGameDir() {
        File dir = com.mcnewx.ui.FlatFileDialog.chooseDir(this,
                "选择游戏目录（例如 .minecraft 所在的文件夹）", MainContentPanel.GAME_DIR.getAbsoluteFile());
        if (dir == null) {
            return;
        }
        if (!MainContentPanel.setGameDir(dir)) {
            Dialogs.info(this, "更改游戏目录", "这个目录不可用：" + dir.getPath());
            return;
        }
        refreshFromConfig();
    }

    private JPanel isolateRow() {
        FlatSelect<String> iso = select(List.of("开启", "关闭"),
                MainContentPanel.ISOLATE ? "开启" : "关闭",
                v -> MainContentPanel.setIsolate("开启".equals(v)));
        return row("版本隔离", "新安装的实例默认开启；已有实例以自己目录里的标记为准", iso);
    }

    // ================= 游戏设置 =================

    private JPanel javaRow() {
        javaSelect = new FlatSelect<>();
        javaSelect.setPreferredSize(new Dimension(184, 30));
        javaSelect.setOnChange(v -> {
            if (v == null) {
                return;
            }
            String home = javaHomeOf.get(v);
            LauncherConfig.setJava(home == null ? LauncherConfig.AUTO : home);
            updateJavaHint();
        });

        JButton add = small("添加…");
        add.addActionListener(e -> addJavaRuntime());

        javaHint = new JLabel(" ");
        javaHint.setFont(F_DESC);
        javaHint.setForeground(HINT);

        JPanel ctrl = new JPanel(new BorderLayout(6, 0));
        ctrl.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        buttons.add(add);
        ctrl.add(javaSelect, BorderLayout.CENTER);
        ctrl.add(buttons, BorderLayout.EAST);

        JPanel p = row("游戏 Java", "默认按实例要求的版本自动挑；也可以指定某一个", ctrl);
        JPanel wrap = new JPanel();
        wrap.setOpaque(false);
        wrap.setLayout(new BoxLayout(wrap, BoxLayout.Y_AXIS));
        wrap.add(p);
        javaHint.setBorder(BorderFactory.createEmptyBorder(0, 16, 6, 14));
        javaHint.setAlignmentX(LEFT_ALIGNMENT);
        wrap.add(javaHint);
        wrap.setMaximumSize(new Dimension(Integer.MAX_VALUE, 78));
        return wrap;
    }

    /** 重建 Java 下拉：自动选择 + 探测到的每个运行时。 */
    private void reloadJavaSelect() {
        if (javaSelect == null) {
            return;
        }
        javaHomeOf.clear();
        List<String> items = new ArrayList<>();
        items.add("自动选择（按实例需求）");
        javaHomeOf.put("自动选择（按实例需求）", LauncherConfig.AUTO);

        String current = LauncherConfig.java();
        String currentText = "自动选择（按实例需求）";
        for (JavaRuntime rt : JavaManager.INSTANCE.detect()) {
            String label = "Java " + (rt.getMajor() <= 0 ? "?" : String.valueOf(rt.getMajor()))
                    + " · " + shortName(rt.getHome());
            javaHomeOf.put(label, rt.getHome().getAbsolutePath());
            items.add(label);
            if (rt.getHome().getAbsolutePath().equals(current)) {
                currentText = label;
            }
        }
        javaSelect.setItems(items);
        javaSelect.setSelectedSilently(currentText);
        updateJavaHint();
    }

    private static String shortName(File home) {
        String path = home.getAbsolutePath();
        String name = home.getName();
        if (path.length() > 62) {
            File parent = home.getParentFile();
            name = (parent == null ? path : "…" + File.separator + parent.getName()
                    + File.separator + name);
        }
        return name;
    }

    private void updateJavaHint() {
        if (javaHint == null) {
            return;
        }
        List<JavaRuntime> all = JavaManager.INSTANCE.detect();
        if (all.isEmpty()) {
            javaHint.setForeground(ERROR_COLOR);
            javaHint.setText("这台电脑上还没找到 Java：可以点「添加…」指向自己的 JDK，或先装一个 Java 21");
        } else {
            javaHint.setForeground(HINT);
            javaHint.setText("已找到 " + all.size() + " 个运行时，启动时会自动挑能满足版本要求的那个");
        }
    }

    private void addJavaRuntime() {
        File picked = com.mcnewx.ui.FlatFileDialog.chooseOpen(this,
                "选择 Java（java.exe，或 JDK / JRE 主目录）", null, true);
        if (picked == null) {
            return;
        }
        JavaRuntime added = JavaManager.INSTANCE.addJava(picked);
        if (added == null) {
            Dialogs.info(this, "添加 Java", "这个路径不是有效的 Java（目录里要有 bin/java.exe）");
            return;
        }
        LauncherConfig.setJava(added.getHome().getAbsolutePath());
        reloadJavaSelect();
    }

    private JPanel memoryRow() {
        List<String> items = List.of("自动分配", "2 GB", "4 GB", "6 GB", "8 GB");
        String cur = LauncherConfig.memory();
        String shown = switch (cur) {
            case "2048" -> "2 GB";
            case "4096" -> "4 GB";
            case "6144" -> "6 GB";
            case "8192" -> "8 GB";
            default -> "自动分配";
        };
        FlatSelect<String> s = select(items, shown, v -> {
            String value = switch (v == null ? "" : v) {
                case "2 GB" -> "2048";
                case "4 GB" -> "4096";
                case "6 GB" -> "6144";
                case "8 GB" -> "8192";
                default -> LauncherConfig.AUTO;
            };
            LauncherConfig.setMemory(value);
        });
        return row("游戏内存", "自动分配按物理内存的 40% 算，最多 8 GB", s);
    }

    private JPanel windowRow() {
        List<String> items = List.of("854 × 480", "1280 × 720", "1600 × 900", "1920 × 1080");
        String cur = LauncherConfig.window().replace("x", " × ");
        FlatSelect<String> s = select(items, items.contains(cur) ? cur : "854 × 480",
                v -> LauncherConfig.setWindow((v == null ? "854 × 480" : v).replace(" × ", "x")));
        return row("游戏窗口", "启动游戏时的初始窗口大小", s);
    }

    // ================= 启动器设置 =================

    private JPanel mirrorRow() {
        String cur = LauncherConfig.mirror();
        String shown = "mirror".equalsIgnoreCase(cur) ? "公共镜像优先"
                : "self".equalsIgnoreCase(cur) ? "自建镜像优先" : "官方优先";

        // 自建镜像地址：只有选中「自建镜像优先」时才可编辑，填完回车或失焦即落盘
        JTextField addr = new JTextField(LauncherConfig.selfMirror());
        addr.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        addr.setForeground(new Color(60, 65, 74));
        addr.setBackground(Color.WHITE);
        addr.setOpaque(true);
        addr.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(224, 227, 233)),
                BorderFactory.createEmptyBorder(3, 8, 3, 8)));
        addr.setPreferredSize(new Dimension(214, 30));
        addr.setToolTipText("BMCLAPI 兼容的自建镜像基址，例如 https://mc.example.com");
        addr.setDisabledTextColor(new Color(160, 165, 175));
        addr.setEnabled("self".equalsIgnoreCase(cur));
        addr.addActionListener(e -> saveSelfMirror(addr));
        addr.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                saveSelfMirror(addr);
            }
        });

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        FlatSelect<String> s = select(List.of("官方优先", "公共镜像优先", "自建镜像优先"), shown, v -> {
            String value = "公共镜像优先".equals(v) ? "mirror"
                    : "自建镜像优先".equals(v) ? "self" : "auto";
            LauncherConfig.setMirror(value);
            addr.setEnabled("self".equals(value));
            if ("self".equals(value) && addr.getText().trim().isEmpty()) {
                addr.requestFocusInWindow();
            }
        });
        right.add(addr);
        right.add(s);
        return row("下载源", "三源：官方 / 公共镜像 / 自建镜像，选的排第一，连不上自动换下一个", right);
    }

    /** 保存自建镜像地址（没写协议头就补 https://）；回车与失焦都会走这里。 */
    private void saveSelfMirror(JTextField addr) {
        String v = addr.getText().trim();
        if (!v.isEmpty() && !v.startsWith("http://") && !v.startsWith("https://")) {
            v = "https://" + v;
        }
        LauncherConfig.setSelfMirror(v);
        addr.setText(LauncherConfig.selfMirror());
    }

    private JPanel visibilityRow() {
        FlatSelect<String> s = select(List.of("保持启动器可见", "最小化到任务栏"),
                LauncherConfig.minimizeAfterLaunch() ? "最小化到任务栏" : "保持启动器可见",
                v -> LauncherConfig.setVisibility("最小化到任务栏".equals(v) ? "minimize" : "keep"));
        return row("启动后", "游戏拉起来之后，启动器窗口怎么办", s);
    }

    // ================= 关于 =================

    private JPanel aboutRow() {
        return row("Diamond Minecraft Launcher", "v1.0.0 · 个人项目", null);
    }

    private JPanel dataDirRow() {
        JTextField field = smallPathField("launcher_data（设置、账号、实例记忆都存在这里）");
        JButton open = small("打开…");
        open.addActionListener(e -> {
            try {
                Desktop.getDesktop().open(DmclPaths.data());
            } catch (Exception ex) {
                Dialogs.error(this, "打开目录", "打不开目录：" + ex.getMessage());
            }
        });
        JButton reset = small("重置 Java");
        reset.addActionListener(e -> {
            if (Dialogs.confirm(this, "重置自定义 Java",
                    "清除所有手动添加的 Java 路径吗？（自动探测到的运行时不受影响）")) {
                JavaManager.INSTANCE.resetCustom();
                LauncherConfig.setJava(LauncherConfig.AUTO);
                reloadJavaSelect();
            }
        });

        JPanel ctrl = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        ctrl.setOpaque(false);
        ctrl.add(open);
        ctrl.add(reset);
        return row("数据目录", null, ctrl);
    }

    private JTextField smallPathField(String tooltip) {
        JTextField f = new JTextField(DmclPaths.data().getAbsolutePath());
        f.setEditable(false);
        f.setOpaque(false);
        f.setBorder(null);
        f.setForeground(SUB);
        f.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        f.setToolTipText(tooltip);
        return f;
    }

    /** 圆角白卡片：半透明，让背后的背景图透出来一点。 */
    private static final class Card extends JPanel {
        Card() {
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(255, 255, 255, 196));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            g2.setColor(new Color(228, 231, 236));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
