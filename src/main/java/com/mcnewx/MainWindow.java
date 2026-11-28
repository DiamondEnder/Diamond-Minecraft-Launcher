package com.mcnewx;

import com.mcnewx.util.IconLoader;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;

/**
 * Diamond Minecraft Launcher 主窗口（亮色扁平化风格）。
 *
 * <p>布局：顶部标题栏（显示项目名 + 自定义窗口按钮）/ 左侧侧边栏 / 主内容区。
 * 按平台自适应窗口框架：Windows 无边框 + 自定义按钮 + 拖拽，macOS 原生标题栏。
 */
public class MainWindow extends JFrame {

    /** 标题栏文字色。 */
    private static final Color TITLE_TEXT = new Color(26, 29, 36);

    /** 边缘缩放判定宽度（像素）。 */
    private static final int RESIZE_MARGIN = 7;

    // 拖动窗口用的坐标
    private int mouseX, mouseY;

    // 边缘缩放状态：1=西 2=东 4=北 8=南（可组合）
    private int resizeEdge;
    private boolean resizing;
    private Point resizeStart;
    private Rectangle resizeBounds;

    /** 侧边栏引用（登录后刷新账号行用）。 */
    private SidebarPanel sidebar;

    /** 根容器（背景图所在层）。 */
    private JPanel root;

    /**
     * 下载详情页要铺满整窗时把侧边栏收起来；返回列表时再放回来。
     * 标题栏（关闭/最大化/最小化）始终保留，否则窗口没法操作。
     */
    public void setSidebarVisible(boolean visible) {
        if (sidebar == null) {
            return;
        }
        sidebar.setVisible(visible);
        root.revalidate();
        root.repaint();
    }

    /** 进入下载详情时记下原来的窗口状态，返回列表时还原。 */
    private Rectangle downloadRestoreBounds;
    private int downloadRestoreState = JFrame.NORMAL;
    private boolean downloadFullScreen;

    /**
     * 下载详情页铺满整个屏幕：收起侧栏 + 把窗口最大化；返回列表时还原到原来的大小和位置。
     * 用户自己本来就是最大化的话，返回时保持最大化。
     */
    public void setDownloadFullScreen(boolean on) {
        if (on == downloadFullScreen) {
            return;
        }
        if (on) {
            downloadRestoreState = getExtendedState();
            downloadRestoreBounds = getBounds();
            setSidebarVisible(false);
            if (getExtendedState() != JFrame.MAXIMIZED_BOTH) {
                setExtendedState(JFrame.MAXIMIZED_BOTH);
            }
        } else {
            setSidebarVisible(true);
            if (getExtendedState() == JFrame.MAXIMIZED_BOTH
                    && downloadRestoreState != JFrame.MAXIMIZED_BOTH) {
                setExtendedState(JFrame.NORMAL);
                if (downloadRestoreBounds != null) {
                    setBounds(downloadRestoreBounds);
                }
            }
            downloadRestoreBounds = null;
        }
        downloadFullScreen = on;
        validate();
        repaint();
    }

    public MainWindow() {
        setTitle("Diamond Minecraft Launcher");
        setSize(1000, 700);
        setMinimumSize(new Dimension(860, 560));
        setIconImage(IconLoader.loadWithTransparentBlack("/icons/mcnewx.png"));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        boolean isMac = System.getProperty("os.name").toLowerCase().contains("mac");
        if (!isMac) {
            setUndecorated(true); // Windows/Linux：无边框 + 顶部自定义条
        }

        root = buildRootBackground();
        setContentPane(root);

        sidebar = new SidebarPanel();
        MainContentPanel content = new MainContentPanel();
        sidebar.setOnNavigate(content::switchTo);
        root.add(sidebar, BorderLayout.WEST);
        root.add(content, BorderLayout.CENTER);

        if (!isMac) {
            root.add(buildTitleBar(), BorderLayout.NORTH);
            initResizeSupport();   // 无边框窗口需要自己实现边缘拖拽缩放
        }

        // 全部装配完成后再居中，避免换 contentPane 导致尺寸/位置漂移
        setLocationRelativeTo(null);
    }

    /**
     * 窗口底层：整窗背景图（等比铺满）+ 淡白蒙层。
     * 侧边栏与内容区各自半透明叠加在上面，形成毛玻璃观感。
     */
    private JPanel buildRootBackground() {
        JPanel panel = new JPanel(new BorderLayout()) {
            private final Image bg = IconLoader.loadImage("/icons/background.jpg");

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                int w = getWidth();
                int h = getHeight();
                if (bg != null && bg.getWidth(null) > 0) {
                    double scale = Math.max(w / (double) bg.getWidth(null),
                            h / (double) bg.getHeight(null));
                    int dw = (int) Math.ceil(bg.getWidth(null) * scale);
                    int dh = (int) Math.ceil(bg.getHeight(null) * scale);
                    g2.drawImage(bg, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
                } else {
                    g2.setPaint(new GradientPaint(0, 0, new Color(248, 251, 253),
                            Math.max(1, w), Math.max(1, h), new Color(232, 238, 246)));
                    g2.fillRect(0, 0, w, h);
                }
                // 只压一层很薄的白：再厚就把背景图彻底糊掉了
                g2.setColor(new Color(255, 255, 255, 30));
                g2.fillRect(0, 0, w, h);
                g2.dispose();
            }
        };
        panel.setOpaque(true);
        panel.setBackground(new Color(240, 245, 250));
        return panel;
    }

    /** 登录/切换账号后刷新侧边栏账号行。 */
    public void refreshSidebarAccount() {
        if (sidebar != null) {
            sidebar.refreshAccount();
        }
    }

    /**
     * 无边框窗口的顶部条：半透明白（透出背景图）+ 项目名 + 拖拽 + 最小化/最大化/关闭。
     */
    private JPanel buildTitleBar() {
        JPanel titleBar = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(new Color(255, 255, 255, 208));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(226, 231, 238, 170));
                g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                g2.dispose();
            }
        };
        titleBar.setOpaque(false);
        titleBar.setPreferredSize(new Dimension(0, 36));

        // 左侧：项目名
        JLabel title = new JLabel("Diamond Minecraft Launcher");
        title.setForeground(TITLE_TEXT);
        title.setFont(new Font("微软雅黑", Font.BOLD, 13));
        title.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 0));
        titleBar.add(title, BorderLayout.WEST);

        // 拖拽功能绑定到顶栏空白区（最大化状态下不移动）
        titleBar.addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent e) {
                mouseX = e.getX();
                mouseY = e.getY();
            }
        });
        titleBar.addMouseMotionListener(new MouseAdapter() {
            public void mouseDragged(MouseEvent e) {
                if (getExtendedState() == JFrame.MAXIMIZED_BOTH) {
                    return;
                }
                setLocation(e.getXOnScreen() - mouseX, e.getYOnScreen() - mouseY);
            }
        });

        // 右上角控制按钮区
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        controlPanel.setOpaque(false);
        JButton minBtn = createControlButton("—", new Color(210, 213, 220));
        JButton maxBtn = createControlButton("□", new Color(210, 213, 220));
        JButton closeBtn = createControlButton("×", new Color(232, 17, 35)); // 红色关闭

        minBtn.addActionListener(e -> com.mcnewx.ui.WindowFx.zoomOut(this,
                () -> setState(JFrame.ICONIFIED)));
        maxBtn.addActionListener(e -> {
            setExtendedState(getExtendedState() == JFrame.MAXIMIZED_BOTH
                    ? JFrame.NORMAL : JFrame.MAXIMIZED_BOTH);
            com.mcnewx.ui.WindowFx.zoomIn(this);
        });
        closeBtn.addActionListener(e -> com.mcnewx.ui.WindowFx.zoomOut(this,
                () -> System.exit(0)));

        controlPanel.add(minBtn);
        controlPanel.add(maxBtn);
        controlPanel.add(closeBtn);
        titleBar.add(controlPanel, BorderLayout.EAST);

        return titleBar;
    }

    /**
     * 无边框窗口的边缘缩放：全局监听鼠标，在窗口四周 7px 内改变光标并支持拖拽改大小。
     * 最大化状态下不参与边缘缩放。
     */
    private void initResizeSupport() {
        setResizable(true);
        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if (!(event instanceof MouseEvent)) {
                return;
            }
            MouseEvent me = (MouseEvent) event;
            Point sp = me.getLocationOnScreen();
            int id = me.getID();

            if (id == MouseEvent.MOUSE_MOVED) {
                if (!resizing) {
                    int edge = edgeAt(sp);
                    setCursor(edge == 0 ? Cursor.getDefaultCursor() : cursorForEdge(edge));
                }
            } else if (id == MouseEvent.MOUSE_PRESSED && SwingUtilities.isLeftMouseButton(me)) {
                int edge = edgeAt(sp);
                if (edge != 0) {
                    resizing = true;
                    resizeEdge = edge;
                    resizeStart = sp;
                    resizeBounds = getBounds();
                }
            } else if (id == MouseEvent.MOUSE_DRAGGED && resizing) {
                applyResize(sp);
            } else if (id == MouseEvent.MOUSE_RELEASED) {
                resizing = false;
            }
        }, AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.MOUSE_EVENT_MASK);
    }

    /** 判断屏幕坐标落在窗口哪条边/角（位掩码；0 = 不在边缘）。 */
    private int edgeAt(Point p) {
        if (getExtendedState() == JFrame.MAXIMIZED_BOTH || !isVisible()) {
            return 0;
        }
        Rectangle b = getBounds();
        int e = 0;
        if (p.x <= b.x + RESIZE_MARGIN) {
            e |= 1;
        }
        if (p.x >= b.x + b.width - RESIZE_MARGIN) {
            e |= 2;
        }
        if (p.y <= b.y + RESIZE_MARGIN) {
            e |= 4;
        }
        if (p.y >= b.y + b.height - RESIZE_MARGIN) {
            e |= 8;
        }
        return e;
    }

    private static Cursor cursorForEdge(int edge) {
        switch (edge) {
            case 1:
            case 2:
                return Cursor.getPredefinedCursor(Cursor.W_RESIZE_CURSOR);
            case 4:
            case 8:
                return Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR);
            case 5:
                return Cursor.getPredefinedCursor(Cursor.NW_RESIZE_CURSOR);
            case 6:
                return Cursor.getPredefinedCursor(Cursor.NE_RESIZE_CURSOR);
            case 9:
                return Cursor.getPredefinedCursor(Cursor.SW_RESIZE_CURSOR);
            case 10:
                return Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR);
            default:
                return Cursor.getDefaultCursor();
        }
    }

    /** 按当前拖拽位置调整窗口大小（带最小尺寸约束）。 */
    private void applyResize(Point sp) {
        Rectangle b = new Rectangle(resizeBounds);
        int dx = sp.x - resizeStart.x;
        int dy = sp.y - resizeStart.y;
        int minW = getMinimumSize().width;
        int minH = getMinimumSize().height;

        if ((resizeEdge & 1) != 0) {
            b.x += dx;
            b.width -= dx;
        }
        if ((resizeEdge & 2) != 0) {
            b.width += dx;
        }
        if ((resizeEdge & 4) != 0) {
            b.y += dy;
            b.height -= dy;
        }
        if ((resizeEdge & 8) != 0) {
            b.height += dy;
        }
        if (b.width < minW) {
            if ((resizeEdge & 1) != 0) {
                b.x = b.x + b.width - minW;
            }
            b.width = minW;
        }
        if (b.height < minH) {
            if ((resizeEdge & 4) != 0) {
                b.y = b.y + b.height - minH;
            }
            b.height = minH;
        }
        setBounds(b);
    }

    /**
     * 创建顶栏控制按钮（亮色：默认深灰文字，hover 填充底 + 白字）
     */
    private JButton createControlButton(String text, Color hoverColor) {
        JButton btn = new JButton(text);
        btn.setPreferredSize(new Dimension(45, 35));
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setContentAreaFilled(false);
        btn.setForeground(new Color(80, 85, 95));
        btn.setFont(new Font("微软雅黑", Font.BOLD, 14));

        btn.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                btn.setContentAreaFilled(true);
                btn.setBackground(hoverColor);
                btn.setForeground(Color.WHITE);
            }

            public void mouseExited(MouseEvent e) {
                btn.setContentAreaFilled(false);
                btn.setForeground(new Color(80, 85, 95));
            }
        });
        return btn;
    }

    public static void main(String[] args) {
        com.mcnewx.ui.FlatTheme.install();   // 先去掉 Swing 默认外观，再建界面
        migrateLegacyGameDir();
        // 正版账号后台静默续期（离线账号或无 refreshToken 时直接返回，不联网）
        new Thread(() -> com.mcnewx.auth.AuthManager.INSTANCE.refreshMicrosoft(),
                "msa-refresh").start();
        SwingUtilities.invokeLater(() -> new MainWindow().setVisible(true));
    }

    /** 老版本用的是 {@code minecraft/}，统一改名成标准的 {@code .minecraft/}（目标已存在则不动）。 */
    private static void migrateLegacyGameDir() {
        File legacy = new File("minecraft").getAbsoluteFile();
        File standard = MainContentPanel.DEFAULT_GAME_DIR;
        if (legacy.isDirectory() && !standard.exists()) {
            legacy.renameTo(standard);
        }
    }
}
