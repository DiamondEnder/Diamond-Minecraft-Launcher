package com.mcnewx;

import com.mcnewx.game.GameInstaller;
import com.mcnewx.game.InstanceSettings;
import com.mcnewx.game.Mirrors;
import com.mcnewx.game.Modrinth;
import com.mcnewx.game.VersionManifest;
import com.mcnewx.util.DmclPaths;
import com.mcnewx.ui.Card;
import com.mcnewx.ui.Dialogs;
import com.mcnewx.ui.FlatButton;
import com.mcnewx.ui.FlatField;
import com.mcnewx.ui.FlatSelect;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 下载中心页：三个 Tab——
 * <ul>
 *   <li><b>版本下载</b>：MC 版本列表（搜索 + 类型筛选），下载/重装复用
 *       {@link GameInstaller} 安装链路（官方源 + BMCLAPI 镜像容灾）；</li>
 *   <li><b>Mod / 资源包</b>：Modrinth 公开 API 搜索与下载（数据来源标注在页面）。</li>
 * </ul>
 * 耗时下载在工作线程执行，进度回 EDT；文件已存在则跳过。
 */
public class DownloadPanel extends JPanel {

    private static final Color BG = new Color(245, 246, 248);
    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color ERROR_COLOR = new Color(220, 38, 38);
    private static final Color RELEASE = new Color(34, 197, 94);
    private static final Color SNAPSHOT = new Color(234, 88, 12);
    private static final Color OLD_BETA = new Color(147, 114, 239);

    private final JLabel statusLabel = new JLabel("选一个版本装进实例；模组、资源包、光影在下面的分类里");

    /** 只读但可选中、可复制的一行文字（路径这类信息用它，而不是 JLabel）。 */
    private static JTextField copyField() {
        JTextField f = new JTextField();
        f.setEditable(false);
        f.setOpaque(false);
        f.setBorder(null);
        f.setForeground(TEXT);
        f.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        JPopupMenu menu = new JPopupMenu();
        JMenuItem copy = new JMenuItem("复制这一行");
        copy.addActionListener(e -> {
            f.selectAll();
            f.copy();
        });
        JMenuItem all = new JMenuItem("全选");
        all.addActionListener(e -> f.selectAll());
        menu.add(copy);
        menu.add(all);
        f.setComponentPopupMenu(menu);
        return f;
    }

    /** 给日志区挂右键菜单：复制选中 / 复制全部。 */
    private static void installLogMenu(JTextArea area) {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem copy = new JMenuItem("复制选中");
        copy.addActionListener(e -> area.copy());
        JMenuItem all = new JMenuItem("复制全部");
        all.addActionListener(e -> {
            area.selectAll();
            area.copy();
            area.select(0, 0);
        });
        menu.add(copy);
        menu.add(all);
        area.setComponentPopupMenu(menu);
    }

    public DownloadPanel() {
        setOpaque(false); // 让下面的毛玻璃背景透出来（原来铺了一层不透明底色，整页白茫茫）
        setLayout(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(18, 24, 12, 24));

        // ---- 标题区 ----
        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("下载中心");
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

        // ---- 左侧分类 + 右侧内容（对齐成熟启动器的分类导航）----
        JPanel body = new JPanel(new BorderLayout(14, 0));
        body.setOpaque(false);

        final CardLayout catCards = new CardLayout();
        final JPanel catDeck = new JPanel(catCards);
        catDeck.setOpaque(false);

        JPanel catNav = new JPanel();
        catNav.setOpaque(false);
        catNav.setLayout(new BoxLayout(catNav, BoxLayout.Y_AXIS));
        catNav.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        catNav.setPreferredSize(new Dimension(148, 0));

        final JButton[] catButtons = new JButton[4];
        String[] cats = {"游戏", "模组", "资源包", "光影"};
        final String[] cards = {"game", "mod", "pack", "shader"};
        for (int i = 0; i < cats.length; i++) {
            final int idx = i;
            JButton b = new CatButton(cats[i]);
            b.addActionListener(e -> {
                catCards.show(catDeck, cards[idx]);
                for (int j = 0; j < catButtons.length; j++) {
                    ((CatButton) catButtons[j]).setActive(j == idx);
                }
            });
            catButtons[i] = b;
            catNav.add(b);
            catNav.add(Box.createVerticalStrut(2));
        }

        versionTab = new VersionTab();
        modsTab = new ModTab("mod", "模组", "mods");
        packsTab = new ModTab("resourcepack", "资源包", "resourcepacks");
        shadersTab = new ModTab("shader", "光影", "shaderpacks");
        catDeck.add(versionTab, cards[0]);
        catDeck.add(modsTab, cards[1]);
        catDeck.add(packsTab, cards[2]);
        catDeck.add(shadersTab, cards[3]);

        body.add(catNav, BorderLayout.WEST);
        body.add(catDeck, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        ((CatButton) catButtons[0]).setActive(true);
    }

    /** 下载页左侧分类：圆角胶囊，选中淡绿底 + 绿字，hover 浅灰底。 */
    private static final class CatButton extends JButton {

        private boolean hover;
        private boolean active;

        CatButton(String text) {
            super(text);
            setAlignmentX(LEFT_ALIGNMENT);
            setHorizontalAlignment(SwingConstants.LEFT);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setFont(new Font("微软雅黑", Font.PLAIN, 13));
            setForeground(SUB);
            setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 12));
            setPreferredSize(new Dimension(148, 36));
            setMaximumSize(new Dimension(148, 36));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setRolloverEnabled(false);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        void setActive(boolean on) {
            active = on;
            setForeground(on ? ACCENT : SUB);
            setFont(new Font("微软雅黑", on ? Font.BOLD : Font.PLAIN, 13));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (active) {
                g2.setColor(new Color(220, 245, 228));
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            } else {
                // 常态也要有底：否则未选中的项看起来只是几行散字
                g2.setColor(hover ? new Color(247, 248, 250, 248) : new Color(255, 255, 255, 232));
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g2.setColor(new Color(224, 227, 233, 210));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private VersionTab versionTab;
    private ModTab modsTab;
    private ModTab packsTab;
    private ModTab shadersTab;

    /**
     * 离开下载页时调用：把可能打开着的详情页收起、窗口还原。
     *
     * <p>详情页是"收起侧栏 + 最大化"的全屏态，如果这时候被别的入口切走（键盘、快捷键、
     * 以后加的按钮），窗口会卡在最大化却没有侧栏的状态里出不来，所以离开就收一次。
     */
    public void leaveDownloadPage() {
        if (versionTab != null) {
            versionTab.closeDetail();
        }
        if (modsTab != null) {
            modsTab.closeDetail();
            packsTab.closeDetail();
            shadersTab.closeDetail();
        }
    }

    private void setStatus(String text, boolean error) {
        statusLabel.setText(text);
        statusLabel.setForeground(error ? ERROR_COLOR : SUB);
    }

    /** 版本是否已安装（versions/&lt;id&gt;/&lt;id&gt;.json 存在）。 */
    static boolean isInstalled(String id) {
        return new File(new File(MainContentPanel.GAME_DIR, "versions"),
                id + File.separator + id + ".json").isFile();
    }

    /** 版本类型 → 展示色。 */
    private static Color typeColor(String type) {
        if ("release".equals(type)) {
            return RELEASE;
        }
        if ("snapshot".equals(type)) {
            return SNAPSHOT;
        }
        if ("old_beta".equals(type)) {
            return OLD_BETA;
        }
        if ("old_alpha".equals(type)) {
            return OLD_BETA;
        }
        return new Color(147, 114, 239);
    }

    /** 共享工具按钮样式。 */
    static JButton flatButton(String text, Color fg) {
        JButton b = new FlatButton(text, new Color(226, 229, 235), fg, 8, 13);
        b.setPreferredSize(new Dimension(88, 32));
        return b;
    }

    /** 主操作按钮：绿底白字、圆角。 */
    static JButton actButton(String text) {
        JButton b = new FlatButton(text, ACCENT, Color.WHITE, 8, 13);
        b.setPreferredSize(new Dimension(88, 32));
        return b;
    }

    // ================= 版本下载 Tab =================

    private final class VersionTab extends JPanel {

        private final FlatField searchField = new FlatField();
        private final FlatSelect<String> typeFilter = new FlatSelect<>();
        private final JList<VersionManifest.Version> list = new JList<>();
        private final DefaultListModel<VersionManifest.Version> model = new DefaultListModel<>();
        private final JLabel selInfo = new JLabel("请选择版本");
        private final JButton actBtn = actButton("下载");
        private final JProgressBar progress = new JProgressBar();
        private final JLabel taskStatus = new JLabel("就绪");

        // ---- 详情页（点「下载」→ 弹框填名字 → 整页切到下载详情）----
        private final CardLayout pages = new CardLayout();
        private final JPanel deck = new JPanel(pages);
        private final JLabel dTitle = new JLabel();
        private final JLabel dMeta = new JLabel();
        /** 这几行是路径/配置信息：用只读文本框承载，可以选中、Ctrl+C 复制。 */
        private final JTextField dInstance = copyField();
        private final JTextField dTarget = copyField();
        private final JTextField dPath = copyField();
        private final JTextField dIsoLabel = copyField();
        private final JTextArea dLog = new JTextArea();
        private final JProgressBar dProgress = new JProgressBar();
        private final JLabel dStatus = new JLabel(" ");
        private final JButton dAction = flatButton("安装中…", TEXT);
        private final JButton dBack = flatButton("← 返回", TEXT);
        private JPanel detailPage;
        private VersionManifest.Version detailVersion;
        private boolean installing;

        private List<VersionManifest.Version> all = new ArrayList<>();
        private volatile boolean downloading;

        VersionTab() {
            setOpaque(false); // 透出背后毛玻璃
            setLayout(new BorderLayout(0, 10));
            setBorder(BorderFactory.createEmptyBorder(10, 4, 4, 4));
            deck.setOpaque(false);

            // ---- 列表页 ----
            JPanel listPage = new JPanel(new BorderLayout(0, 10));
            listPage.setOpaque(false);

            // ---- 条件行：单独一张圆角卡片（和下面的项目列表分开）----
            Card toolsCard = new Card();
            toolsCard.setLayout(new BorderLayout(8, 0));
            toolsCard.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
            JPanel tools = toolsCard;
            tools.setOpaque(false);
            JPanel cond = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            cond.setOpaque(false);
            JLabel q = new JLabel("名称");
            q.setForeground(SUB);
            q.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            searchField.setPreferredSize(new Dimension(220, 32));
            searchField.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            searchField.addActionListener(e -> applyFilter());
            typeFilter.setItems(java.util.Arrays.asList("全部", "正式版", "快照", "旧测试版", "旧预览版"));
            typeFilter.setSelectedSilently("全部");
            typeFilter.setPreferredSize(new Dimension(120, 32));
            typeFilter.setOnChange(value -> applyFilter());
            JLabel typeL = new JLabel("版本类型");
            typeL.setForeground(SUB);
            typeL.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            JButton refresh = flatButton("刷新", TEXT);
            refresh.addActionListener(e -> loadAsync());
            cond.add(q);
            cond.add(searchField);
            cond.add(Box.createHorizontalStrut(10));
            cond.add(typeL);
            cond.add(typeFilter);
            tools.add(cond, BorderLayout.WEST);
            tools.add(refresh, BorderLayout.EAST);
            listPage.add(tools, BorderLayout.NORTH);

            // ---- 列表 ----
            list.setModel(model);
            list.setCellRenderer(new VersionCell());
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setFixedCellHeight(46);
            list.setOpaque(false); // 白底交给外层圆角卡片，列表自身透明
            list.setBorder(BorderFactory.createEmptyBorder(6, 8, 12, 8));
            list.addListSelectionListener(e -> updateSel());
            list.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    int idx = list.locationToIndex(e.getPoint());
                    if (idx < 0) {
                        return;
                    }
                    java.awt.Rectangle b = list.getCellBounds(idx, idx);
                    if (b == null) {
                        return;
                    }
                    list.setSelectedIndex(idx);
                    // 右侧 64px 是下载箭头热区
                    if (e.getX() >= b.x + b.width - 64) {
                        startDownload();
                    }
                }
            });
            JScrollPane scroll = new JScrollPane(list);
            scroll.setBorder(null);
            scroll.setOpaque(false);
            scroll.getViewport().setOpaque(false);
            scroll.getVerticalScrollBar().setUnitIncrement(46); // 滚轮按整行走，不会停在半行
            Card listCard = new Card();
            listCard.setBorder(BorderFactory.createEmptyBorder(4, 6, 6, 6));
            listCard.add(scroll, BorderLayout.CENTER);
            listPage.add(listCard, BorderLayout.CENTER);

            // ---- 底部操作条 ----
            JPanel bottom = new JPanel(new BorderLayout(12, 0));
            bottom.setOpaque(false);
            selInfo.setForeground(TEXT);
            selInfo.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            // 放 CENTER 而不是 WEST：项目名一长（如 "Complementary Shaders - Reimagined · EminGT · …"）
            // 放 WEST 会拿到自己的完整宽度并越过右侧按钮，出现文字压字。
            selInfo.setMinimumSize(new Dimension(80, 18));
            bottom.add(selInfo, BorderLayout.CENTER);

            progress.setIndeterminate(true);
            progress.setVisible(false);
            progress.setPreferredSize(new Dimension(220, 14));
            taskStatus.setForeground(SUB);
            taskStatus.setFont(new Font("微软雅黑", Font.PLAIN, 12));

            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            right.setOpaque(false);
            actBtn.setEnabled(false);
            actBtn.addActionListener(e -> startDownload());
            right.add(taskStatus);
            right.add(progress);
            right.add(actBtn);
            bottom.add(right, BorderLayout.EAST);
            listPage.add(bottom, BorderLayout.SOUTH);

            detailPage = buildDetailPage();
            deck.add(listPage, "list");
            deck.add(detailPage, "detail");
            add(deck, BorderLayout.CENTER);
            loadAsync();
        }

        /** 下载详情页：实例信息 + 进度 + 阶段日志，整页展示。 */
        private JPanel buildDetailPage() {
            JPanel page = new JPanel(new BorderLayout(0, 14));
            page.setOpaque(false);   // 透出整窗背景，铺满时和主界面同一层玻璃
            page.setBorder(BorderFactory.createEmptyBorder(24, 36, 26, 36));

            // ---- 顶部：返回 + 版本标题 ----
            JPanel head = new JPanel(new BorderLayout(14, 0));
            head.setOpaque(false);
            dBack.setPreferredSize(new Dimension(80, 32));
            dBack.addActionListener(e -> backToList());
            head.add(dBack, BorderLayout.WEST);

            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            dTitle.setFont(new Font("微软雅黑", Font.BOLD, 22));
            dTitle.setForeground(TEXT);
            dTitle.setAlignmentX(LEFT_ALIGNMENT);
            dMeta.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            dMeta.setForeground(SUB);
            dMeta.setAlignmentX(LEFT_ALIGNMENT);
            titles.add(dTitle);
            titles.add(Box.createVerticalStrut(4));
            titles.add(dMeta);
            head.add(titles, BorderLayout.CENTER);
            page.add(head, BorderLayout.NORTH);

            // ---- 中部：实例信息卡 + 日志区 ----
            JPanel info = new JPanel();
            info.setBackground(Color.WHITE);
            info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
            info.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(224, 227, 233)),
                    BorderFactory.createEmptyBorder(14, 18, 14, 18)));
            for (JTextField l : new JTextField[]{dInstance, dTarget, dPath, dIsoLabel}) {
                l.setFont(new Font("微软雅黑", Font.PLAIN, 13));
                l.setForeground(TEXT);
                l.setAlignmentX(LEFT_ALIGNMENT);
                info.add(l);
                info.add(Box.createVerticalStrut(6));
            }

            dLog.setEditable(false);
            dLog.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            dLog.setBackground(new Color(250, 251, 253));
            dLog.setForeground(new Color(64, 68, 76));
            dLog.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
            installLogMenu(dLog);
            JScrollPane logScroll = new JScrollPane(dLog);
            logScroll.setBorder(BorderFactory.createLineBorder(new Color(224, 227, 233)));

            // 日志头部：标题 + 复制（不用右键也知道怎么复制）
            JPanel logHead = new JPanel(new BorderLayout(8, 0));
            logHead.setOpaque(false);
            JLabel logTitle = new JLabel("安装日志");
            logTitle.setFont(new Font("微软雅黑", Font.BOLD, 12));
            logTitle.setForeground(SUB);
            JButton copyLog = new JButton("复制");
            copyLog.setFocusPainted(false);
            copyLog.setBorderPainted(false);
            copyLog.setOpaque(true);
            copyLog.setBackground(new Color(232, 235, 240));
            copyLog.setForeground(TEXT);
            copyLog.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            copyLog.setPreferredSize(new Dimension(56, 24));
            copyLog.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            copyLog.addActionListener(e -> {
                String text = dLog.getText();
                if (text.isEmpty()) {
                    return;
                }
                java.awt.datatransfer.StringSelection sel = new java.awt.datatransfer.StringSelection(text);
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, sel);
                dLog.select(0, 0);
                copyLog.setText("已复制");
                javax.swing.Timer timer = new javax.swing.Timer(1600, ev -> copyLog.setText("复制"));
                timer.setRepeats(false);
                timer.start();
            });
            logHead.add(logTitle, BorderLayout.WEST);
            logHead.add(copyLog, BorderLayout.EAST);

            JPanel logWrap = new JPanel(new BorderLayout(0, 6));
            logWrap.setOpaque(false);
            logWrap.add(logHead, BorderLayout.NORTH);
            logWrap.add(logScroll, BorderLayout.CENTER);

            JPanel center = new JPanel(new BorderLayout(0, 14));
            center.setOpaque(false);
            // 铺满整窗后窗口可能很宽：信息卡限个最大宽度靠左，不要被拉成一条超长横条
            info.setAlignmentX(Component.LEFT_ALIGNMENT);
            info.setMaximumSize(new Dimension(1100, 9999));
            JPanel infoWrap = new JPanel();
            infoWrap.setOpaque(false);
            infoWrap.setLayout(new BoxLayout(infoWrap, BoxLayout.X_AXIS));
            infoWrap.add(info);
            infoWrap.add(Box.createHorizontalGlue());
            center.add(infoWrap, BorderLayout.NORTH);
            center.add(logWrap, BorderLayout.CENTER);
            page.add(center, BorderLayout.CENTER);

            // ---- 底部：进度 + 状态 + 按钮 ----
            JPanel foot = new JPanel();
            foot.setOpaque(false);
            foot.setLayout(new BoxLayout(foot, BoxLayout.Y_AXIS));

            dStatus.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            dStatus.setForeground(SUB);
            dStatus.setAlignmentX(LEFT_ALIGNMENT);

            dProgress.setVisible(false);
            dProgress.setPreferredSize(new Dimension(520, 12));
            dProgress.setMaximumSize(new Dimension(Integer.MAX_VALUE, 12));
            dProgress.setAlignmentX(LEFT_ALIGNMENT);

            dAction.setPreferredSize(new Dimension(150, 34));
            dAction.setAlignmentX(LEFT_ALIGNMENT);
            dAction.setEnabled(false);
            dAction.addActionListener(e -> {
                if (!installing) {
                    backToList();
                }
            });

            foot.add(dStatus);
            foot.add(Box.createVerticalStrut(8));
            foot.add(dProgress);
            foot.add(Box.createVerticalStrut(10));
            foot.add(dAction);
            page.add(foot, BorderLayout.SOUTH);

            return page;
        }

        /** 往日志区追加一行（带时间），自动滚到底。 */
        private void addLog(String line) {
            String ts = String.format(java.util.Locale.ROOT, "%tT  ", new java.util.Date());
            dLog.append(ts + line + "\n");
            dLog.setCaretPosition(dLog.getDocument().getLength());
        }

        private void loadAsync() {
            taskStatus.setForeground(SUB);
            taskStatus.setText("正在获取版本列表...");
            actBtn.setEnabled(false);
            new Thread(() -> {
                try {
                    List<VersionManifest.Version> listAll = VersionManifest.fetchAll();
                    SwingUtilities.invokeLater(() -> {
                        all = listAll;
                        taskStatus.setText("已获取 " + all.size() + " 个版本");
                        applyFilter();
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        taskStatus.setForeground(ERROR_COLOR);
                        taskStatus.setText("获取失败：" + ex.getMessage());
                    });
                }
            }).start();
        }

        private void applyFilter() {
            String kw = searchField.getText().trim().toLowerCase();
            String type = typeFilter.getSelected();
            model.clear();
            for (VersionManifest.Version v : all) {
                if (!kw.isEmpty() && !v.id.toLowerCase().contains(kw)) {
                    continue;
                }
                if (type != null) {
                    switch (type) {
                        case "正式版":
                            if (!"release".equals(v.type)) continue;
                            break;
                        case "快照":
                            if (!"snapshot".equals(v.type)) continue;
                            break;
                        case "旧测试版":
                            if (!"old_beta".equals(v.type)) continue;
                            break;
                        case "旧预览版":
                            if (!"old_alpha".equals(v.type)) continue;
                            break;
                        default:
                            break;
                    }
                }
                model.addElement(v);
            }
            if (model.getSize() > 0) {
                list.setSelectedIndex(0);
            }
            updateSel();
        }

        private void updateSel() {
            VersionManifest.Version v = list.getSelectedValue();
            if (v == null) {
                selInfo.setText("请选择版本");
                actBtn.setEnabled(false);
                return;
            }
            selInfo.setText(v.id + "  ·  " + typeText(v.type));
            actBtn.setText("下载");
            actBtn.setEnabled(!downloading);
        }

        /** 点下载/箭头：先弹框填实例名与隔离，确定后进下载详情页并立即开始。 */
        private void startDownload() {
            VersionManifest.Version v = list.getSelectedValue();
            if (v == null) {
                return;
            }
            InstallOptions opt = askInstallOptions(v.id);
            if (opt == null) {
                return;
            }
            openDetail(v, opt);
        }

        /** 一次安装要填的两件事：实例名 + 是否版本隔离。 */
        private final class InstallOptions {
            final String name;
            final boolean isolated;

            InstallOptions(String name, boolean isolated) {
                this.name = name;
                this.isolated = isolated;
            }
        }

        /** 弹框填名字 + 勾隔离；返回 null 表示取消，名字不合法就提示重输（勾选状态保留）。 */
        private InstallOptions askInstallOptions(String defaultName) {
            String name = defaultName;
            boolean isolated = MainContentPanel.ISOLATE;
            while (true) {
                JTextField nameField = new JTextField(name, 20);
                JCheckBox isoBox = new JCheckBox("版本隔离（单独的 mods / saves / config）");
                isoBox.setSelected(isolated);

                JPanel panel = new JPanel();
                panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
                JLabel tip = new JLabel("实例名称（同一版本换个名字可以再装一份）：");
                tip.setAlignmentX(LEFT_ALIGNMENT);
                nameField.setAlignmentX(LEFT_ALIGNMENT);
                isoBox.setAlignmentX(LEFT_ALIGNMENT);
                JLabel hint = new JLabel("隔离后存档、配置、模组都在这个实例自己的目录里，互不影响。");
                hint.setAlignmentX(LEFT_ALIGNMENT);
                hint.setFont(new Font("微软雅黑", Font.PLAIN, 11));
                hint.setForeground(SUB);
                panel.add(tip);
                panel.add(Box.createVerticalStrut(5));
                panel.add(nameField);
                panel.add(Box.createVerticalStrut(12));
                panel.add(isoBox);
                panel.add(Box.createVerticalStrut(2));
                panel.add(hint);

                if (!Dialogs.customConfirm(this, "安装 " + defaultName, panel, "安装", "取消")) {
                    return null;
                }
                String trimmed = nameField.getText().trim();
                if (trimmed.isEmpty()) {
                    trimmed = defaultName;
                }
                isolated = isoBox.isSelected();
                String problem = nameProblem(trimmed);
                if (problem != null) {
                    Dialogs.info(this, "实例名不可用", problem);
                    name = trimmed;
                    continue;
                }
                return new InstallOptions(trimmed, isolated);
            }
        }

        private void openDetail(VersionManifest.Version v, InstallOptions opt) {
            detailVersion = v;
            String typeLabel = typeText(v.type);
            dTitle.setText("安装 " + v.id);
            dMeta.setText(typeLabel + "  ·  " + v.type
                    + (isInstalled(v.id) ? "  ·  同版本已装过一份" : ""));

            // 落盘位置：游戏根目录 + 这个实例自己的目录，都给绝对路径
            File gameDir = MainContentPanel.GAME_DIR;
            File instanceDir = new File(new File(gameDir, "versions"), opt.name);
            dInstance.setText("实例　" + opt.name);
            dTarget.setText("游戏目录　" + gameDir.getAbsolutePath());
            dTarget.setToolTipText(gameDir.getAbsolutePath());
            dPath.setText("实例目录　" + instanceDir.getAbsolutePath());
            dPath.setToolTipText(instanceDir.getAbsolutePath());
            dIsoLabel.setText("隔离　" + (opt.isolated
                    ? "已开启（mods / saves / config 独立）"
                    : "未开启（跟随游戏根目录）"));
            dIsoLabel.setForeground(opt.isolated ? ACCENT : SUB);

            dLog.setText("");
            dProgress.setVisible(true);
            dProgress.setIndeterminate(true);
            dStatus.setForeground(SUB);
            dStatus.setText("正在准备安装 " + opt.name + " ...");
            dAction.setText("安装中…");
            dAction.setEnabled(false);
            dBack.setEnabled(false);
            setFullWindow(true);
            pages.show(deck, "detail");
            startInstall(v, opt);
        }

        private void backToList() {
            if (installing) {
                return;
            }
            pages.show(deck, "list");
            setFullWindow(false);
            updateSel();
            list.repaint();
        }

        /** 下载详情页铺满整窗（收起侧边栏 + 窗口最大化），返回列表时还原。 */
        /** 离开下载页时收起详情；正在下载就保持原样，别把进度页切掉。 */
        void closeDetail() {
            if (!downloading) {
                pages.show(deck, "list");
                setFullWindow(false);
            }
        }

        private void setFullWindow(boolean on) {
            MainWindow w = (MainWindow) SwingUtilities.getAncestorOfClass(MainWindow.class, this);
            if (w != null) {
                w.setDownloadFullScreen(on);
            }
        }

        /** 实例名是否可用：返回 null 表示可用，否则返回给用户看的原因。 */
        private String nameProblem(String name) {
            if (name.isEmpty()) {
                return "实例名不能为空";
            }
            if (name.length() > 64) {
                return "实例名最多 64 个字符";
            }
            if (name.startsWith(".")) {
                return "实例名不能以 . 开头";
            }
            for (char c : name.toCharArray()) {
                if (c == '/' || c == '\\' || "*?\"<>|:".indexOf(c) >= 0) {
                    return "实例名不能包含路径分隔符或 * ? \" < > | : 等字符";
                }
            }
            if (new File(new File(MainContentPanel.GAME_DIR, "versions"), name).isDirectory()) {
                return "实例「" + name + "」已存在，换个名字";
            }
            return null;
        }

        /** 校验实例名 + 刷新落盘路径提示 + 主按钮可用状态。 */
        private void startInstall(VersionManifest.Version v, InstallOptions opt) {
            installing = true;
            dProgress.setVisible(true);
            addLog("开始安装 " + v.id + " → 实例 " + opt.name);
            addLog(opt.isolated ? "版本隔离：已开启" : "版本隔离：未开启");

            new Thread(() -> {
                try {
                    GameInstaller installer = new GameInstaller(MainContentPanel.GAME_DIR);
                    installer.install(v, opt.name, true, msg -> SwingUtilities.invokeLater(() -> {
                        dStatus.setText(msg);
                        addLog(msg);
                    }));
                    InstanceSettings.setIsolated(MainContentPanel.GAME_DIR, opt.name, opt.isolated);
                    SwingUtilities.invokeLater(() -> {
                        installing = false;
                        dProgress.setVisible(false);
                        dStatus.setForeground(ACCENT);
                        dStatus.setText("完成：实例 " + opt.name + " 已就绪"
                                + (opt.isolated ? "（已开启版本隔离）" : ""));
                        addLog("安装完成，实例 " + opt.name + " 已就绪"
                                + (opt.isolated ? "（已开启版本隔离）" : ""));
                        dAction.setText("完成 · 返回列表");
                        dAction.setEnabled(true);
                        dBack.setEnabled(true);
                        model.clear();
                        applyFilter();
                        list.repaint();
                    });
                } catch (Exception ex) {
                    String m = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                    SwingUtilities.invokeLater(() -> {
                        installing = false;
                        dProgress.setVisible(false);
                        dStatus.setForeground(ERROR_COLOR);
                        dStatus.setText("安装失败：" + m);
                        addLog("安装失败：" + m
                                + "（实例目录可能已部分写入，可换实例名重来，或去实例页删掉再装）");
                        dAction.setText("返回列表");
                        dAction.setEnabled(true);
                        dBack.setEnabled(true);
                    });
                }
            }).start();
        }
    }

    /** 版本列表行：类型色方块 + 版本名 + 类型徽标 + 右侧下载箭头。 */
    private static final class VersionCell extends JPanel
            implements ListCellRenderer<VersionManifest.Version> {

        private final JLabel mark = new JLabel();
        private final JLabel nameL = new JLabel();
        private final JLabel badgeL = new JLabel();
        private final JLabel arrowL = new JLabel("↓");

        VersionCell() {
            setLayout(new BorderLayout(10, 0));
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 16));
            mark.setPreferredSize(new Dimension(22, 22));
            nameL.setFont(new Font("微软雅黑", Font.BOLD, 13));
            nameL.setForeground(TEXT);
            badgeL.setFont(new Font("微软雅黑", Font.PLAIN, 11));

            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            left.setOpaque(false);
            left.add(mark);
            left.add(nameL);
            left.add(badgeL);
            add(left, BorderLayout.CENTER);

            arrowL.setFont(new Font("微软雅黑", Font.BOLD, 15));
            arrowL.setForeground(new Color(150, 155, 165));
            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            right.setOpaque(false);
            right.add(arrowL);
            add(right, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends VersionManifest.Version> l,
                                                      VersionManifest.Version v, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            nameL.setText(v.id);
            badgeL.setText(typeText(v.type));
            badgeL.setForeground(typeColor(v.type));
            mark.setIcon(new BlockIcon(typeColor(v.type)));
            setBackground(isSelected ? new Color(220, 245, 228) : Color.WHITE);
            return this;
        }
    }

    /** 22x22 类型色小方块图标。 */
    private static final class BlockIcon implements Icon {
        private final Color color;

        BlockIcon(Color color) {
            this.color = color;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.fillRoundRect(x, y, 22, 22, 8, 8);
            g2.setColor(new Color(255, 255, 255, 200));
            g2.fillRoundRect(x + 7, y + 7, 8, 8, 3, 3);
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return 22;
        }

        @Override
        public int getIconHeight() {
            return 22;
        }
    }

    // ================= Mod / 资源包 Tab =================

    private final class ModTab extends JPanel {

        private final String projectType;
        private final String typeName;
        private final File targetDir;

        private final FlatField searchField = new FlatField();
        private final JList<Modrinth.Hit> list = new JList<>();
        private final DefaultListModel<Modrinth.Hit> model = new DefaultListModel<>();
        private final JLabel selInfo = new JLabel("请选择 " + "项目");
        private final JButton actBtn = actButton("下载");
        private final JProgressBar progress = new JProgressBar(0, 100);
        private final JLabel taskStatus = new JLabel("输入关键词搜索");
        private final AtomicBoolean downloading = new AtomicBoolean(false);

        private final String dirName;
        private final CardLayout pages = new CardLayout();
        private final JPanel deck = new JPanel(pages);

        // ---- 单项详情页：每个模组/资源包/光影都有自己的页面，适用版本再多也不挤列表 ----
        private final JButton dBack = flatButton("← 返回", TEXT);
        private final JLabel dName = new JLabel();
        private final JLabel dMeta = new JLabel();
        private final JTextArea dDesc = new JTextArea();
        private final JTextArea dVers = new JTextArea();
        private final JTextField dTarget = copyField();
        private final JButton dGo = actButton("下载到实例");
        private final JProgressBar dProg = new JProgressBar(0, 100);
        private final JLabel dStatus = new JLabel(" ");
        private Modrinth.Hit detailHit;
        private boolean detailDone;

        ModTab(String projectType, String typeName, String dirName) {
            this.projectType = projectType;
            this.typeName = typeName;
            this.dirName = dirName;
            this.targetDir = new File(MainContentPanel.GAME_DIR, dirName);

            setOpaque(false); // 透出背后毛玻璃
            setLayout(new BorderLayout(0, 10));
            setBorder(BorderFactory.createEmptyBorder(10, 4, 4, 4));

            // ---- 工具行：单独一张圆角卡片（和下面的项目列表分开）----
            Card toolsCard = new Card();
            toolsCard.setLayout(new BorderLayout(0, 6));
            toolsCard.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
            JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            tools.setOpaque(false);
            JLabel q = new JLabel("搜索" + typeName);
            q.setForeground(TEXT);
            q.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            searchField.setPreferredSize(new Dimension(220, 32));
            searchField.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            searchField.addActionListener(e -> search());
            JButton go = actButton("搜索");
            go.addActionListener(e -> search());
            tools.add(q);
            tools.add(searchField);
            tools.add(go);
            toolsCard.add(tools, BorderLayout.CENTER);

            // 数据来源单独占第二行：窗口变窄时 FlowLayout 换行也不会被卡片裁掉半截
            JLabel src = new JLabel("数据来源：Modrinth 公开 API");
            src.setForeground(SUB);
            src.setFont(new Font("微软雅黑", Font.PLAIN, 11));
            toolsCard.add(src, BorderLayout.SOUTH);

            JPanel listPage = new JPanel(new BorderLayout(0, 10));
            listPage.setOpaque(false);
            listPage.add(toolsCard, BorderLayout.NORTH);

            // ---- 结果列表 ----
            list.setModel(model);
            list.setCellRenderer(new HitRenderer(projectType));
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setFixedCellHeight(52);
            list.setOpaque(false); // 白底交给外层圆角卡片，列表自身透明
            list.setBorder(BorderFactory.createEmptyBorder(6, 8, 12, 8));
            list.addListSelectionListener(e -> updateSel());
            JScrollPane scroll = new JScrollPane(list);
            scroll.setBorder(null);
            scroll.setOpaque(false);
            scroll.getViewport().setOpaque(false);
            scroll.getVerticalScrollBar().setUnitIncrement(46);
            Card listCard = new Card();
            listCard.setBorder(BorderFactory.createEmptyBorder(4, 6, 6, 6));
            listCard.add(scroll, BorderLayout.CENTER);
            listPage.add(listCard, BorderLayout.CENTER);

            // ---- 底部操作条 ----
            JPanel bottom = new JPanel(new BorderLayout(12, 0));
            bottom.setOpaque(false);
            selInfo.setForeground(TEXT);
            selInfo.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            selInfo.setMinimumSize(new Dimension(80, 18));
            bottom.add(selInfo, BorderLayout.CENTER);

            progress.setStringPainted(true);
            progress.setVisible(false);
            progress.setPreferredSize(new Dimension(220, 16));
            taskStatus.setForeground(SUB);
            taskStatus.setFont(new Font("微软雅黑", Font.PLAIN, 12));

            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            right.setOpaque(false);
            actBtn.setEnabled(false);
            actBtn.addActionListener(e -> startDownload());
            right.add(taskStatus);
            right.add(progress);
            right.add(actBtn);
            bottom.add(right, BorderLayout.EAST);
            listPage.add(bottom, BorderLayout.SOUTH);

            deck.add(listPage, "list");
            deck.add(buildDetailPage(), "detail");
            add(deck, BorderLayout.CENTER);

            // 双击一行进这个项目自己的详情页（适用版本多也不会挤在列表底部）
            list.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2 && !downloading.get()) {
                        Modrinth.Hit hit = list.getSelectedValue();
                        if (hit != null) {
                            openDetail(hit);
                        }
                    }
                }
            });

            // 打开分类就先联网拉一批热门项目，不用先输入关键词
            SwingUtilities.invokeLater(this::search);
        }

        /** 有关键词按关键词搜，没关键词就拉热门（按 Modrinth 相关度/下载量）。 */
        private void search() {
            if (downloading.get()) {
                return;
            }
            String kw = searchField.getText().trim();
            boolean popular = kw.isEmpty();
            model.clear();
            taskStatus.setForeground(SUB);
            taskStatus.setText(popular ? "正在加载热门" + typeName + "..." : "正在搜索...");
            actBtn.setEnabled(false);
            new Thread(() -> {
                try {
                    List<Modrinth.Hit> hits = Modrinth.search(kw, projectType, popular ? 30 : 20);
                    SwingUtilities.invokeLater(() -> {
                        for (Modrinth.Hit h : hits) {
                            model.addElement(h);
                        }
                        if (hits.isEmpty()) {
                            taskStatus.setText(popular
                                    ? "暂时没拉到数据，检查一下网络或稍后再试"
                                    : "没有找到相关" + typeName);
                        } else {
                            taskStatus.setText(popular
                                    ? "热门 " + hits.size() + " 个 · 输入关键词可继续筛选"
                                    : "找到 " + hits.size() + " 个结果");
                            list.setSelectedIndex(0);
                        }
                        updateSel();
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        taskStatus.setForeground(ERROR_COLOR);
                        taskStatus.setText((popular ? "加载失败：" : "搜索失败：") + ex.getMessage());
                    });
                }
            }).start();
        }

        private void updateSel() {
            Modrinth.Hit hit = list.getSelectedValue();
            if (hit == null) {
                selInfo.setText("请选择" + typeName + "（双击一行可看详情）");
                actBtn.setEnabled(false);
                return;
            }
            // 适用版本不塞在这里——版本多的项目会把这条撑爆，详情页里单独看
            selInfo.setText(hit.title + "  ·  " + hit.author + "  ·  " + count(hit.downloads)
                    + " 下载  ·  双击看详情");
            actBtn.setEnabled(!downloading.get());
        }

        private void startDownload() {
            Modrinth.Hit hit = list.getSelectedValue();
            if (hit == null || !downloading.compareAndSet(false, true)) {
                return;
            }
            actBtn.setEnabled(false);
            progress.setValue(0);
            progress.setVisible(true);
            taskStatus.setForeground(SUB);
            taskStatus.setText("正在获取下载地址...");
            new Thread(() -> {
                try {
                    String[] file = Modrinth.latestFile(hit.projectId);
                    final String filename = file[0];
                    final String url = file[1];
                    targetDir.mkdirs();
                    File target = new File(targetDir, filename.isEmpty()
                            ? hit.projectId + ".jar" : filename);
                    if (target.exists() && target.length() > 0) {
                        SwingUtilities.invokeLater(() -> {
                            taskStatus.setForeground(ACCENT);
                            taskStatus.setText("已存在，跳过：" + target.getName());
                            progress.setVisible(false);
                            downloading.set(false);
                            updateSel();
                        });
                        return;
                    }
                    SwingUtilities.invokeLater(() -> taskStatus.setText("正在下载 " + filename + " ..."));
                    Mirrors.download(url, target, (done, total) -> SwingUtilities.invokeLater(() -> {
                        if (total > 0) {
                            progress.setValue((int) Math.min(100, done * 100 / total));
                        }
                    }));
                    SwingUtilities.invokeLater(() -> {
                        taskStatus.setForeground(ACCENT);
                        taskStatus.setText("完成：" + target.getName() + " → " + target.getAbsolutePath());
                        progress.setVisible(false);
                        downloading.set(false);
                        updateSel();
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        taskStatus.setForeground(ERROR_COLOR);
                        taskStatus.setText("下载失败：" + ex.getMessage());
                        progress.setVisible(false);
                        downloading.set(false);
                        updateSel();
                    });
                }
            }).start();
        }

        // ---------------- 单项详情页 ----------------

        private JPanel buildDetailPage() {
            JPanel page = new JPanel(new BorderLayout(0, 14));
            page.setOpaque(false);
            page.setBorder(BorderFactory.createEmptyBorder(20, 30, 22, 30));

            JPanel head = new JPanel(new BorderLayout(14, 0));
            head.setOpaque(false);
            dBack.setPreferredSize(new Dimension(80, 32));
            dBack.addActionListener(e -> backToList());
            head.add(dBack, BorderLayout.WEST);

            JPanel titles = new JPanel();
            titles.setOpaque(false);
            titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
            dName.setFont(new Font("微软雅黑", Font.BOLD, 22));
            dName.setForeground(TEXT);
            dName.setAlignmentX(LEFT_ALIGNMENT);
            dMeta.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            dMeta.setForeground(SUB);
            dMeta.setAlignmentX(LEFT_ALIGNMENT);
            titles.add(dName);
            titles.add(Box.createVerticalStrut(4));
            titles.add(dMeta);
            head.add(titles, BorderLayout.CENTER);
            page.add(head, BorderLayout.NORTH);

            dDesc.setEditable(false);
            dDesc.setLineWrap(true);
            dDesc.setWrapStyleWord(true);
            dDesc.setOpaque(false);
            dDesc.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            dDesc.setForeground(new Color(64, 68, 76));
            dDesc.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
            installLogMenu(dDesc);

            dVers.setEditable(false);
            dVers.setLineWrap(true);
            dVers.setWrapStyleWord(true);
            dVers.setOpaque(false);
            dVers.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            dVers.setForeground(new Color(64, 68, 76));
            dVers.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
            installLogMenu(dVers);

            JPanel cards = new JPanel(new BorderLayout(0, 12));
            cards.setOpaque(false);
            cards.add(card("简介", textScroll(dDesc, 80)), BorderLayout.NORTH);
            cards.add(card("这个项目支持的 MC 版本", textScroll(dVers, 0)), BorderLayout.CENTER);
            page.add(cards, BorderLayout.CENTER);

            JPanel foot = new JPanel(new BorderLayout(12, 0));
            foot.setOpaque(false);
            foot.add(dTarget, BorderLayout.CENTER);

            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            right.setOpaque(false);
            dProg.setStringPainted(true);
            dProg.setVisible(false);
            dProg.setPreferredSize(new Dimension(180, 16));
            dStatus.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            dStatus.setForeground(SUB);
            dGo.setEnabled(false);
            dGo.addActionListener(e -> {
                if (detailDone && !downloading.get()) {
                    backToList();
                } else {
                    detailDownload();
                }
            });
            right.add(dStatus);
            right.add(dProg);
            right.add(dGo);
            foot.add(right, BorderLayout.EAST);
            page.add(foot, BorderLayout.SOUTH);
            return page;
        }

        private JScrollPane textScroll(JTextArea area, int prefHeight) {
            JScrollPane sp = new JScrollPane(area);
            sp.setBorder(null);
            sp.setOpaque(false);
            sp.getViewport().setOpaque(false);
            if (prefHeight > 0) {
                sp.setPreferredSize(new Dimension(0, prefHeight));
            }
            return sp;
        }

        private JPanel card(String caption, JComponent body) {
            JPanel box = new JPanel(new BorderLayout(0, 8));
            box.setBackground(Color.WHITE);
            box.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(224, 227, 233)),
                    BorderFactory.createEmptyBorder(12, 14, 14, 14)));
            JLabel cap = new JLabel(caption);
            cap.setFont(new Font("微软雅黑", Font.BOLD, 12));
            cap.setForeground(SUB);
            box.add(cap, BorderLayout.NORTH);
            box.add(body, BorderLayout.CENTER);
            return box;
        }

        private File targetDirNow() {
            return new File(MainContentPanel.GAME_DIR, dirName);
        }

        private void openDetail(Modrinth.Hit hit) {
            detailHit = hit;
            detailDone = false;
            dName.setText(hit.title);
            dMeta.setText(hit.author + "  ·  " + count(hit.downloads) + " 下载  ·  "
                    + typeName + "  ·  Modrinth");
            dDesc.setText(hit.description == null || hit.description.trim().isEmpty()
                    ? "这个项目没写简介。" : hit.description);
            dDesc.setCaretPosition(0);
            dVers.setText(hit.versions.isEmpty()
                    ? "项目没标注适用版本。装之前先去实例页确认这个实例的 MC 版本对得上。"
                    : String.join("\u3000·\u3000", hit.versions));
            dVers.setCaretPosition(0);
            File dir = targetDirNow();
            dTarget.setText("装到　" + dir.getAbsolutePath());
            dTarget.setToolTipText(dir.getAbsolutePath());
            dProg.setVisible(false);
            dStatus.setForeground(SUB);
            dStatus.setText(hit.versions.isEmpty() ? "" : "支持 " + hit.versions.size() + " 个游戏版本");
            dGo.setText("下载到实例");
            dGo.setEnabled(!downloading.get());
            setFull(true);
            pages.show(deck, "detail");
        }

        private void backToList() {
            if (downloading.get()) {
                return;
            }
            pages.show(deck, "list");
            setFull(false);
            updateSel();
            list.repaint();
        }

        private void detailDownload() {
            Modrinth.Hit hit = detailHit;
            if (hit == null || !downloading.compareAndSet(false, true)) {
                return;
            }
            dGo.setEnabled(false);
            dGo.setText("下载中…");
            dProg.setIndeterminate(true);
            dProg.setVisible(true);
            dStatus.setForeground(SUB);
            dStatus.setText("正在获取下载地址…");
            new Thread(() -> {
                try {
                    String[] f = Modrinth.latestFileWithHash(hit.projectId);
                    final String filename = f[0].isEmpty() ? hit.projectId + ".jar" : f[0];
                    final File dir = targetDirNow();
                    dir.mkdirs();
                    final File target = new File(dir, filename);
                    if (target.exists() && target.length() > 0) {
                        SwingUtilities.invokeLater(() -> {
                            dProg.setVisible(false);
                            dStatus.setForeground(ACCENT);
                            dStatus.setText("已经装过了：" + target.getName());
                            dGo.setText("完成 · 返回列表");
                            dGo.setEnabled(true);
                            detailDone = true;
                            downloading.set(false);
                        });
                        return;
                    }
                    String hashTip = (f[2] == null || f[2].isEmpty()) ? "" : "（会校验 SHA-1）";
                    SwingUtilities.invokeLater(() -> {
                        dProg.setIndeterminate(false);
                        dProg.setValue(0);
                        dStatus.setText("正在下载 " + filename + hashTip);
                    });
                    Mirrors.Progress cb = (done, total) -> SwingUtilities.invokeLater(() -> {
                        if (total > 0) {
                            dProg.setValue((int) Math.min(100, done * 100 / total));
                        }
                    });
                    if (f[2] == null || f[2].isEmpty()) {
                        Mirrors.download(f[1], target, cb);
                    } else {
                        Mirrors.download(f[1], target, f[2], cb);
                    }
                    SwingUtilities.invokeLater(() -> {
                        dProg.setValue(100);
                        dProg.setVisible(false);
                        dStatus.setForeground(ACCENT);
                        dStatus.setText("完成：" + filename + " → " + dir.getAbsolutePath());
                        dGo.setText("完成 · 返回列表");
                        dGo.setEnabled(true);
                        detailDone = true;
                        downloading.set(false);
                    });
                } catch (Exception ex) {
                    String m = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                    SwingUtilities.invokeLater(() -> {
                        dProg.setVisible(false);
                        dStatus.setForeground(ERROR_COLOR);
                        dStatus.setText("下载失败：" + m);
                        dGo.setText("重试");
                        dGo.setEnabled(true);
                        downloading.set(false);
                    });
                }
            }).start();
        }

        /** 离开下载页时收起详情；正在下载就保持原样。 */
        void closeDetail() {
            if (!downloading.get()) {
                pages.show(deck, "list");
                setFull(false);
            }
        }

        private void setFull(boolean on) {
            MainWindow w = (MainWindow) SwingUtilities.getAncestorOfClass(MainWindow.class, this);
            if (w != null) {
                w.setDownloadFullScreen(on);
            }
        }

        private String count(long n) {
            if (n >= 100_000_000L) {
                return String.format(java.util.Locale.ROOT, "%.1f 亿", n / 100_000_000.0);
            }
            if (n >= 10_000L) {
                return String.format(java.util.Locale.ROOT, "%.1f 万", n / 10_000.0);
            }
            return String.valueOf(n);
        }
    }

    /** Mod/资源包结果渲染器：和「游戏」列表同一套行式卡片，不再是默认渲染器的灰底文字。 */
    private static final class HitRenderer extends JComponent implements ListCellRenderer<Modrinth.Hit> {

        private static final int ROW_H = 52;

        private final String projectType;
        private Image iconImage;
        private boolean selected;
        private String titleText = "";
        private String metaText = "";
        private String descText = "";

        HitRenderer(String projectType) {
            this.projectType = projectType;
            setOpaque(false);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Modrinth.Hit> list, Modrinth.Hit hit,
                                                     int index, boolean isSelected, boolean cellHasFocus) {
            selected = isSelected;
            iconImage = ModIcons.get(hit.projectId, hit.iconUrl, list::repaint);
            titleText = hit.title == null ? "" : hit.title;
            metaText = humanCount(hit.downloads) + " 下载 · " + (hit.author == null ? "" : hit.author);
            descText = shorten(hit.description, 240);
            // 行宽必须钉在列表可视宽内，否则 JList 会按文本首选宽度撑出横向滚动条
            int w = list.getWidth();
            if (w <= 0) {
                w = 520;
            }
            setPreferredSize(new Dimension(Math.max(240, w - 12), ROW_H));
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (selected) {
                g2.setColor(new Color(220, 245, 228));
                g2.fillRoundRect(2, 1, w - 5, h - 3, 10, 10);
            }

            int pad = 12;
            int iconSize = 28;
            drawIcon(g2, pad, (h - iconSize) / 2, iconSize);

            int textX = pad + iconSize + 12;
            int baseline1 = h / 2 - 3;
            int baseline2 = h / 2 + 14;

            Font sub = new Font("微软雅黑", Font.PLAIN, 11);
            g2.setFont(sub);
            FontMetrics fmSub = g2.getFontMetrics();
            String meta = fit(fmSub, metaText, Math.max(90, (w - textX - pad) / 3));
            int metaW = fmSub.stringWidth(meta);
            g2.setColor(new Color(120, 125, 135));
            g2.drawString(meta, w - pad - metaW, baseline1);

            Font titleFont = new Font("微软雅黑", Font.BOLD, 13);
            g2.setFont(titleFont);
            FontMetrics fmTitle = g2.getFontMetrics();
            String title = fit(fmTitle, titleText, Math.max(60, w - textX - pad - metaW - 14));
            g2.setColor(TEXT);
            g2.drawString(title, textX, baseline1);

            g2.setFont(sub);
            FontMetrics fmDesc = g2.getFontMetrics();
            String line = fit(fmDesc, descText, Math.max(60, w - textX - pad));
            g2.setColor(new Color(150, 155, 165));
            g2.drawString(line, textX, baseline2);
            g2.dispose();
        }

        private static String fit(FontMetrics fm, String s, int maxWidth) {
            if (s == null) {
                return "";
            }
            if (fm.stringWidth(s) <= maxWidth) {
                return s;
            }
            int len = s.length();
            while (len > 1 && fm.stringWidth(s.substring(0, len) + "…") > maxWidth) {
                len--;
            }
            return s.substring(0, len) + "…";
        }

        /** 画项目图标：优先用 Modrinth 提供的真实图标，没取到才退回字母块。 */
        private void drawIcon(Graphics2D g, int x, int y, int size) {
            if (iconImage != null) {
                Graphics2D gi = (Graphics2D) g.create();
                gi.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                gi.setClip(new java.awt.geom.RoundRectangle2D.Float(x, y, size, size, 8, 8));
                gi.drawImage(iconImage, x, y, size, size, null);
                gi.dispose();
                return;
            }
            Color base = "mod".equals(projectType) ? new Color(59, 130, 246)
                    : ("shader".equals(projectType) ? new Color(147, 114, 239) : new Color(245, 158, 11));
            String letter = "mod".equals(projectType) ? "M" : ("shader".equals(projectType) ? "S" : "R");
            g.setColor(base);
            g.fillRoundRect(x, y, size, size, 8, 8);
            g.setColor(Color.WHITE);
            g.setFont(new Font("微软雅黑", Font.BOLD, size / 2));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(letter, x + (size - fm.stringWidth(letter)) / 2,
                    y + (size - fm.getHeight()) / 2 + fm.getAscent());
        }

        private static String humanCount(long n) {
            if (n >= 100_000_000L) {
                return String.format(java.util.Locale.ROOT, "%.1f 亿", n / 100_000_000.0);
            }
            if (n >= 10_000L) {
                return String.format(java.util.Locale.ROOT, "%.1f 万", n / 10_000.0);
            }
            return String.valueOf(n);
        }
    }

    /**
     * Modrinth 项目图标缓存：内存 + 磁盘（launcher_data/cache/modrinth-icons），后台下载。
     *
     * <p>Modrinth 搜索结果里的 icon_url 多数是 .webp（ImageIO 读不了），所以优先取
     * {@code https://cdn.modrinth.com/data/<项目ID>/icon.png}，那一条稳定是真 PNG。</p>
     */
    private static final class ModIcons {

        private static final java.util.Map<String, Image> MEM =
                new java.util.concurrent.ConcurrentHashMap<>();
        private static final java.util.Set<String> PENDING =
                java.util.concurrent.ConcurrentHashMap.newKeySet();
        private static final java.util.Set<String> FAILED =
                java.util.concurrent.ConcurrentHashMap.newKeySet();
        private static final File DIR = DmclPaths.dataFile("cache/modrinth-icons");
        private static final int CACHE_PX = 64;

        static Image get(String projectId, String iconUrl, Runnable onReady) {
            final String key = projectId == null || projectId.isEmpty() ? iconUrl : projectId;
            if (key == null || key.isEmpty()) {
                return null;
            }
            Image got = MEM.get(key);
            if (got != null) {
                return got;
            }
            if (FAILED.contains(key)) {
                return null;
            }
            File f = new File(DIR, key + ".img");
            if (f.isFile()) {
                try {
                    Image img = javax.imageio.ImageIO.read(f);
                    if (img != null) {
                        MEM.put(key, img);
                        return img;
                    }
                } catch (IOException ignored) {
                    // 缓存文件坏了就当没缓存，重新下
                }
            }
            if (!PENDING.add(key)) {
                return null;
            }
            final String[] sources = projectId == null || projectId.isEmpty()
                    ? new String[]{iconUrl}
                    : new String[]{"https://cdn.modrinth.com/data/" + projectId + "/icon.png", iconUrl};
            Thread t = new Thread(() -> {
                try {
                    byte[] data = fetchFirst(sources);
                    Image img = data == null ? null
                            : javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
                    if (img == null) {
                        FAILED.add(key);
                        return;
                    }
                    img = normalize(img);
                    MEM.put(key, img);
                    DIR.mkdirs();
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
                        out.write(data);
                    }
                    if (onReady != null) {
                        SwingUtilities.invokeLater(() -> {
                            onReady.run();
                            for (Window win : Window.getWindows()) {
                                if (win.isShowing()) {
                                    win.repaint();
                                }
                            }
                        });
                    }
                } catch (Exception e) {
                    FAILED.add(key);
                } finally {
                    PENDING.remove(key);
                }
            }, "dmcl-mod-icon");
            t.setDaemon(true);
            t.start();
            return null;
        }

        /** 依次试候选地址，跳过 ImageIO 读不了的 webp，返回第一份可信图片字节。 */
        private static byte[] fetchFirst(String[] urls) {
            for (String u : urls) {
                if (u == null || u.isEmpty()
                        || u.toLowerCase(java.util.Locale.ROOT).endsWith(".webp")) {
                    continue;
                }
                try {
                    byte[] d = fetch(u);
                    if (d != null && d.length > 8
                            && ((d[0] == (byte) 0x89 && d[1] == 0x50)
                            || (d[0] == (byte) 0xFF && d[1] == (byte) 0xD8)
                            || (d[0] == 0x47 && d[1] == 0x49))) {
                        return d;
                    }
                } catch (IOException ignored) {
                    // 换下一个地址
                }
            }
            return null;
        }

        /** 统一缩到 64×64，避免每次绘制都把 512px 原图缩成 28px。 */
        private static Image normalize(Image src) {
            java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(
                    CACHE_PX, CACHE_PX, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, CACHE_PX, CACHE_PX, null);
            g.dispose();
            return out;
        }

        private static byte[] fetch(String url) throws IOException {
            java.net.URLConnection conn = new java.net.URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "DiamondMinecraftLauncher/1.0.0");
            try (java.io.InputStream in = conn.getInputStream()) {
                return in.readAllBytes();
            }
        }
    }

    // ---------------- 小工具 ----------------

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

    private static String shorten(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
