package com.mcnewx;

import com.mcnewx.auth.AccountSession;
import com.mcnewx.auth.AuthManager;
import com.mcnewx.ui.LoginDialog;
import com.mcnewx.util.IconLoader;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 左侧侧边栏：磨砂玻璃底 + 分区式导航（账户 / 游戏 / 通用）。
 *
 * <p>结构参考成熟启动器（HMCL）：
 * 品牌区 → 「账户」分区（当前账号行，点击可切换账号）
 * → 「游戏」分区（实例 / 下载）→ 「通用」分区（工具箱 / 设置）。
 * 分区只用灰色小标题区分，<b>不画分界线</b>，组间以留白分隔。
 *
 * <p>视觉：侧边栏自身半透明（磨砂玻璃），浮在窗口背景之上；导航项为扁平胶囊，
 * hover 半透明白，选中为实心白胶囊。
 */
public class SidebarPanel extends JPanel {

    /** 页面名常量（与主内容区 CardLayout 卡名一致）。 */
    public static final String PAGE_HOME = "首页";
    public static final String PAGE_ACCOUNT = "账户";
    public static final String PAGE_INSTANCES = "实例";
    public static final String PAGE_DOWNLOAD = "下载";
    public static final String PAGE_TOOLBOX = "工具箱";
    public static final String PAGE_SETTINGS = "设置";

    /** 侧边栏宽度。 */
    private static final int SIDEBAR_WIDTH = 212;

    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(126, 132, 143);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color HOVER_GLASS = new Color(255, 255, 255, 120);
    private static final Color ACTIVE_GLASS = new Color(255, 255, 255, 230);
    private static final Color GLASS = new Color(247, 249, 252, 165);

    /** 当前选中导航项。 */
    private JButton activeNav;

    /** 全部导航项（按页面名快速定位）。 */
    private final List<NavButton> navButtons = new ArrayList<>();

    /** 页面切换回调（由主窗口注入，指向主内容区 switchTo）。 */
    private Consumer<String> onNavigate;

    /** 账号行文本。 */
    private final JLabel accountName = new JLabel("未登录");
    private final JLabel accountSub = new JLabel("点击登录");

    public SidebarPanel() {
        setOpaque(false);
        buildLayout();
        refreshAccount();
    }

    /** 设置导航点击回调；回调参数为页面名（{@link #PAGE_INSTANCES} 等）。 */
    public void setOnNavigate(Consumer<String> callback) {
        this.onNavigate = callback;
    }

    /** 磨砂玻璃底：正下方背景的真实模糊 + 半透明白，不画分界线。 */
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        com.mcnewx.ui.Backdrop.paintGlass(g2, this, GLASS);
        // 极淡的顶部高光，模拟磨砂玻璃的受光
        GradientPaint sheen = new GradientPaint(
                0, 0, new Color(255, 255, 255, 70),
                0, Math.max(1, getHeight() / 3), new Color(255, 255, 255, 0));
        g2.setPaint(sheen);
        g2.fillRect(0, 0, getWidth(), Math.max(1, getHeight() / 3));
        g2.dispose();
    }

    private void buildLayout() {
        setPreferredSize(new Dimension(SIDEBAR_WIDTH, 0));
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createEmptyBorder(16, 12, 16, 12));

        // ---- 品牌区：Logo + 名称 ----
        add(buildBrand());

        // ---- 账户 分区 ----
        add(Box.createVerticalStrut(18));
        add(section("账户"));
        add(Box.createVerticalStrut(6));
        add(new AccountRow());

        // ---- 首页（紧跟账户，独立入口）----
        add(Box.createVerticalStrut(8));
        add(nav(PAGE_HOME));

        // ---- 游戏 分区 ----
        add(Box.createVerticalStrut(16));
        add(section("游戏"));
        add(Box.createVerticalStrut(6));
        add(nav(PAGE_INSTANCES));
        add(Box.createVerticalStrut(2));
        add(nav(PAGE_DOWNLOAD));

        // ---- 通用 分区 ----
        add(Box.createVerticalStrut(16));
        add(section("通用"));
        add(Box.createVerticalStrut(6));
        add(nav(PAGE_TOOLBOX));
        add(Box.createVerticalStrut(2));
        add(nav(PAGE_SETTINGS));

        add(Box.createVerticalGlue());

        // 默认停在「首页」
        selectNav(PAGE_HOME, false);
    }

    /** 品牌行：透明化 logo（去黑底）+ 名称文字。 */
    private JComponent buildBrand() {
        JPanel brand = new JPanel(new BorderLayout(10, 0));
        brand.setOpaque(false);
        brand.setAlignmentX(LEFT_ALIGNMENT);
        brand.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

        BufferedImage logo = IconLoader.loadWithTransparentBlack("/icons/mcnewx.png");
        JLabel icon = new JLabel(new ImageIcon(IconLoader.fitInto(logo, 34, 34)));
        icon.setVerticalAlignment(SwingConstants.CENTER);
        brand.add(icon, BorderLayout.WEST);

        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
        JLabel name = new JLabel("Diamond");
        name.setForeground(TEXT);
        name.setFont(new Font("微软雅黑", Font.BOLD, 17));
        name.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = new JLabel("Minecraft Launcher");
        sub.setForeground(SUB);
        sub.setFont(new Font("微软雅黑", Font.PLAIN, 10));
        sub.setAlignmentX(LEFT_ALIGNMENT);
        texts.add(name);
        texts.add(Box.createVerticalStrut(1));
        texts.add(sub);
        brand.add(texts, BorderLayout.CENTER);
        return brand;
    }

    /** 分区小标题（灰色 11px，无分割线）。 */
    private JLabel section(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(SUB);
        label.setFont(new Font("微软雅黑", Font.PLAIN, 11));
        label.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private NavButton nav(String page) {
        NavButton item = new NavButton(page);
        navButtons.add(item);
        item.addActionListener(e -> selectNav(page, true));
        return item;
    }

    /** 切换选中项并通知主内容区切页。 */
    public void selectNav(String page, boolean notify) {
        for (NavButton item : navButtons) {
            item.setActive(page.equals(item.getText()));
        }
        if (notify && onNavigate != null) {
            onNavigate.accept(page);
        }
    }

    /** 兼容旧调用：返回当前选中的导航按钮。 */
    public JButton getActiveNav() {
        return activeNav;
    }

    /** 刷新账号行（登录/切换账号后调用）。 */
    public void refreshAccount() {
        AccountSession cur = AuthManager.INSTANCE.getCurrent();
        if (cur == null) {
            accountName.setText("未登录");
            accountSub.setText("点击登录");
        } else {
            accountName.setText(cur.getUsername());
            accountSub.setText(cur.isMicrosoft() ? "微软正版" : "离线模式");
        }
    }

    /** 打开账户窗口：列出所有账号，每个账号有自己的页面；里面还能继续加账号。 */
    private void openLogin() {
        Window owner = SwingUtilities.getWindowAncestor(this);
        new com.mcnewx.ui.AccountsDialog(owner, this::refreshAccount).setVisible(true);
    }

    /** 扁平胶囊导航项：hover 半透明白，选中实心白胶囊 + 左侧绿色短条。 */
    private final class NavButton extends JButton {

        private boolean hover;
        private boolean active;

        NavButton(String text) {
            super(text);
            setAlignmentX(LEFT_ALIGNMENT);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
            setPreferredSize(new Dimension(SIDEBAR_WIDTH - 24, 36));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setForeground(TEXT);
            setFont(new Font("微软雅黑", Font.PLAIN, 13));
            setHorizontalAlignment(SwingConstants.LEFT);
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 12));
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

        void setActive(boolean value) {
            if (active != value) {
                active = value;
                setFont(new Font("微软雅黑", value ? Font.BOLD : Font.PLAIN, 13));
                repaint();
            }
            if (value) {
                SidebarPanel.this.activeNav = this;
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (hover || active) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(active ? ACTIVE_GLASS : HOVER_GLASS);
                g2.fillRoundRect(0, 1, getWidth(), getHeight() - 2, 10, 10);
                if (active) {
                    g2.setColor(ACCENT);
                    g2.fillRoundRect(0, 9, 3, getHeight() - 18, 3, 3);
                }
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    /** 账号行：白玻璃胶囊 + 圆形头像 + 用户名 / 账号类型，点击打开登录框。 */
    private final class AccountRow extends JPanel {

        private boolean hover;

        AccountRow() {
            setOpaque(false);
            setLayout(new BorderLayout());
            setBorder(BorderFactory.createEmptyBorder(8, 50, 8, 10));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 54));
            setPreferredSize(new Dimension(SIDEBAR_WIDTH - 24, 54));
            setAlignmentX(LEFT_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            JPanel texts = new JPanel();
            texts.setOpaque(false);
            texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
            accountName.setForeground(TEXT);
            accountName.setFont(new Font("微软雅黑", Font.BOLD, 13));
            accountName.setAlignmentX(LEFT_ALIGNMENT);
            accountSub.setForeground(SUB);
            accountSub.setFont(new Font("微软雅黑", Font.PLAIN, 11));
            accountSub.setAlignmentX(LEFT_ALIGNMENT);
            texts.add(accountName);
            texts.add(Box.createVerticalStrut(2));
            texts.add(accountSub);
            add(texts, BorderLayout.CENTER);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    openLogin();
                }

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

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(255, 255, 255, hover ? 225 : 175));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            paintAvatar(g2, 10, (getHeight() - 32) / 2, 32);
            g2.dispose();
        }
    }

    /** 自绘圆形头像（绿色底 + 白色人形轮廓）。 */
    private static void paintAvatar(Graphics2D g2, int x, int y, int size) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(new Color(34, 197, 94));
        g2.fillOval(x, y, size, size);
        g2.setColor(new Color(255, 255, 255, 235));
        int cx = x + size / 2;
        int head = size / 3;
        g2.fillOval(cx - head / 2, y + size / 6, head, head);
        g2.fillArc(cx - size / 3, y + size / 2 - 2, size * 2 / 3, size * 2 / 3, 0, 180);
    }
}
