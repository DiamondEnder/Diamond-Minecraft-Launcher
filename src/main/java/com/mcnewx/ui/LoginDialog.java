package com.mcnewx.ui;

import com.mcnewx.auth.AccountSession;
import com.mcnewx.auth.AuthManager;
import com.mcnewx.auth.MicrosoftAuth;
import com.mcnewx.auth.MsConfig;
import com.mcnewx.util.IconLoader;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.net.URI;

/**
 * 登录对话框（亮色扁平，左右分栏 + 两个 Tab）。
 *
 * <ul>
 *   <li><b>正版登录</b>：微软 OAuth 设备码流程，显示一次性验证码，用户在浏览器里确认后
 *       自动完成 Xbox Live / XSTS / Minecraft 链路，拿到真正的正版档案。</li>
 *   <li><b>离线登录</b>：输入昵称即可（单人 / 局域网用）。</li>
 * </ul>
 *
 * <p>正版登录需要一个 Microsoft 应用 ID（client id），存在
 * {@code launcher_data/msa-client.txt}，界面里可以直接改。
 */
public class LoginDialog extends FlatDialog {

    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color HINT = new Color(160, 165, 175);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color LINE = new Color(232, 235, 241);
    private static final Color FIELD_BORDER = new Color(224, 227, 233);

    /** 登录状态变化回调（用于刷新 UI）。 */
    public interface OnLogin {
        void onChanged();
    }

    private final CardLayout cards = new CardLayout();
    private final JPanel deck = new JPanel(cards);
    private final OnLogin callback;

    // ---- 正版登录控件 ----
    private final JTextField clientField = new JTextField();
    private final JButton msBtn = bigButton("在浏览器里登录微软账号", ACCENT, Color.WHITE);
    private final JPanel codeBox = new JPanel();
    private final JLabel codeLabel = new JLabel("----");
    private final JButton openBtn = smallButton("打开浏览器");
    private final JLabel msStatus = new JLabel(" ");
    private final JTextField pasteField = new FlatField();
    private final JPanel pasteBox = new JPanel();
    private final JButton pasteBtn = smallButton("已完成登录，继续");
    private volatile String verifyUri = "https://www.microsoft.com/link";
    private volatile boolean cancelled;
    private volatile boolean busy;

    // ---- 离线登录控件 ----
    private final JTextField nameField = new JTextField();

    private TabButton msTab;
    private TabButton offlineTab;

    public LoginDialog(Window owner, OnLogin callback) {
        super(owner, "登录 · Diamond Minecraft Launcher");
        this.callback = callback;

        setMinimumSize(new Dimension(720, 540));
        body().add(buildBrand(), BorderLayout.WEST);
        body().add(buildRight(), BorderLayout.CENTER);
        setSize(900, 660);
        setHeadTitle(""); // 左栏是绿色品牌区，不再在顶上压一行标题
        setLocationRelativeTo(owner);
        setResizable(true);

        AccountSession cur = AuthManager.INSTANCE.getCurrent();
        if (cur != null && !cur.isMicrosoft()) {
            nameField.setText(cur.getUsername());
        }
        clientField.setText(MsConfig.clientId());
        selectTab(true);
    }

    @Override
    protected void onCancel() {
        cancelled = true; // 关窗要中止正在进行的设备码轮询
        dispose();
    }

    // ---------------- 左侧品牌区 ----------------

    private JPanel buildBrand() {
        JPanel brand = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                GradientPaint gp = new GradientPaint(0, 0, new Color(238, 252, 243),
                        0, getHeight(), new Color(205, 240, 220));
                g2.setPaint(gp);
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(34, 197, 94, 30));
                g2.fillOval(-90, getHeight() - 150, 260, 260);
                g2.dispose();
            }
        };
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        brand.setPreferredSize(new Dimension(252, 0));
        brand.setBorder(BorderFactory.createEmptyBorder(46, 30, 26, 30));

        BufferedImage logo = IconLoader.loadWithBackdrop("/icons/mcnewx.png", new Color(233, 250, 239));
        JLabel icon = new JLabel(new ImageIcon(IconLoader.fitInto(logo, 76, 76)));
        icon.setAlignmentX(LEFT_ALIGNMENT);

        JLabel name = new JLabel("Diamond");
        name.setFont(new Font("微软雅黑", Font.BOLD, 26));
        name.setForeground(new Color(21, 24, 30));
        name.setAlignmentX(LEFT_ALIGNMENT);

        JLabel sub = new JLabel("Minecraft Launcher");
        sub.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        sub.setForeground(new Color(96, 104, 116));
        sub.setAlignmentX(LEFT_ALIGNMENT);

        JLabel line1 = new JLabel("离线 / 正版 双登录");
        line1.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        line1.setForeground(new Color(110, 120, 132));
        line1.setAlignmentX(LEFT_ALIGNMENT);

        JLabel line2 = new JLabel("实例隔离 · 三源下载 · 零第三方依赖");
        line2.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        line2.setForeground(new Color(110, 120, 132));
        line2.setAlignmentX(LEFT_ALIGNMENT);

        JLabel ver = new JLabel("v1.0.0 · 个人项目");
        ver.setFont(new Font("微软雅黑", Font.PLAIN, 11));
        ver.setForeground(HINT);
        ver.setAlignmentX(LEFT_ALIGNMENT);

        brand.add(icon);
        brand.add(Box.createVerticalStrut(16));
        brand.add(name);
        brand.add(Box.createVerticalStrut(4));
        brand.add(sub);
        brand.add(Box.createVerticalStrut(26));
        brand.add(line1);
        brand.add(Box.createVerticalStrut(6));
        brand.add(line2);
        brand.add(Box.createVerticalGlue());
        brand.add(ver);
        return brand;
    }

    // ---------------- 右侧内容 ----------------

    private JPanel buildRight() {
        JPanel right = new JPanel(new BorderLayout());
        right.setBackground(Color.WHITE);

        JPanel tabBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        tabBar.setBackground(Color.WHITE);
        tabBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
                BorderFactory.createEmptyBorder(14, 30, 0, 30)));
        msTab = new TabButton("正版登录");
        offlineTab = new TabButton("离线登录");
        msTab.addActionListener(e -> selectTab(true));
        offlineTab.addActionListener(e -> selectTab(false));
        tabBar.add(msTab);
        tabBar.add(offlineTab);
        right.add(tabBar, BorderLayout.NORTH);

        deck.setBackground(Color.WHITE);
        deck.add(buildMsPage(), "ms");
        deck.add(buildOfflinePage(), "offline");
        right.add(deck, BorderLayout.CENTER);

        // 明确的关闭入口：不是所有人都知道点右上角那个 X
        JPanel footBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        footBar.setBackground(Color.WHITE);
        footBar.setBorder(BorderFactory.createEmptyBorder(6, 30, 14, 30));
        JButton close = new FlatButton("关闭", new Color(243, 245, 249), TEXT, 8, 13);
        close.setPreferredSize(new Dimension(88, 32));
        close.addActionListener(e -> onCancel());
        footBar.add(close);
        right.add(footBar, BorderLayout.SOUTH);
        return right;
    }

    private void selectTab(boolean microsoft) {
        cards.show(deck, microsoft ? "ms" : "offline");
        msTab.setSelected(microsoft);
        offlineTab.setSelected(!microsoft);
        if (microsoft) {
            SwingUtilities.invokeLater(clientField::requestFocusInWindow);
        } else {
            SwingUtilities.invokeLater(nameField::requestFocusInWindow);
        }
    }

    // ---------------- 正版登录页 ----------------

    private JPanel buildMsPage() {
        JPanel body = new JPanel();
        body.setBackground(Color.WHITE);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(28, 32, 6, 32));

        body.add(title("使用 Microsoft 账号登录"));
        body.add(Box.createVerticalStrut(8));
        body.add(subText("正版账号可进入开启正版验证的服务器，皮肤与档案全部同步。"));
        body.add(Box.createVerticalStrut(4));
        body.add(subText("不需要注册任何应用，点下面的按钮直接登录。"));
        body.add(Box.createVerticalStrut(20));

        msBtn.setAlignmentX(LEFT_ALIGNMENT);
        msBtn.addActionListener(e -> startMsLogin());
        body.add(fixed(msBtn, 44));
        body.add(Box.createVerticalStrut(10));
        body.add(hintText("浏览器里登完会停在一个空白页面，把地址栏整条链接复制回下面就行。"));

        // ---- 粘贴回调链接（零配置流程）----
        pasteBox.setLayout(new BoxLayout(pasteBox, BoxLayout.Y_AXIS));
        pasteBox.setOpaque(false);
        pasteBox.setAlignmentX(LEFT_ALIGNMENT);
        pasteBox.setVisible(false);
        pasteBox.add(Box.createVerticalStrut(16));
        pasteBox.add(caption("把浏览器地址栏的链接粘到这里"));
        pasteBox.add(Box.createVerticalStrut(6));
        styleField(pasteField);
        pasteField.setToolTipText("https://login.live.com/oauth20_desktop.srf?code=…");
        pasteBox.add(fixed(pasteField, 38));
        pasteBox.add(Box.createVerticalStrut(10));
        pasteBtn.setAlignmentX(LEFT_ALIGNMENT);
        pasteBtn.addActionListener(e -> finishMsaLogin());
        pasteBox.add(fixed(pasteBtn, 38));
        body.add(pasteBox);

        body.add(Box.createVerticalStrut(18));
        body.add(caption("可选：自己的 Microsoft 应用 ID"));
        body.add(Box.createVerticalStrut(6));
        styleField(clientField);
        clientField.setToolTipText("填了它才走「验证码」方式登录；不填也没关系，上面的浏览器登录足够");
        body.add(fixed(clientField, 38));
        body.add(Box.createVerticalStrut(4));
        body.add(hintText("留空 = 直接用浏览器登录（推荐）；想用验证码方式再填 Azure 公共客户端 ID"));

        // ---- 验证码区（开始登录后出现）----
        codeBox.setLayout(new BoxLayout(codeBox, BoxLayout.Y_AXIS));
        codeBox.setOpaque(false);
        codeBox.setAlignmentX(LEFT_ALIGNMENT);
        codeBox.setVisible(false);

        JLabel codeHint = new JLabel("在浏览器打开下面这个页面，输入验证码：");
        codeHint.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        codeHint.setForeground(SUB);
        codeHint.setAlignmentX(LEFT_ALIGNMENT);
        codeBox.add(codeHint);
        codeBox.add(Box.createVerticalStrut(10));

        codeLabel.setFont(new Font("Consolas", Font.BOLD, 30));
        codeLabel.setForeground(new Color(18, 150, 70));
        codeLabel.setAlignmentX(LEFT_ALIGNMENT);
        codeBox.add(codeLabel);
        codeBox.add(Box.createVerticalStrut(10));

        openBtn.setAlignmentX(LEFT_ALIGNMENT);
        openBtn.addActionListener(e -> openBrowser());
        codeBox.add(fixed(openBtn, 34));
        body.add(codeBox);
        body.add(Box.createVerticalGlue());

        // 状态行固定在页脚：内容再长也不会被挤出可视区
        JPanel foot = new JPanel();
        foot.setBackground(Color.WHITE);
        foot.setLayout(new BoxLayout(foot, BoxLayout.Y_AXIS));
        foot.setBorder(BorderFactory.createEmptyBorder(0, 32, 20, 32));
        msStatus.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        msStatus.setForeground(SUB);
        msStatus.setAlignmentX(LEFT_ALIGNMENT);
        foot.add(fixed(msStatus, 20));
        foot.add(Box.createVerticalStrut(6));
        foot.add(hintText("登录过程不经过任何第三方服务器，令牌直接存本机。"));

        JPanel page = new JPanel(new BorderLayout());
        page.setBackground(Color.WHITE);
        page.add(body, BorderLayout.CENTER);
        page.add(foot, BorderLayout.SOUTH);
        return page;
    }

    private void startMsLogin() {
        if (busy) {
            return;
        }
        String cid = clientField.getText() == null ? "" : clientField.getText().trim();
        if (cid.isEmpty()) {
            startMsaLogin(); // 没填应用 ID：走零配置的浏览器授权
            return;
        }
        MsConfig.saveClientId(cid);
        setBusy(true);
        msStatus.setForeground(SUB);
        msStatus.setText("正在获取验证码…");
        codeBox.setVisible(false);

        final String clientId = cid;
        new Thread(() -> {
            try {
                MicrosoftAuth.DeviceCode dc = MicrosoftAuth.requestDeviceCode(clientId);
                SwingUtilities.invokeLater(() -> {
                    verifyUri = dc.verificationUri == null ? "https://www.microsoft.com/link" : dc.verificationUri;
                    codeLabel.setText(dc.userCode);
                    codeBox.setVisible(true);
                    netEffect();
                    msStatus.setForeground(SUB);
                    msStatus.setText("等待你在浏览器里确认…（" + (dc.expiresIn / 60) + " 分钟内有效）");
                    openBrowser();
                });
                MicrosoftAuth.TokenPair ms = MicrosoftAuth.poll(clientId, dc, () -> cancelled);
                AccountSession session = MicrosoftAuth.finish(ms, ms.refreshToken);
                AuthManager.INSTANCE.loginMicrosoft(session);
                SwingUtilities.invokeLater(() -> {
                    msStatus.setForeground(ACCENT);
                    msStatus.setText("登录成功：" + session.getUsername());
                    if (callback != null) {
                        callback.onChanged();
                    }
                    dispose();
                });
            } catch (InterruptedException ie) {
                // 用户关掉了对话框，安静退出
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    codeBox.setVisible(false);
                    setBusy(false);
                    msStatus.setForeground(new Color(220, 38, 38));
                    msStatus.setText(ex.getMessage() == null ? "登录失败" : ex.getMessage());
                });
            }
        }, "msa-login").start();
    }

    /** 零配置登录：打开浏览器授权页，等用户把回调链接粘回来。 */
    private void startMsaLogin() {
        pasteBox.setVisible(true);
        pasteField.requestFocusInWindow();
        msStatus.setForeground(SUB);
        msStatus.setText("已打开浏览器。登录完成后，把地址栏整条链接粘到下面。");
        verifyUri = MicrosoftAuth.msaAuthorizeUrl();
        openBrowser();
        netEffect();
    }

    /** 拿粘贴回来的链接换令牌。 */
    private void finishMsaLogin() {
        if (busy) {
            return;
        }
        String raw = pasteField.getText() == null ? "" : pasteField.getText().trim();
        String code = MicrosoftAuth.extractCode(raw);
        if (code == null) {
            msStatus.setForeground(new Color(220, 38, 38));
            msStatus.setText("没找到授权码：请复制以 oauth20_desktop.srf?code= 开头的那条链接。");
            pasteField.requestFocusInWindow();
            return;
        }
        setBusy(true);
        pasteBtn.setEnabled(false);
        msStatus.setForeground(SUB);
        msStatus.setText("正在换取令牌…");

        new Thread(() -> {
            try {
                MicrosoftAuth.TokenPair ms = MicrosoftAuth.exchangeCode(code);
                AccountSession session = MicrosoftAuth.finish(ms, ms.refreshToken);
                AuthManager.INSTANCE.loginMicrosoft(session);
                SwingUtilities.invokeLater(() -> {
                    msStatus.setForeground(ACCENT);
                    msStatus.setText("登录成功：" + session.getUsername());
                    if (callback != null) {
                        callback.onChanged();
                    }
                    dispose();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    setBusy(false);
                    pasteBtn.setEnabled(true);
                    msStatus.setForeground(new Color(220, 38, 38));
                    msStatus.setText(ex.getMessage() == null ? "登录失败" : ex.getMessage());
                });
            }
        }, "msa-code-login").start();
    }

    private void openBrowser() {
        try {
            Desktop.getDesktop().browse(new URI(verifyUri));
        } catch (Exception e) {
            codeLabel.setToolTipText(verifyUri);
            pasteField.setToolTipText(verifyUri);
        }
    }

    private void setBusy(boolean b) {
        busy = b;
        msBtn.setText(b ? "登录中…" : "在浏览器里登录微软账号");
        msBtn.setEnabled(!b);
        clientField.setEnabled(!b);
        pasteBtn.setEnabled(!b);
    }

    /** 让布局立刻重算出验证码区的高度。 */
    private void netEffect() {
        revalidate();
        repaint();
    }

    // ---------------- 离线登录页 ----------------

    private JPanel buildOfflinePage() {
        JLabel status = new JLabel(" ");
        status.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        status.setForeground(SUB);
        status.setAlignmentX(LEFT_ALIGNMENT);

        JPanel body = new JPanel();
        body.setBackground(Color.WHITE);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(28, 32, 6, 32));

        body.add(title("离线登录"));
        body.add(Box.createVerticalStrut(8));
        body.add(subText("输入游戏内昵称即可，不需要密码。适合单人、局域网联机。"));
        body.add(Box.createVerticalStrut(20));

        body.add(caption("游戏昵称"));
        body.add(Box.createVerticalStrut(6));
        styleField(nameField);
        body.add(fixed(nameField, 38));
        body.add(Box.createVerticalStrut(16));

        JButton loginBtn = bigButton("登录并保存账号", ACCENT, Color.WHITE);
        loginBtn.setAlignmentX(LEFT_ALIGNMENT);
        loginBtn.addActionListener(e -> {
            String name = nameField.getText() == null ? "" : nameField.getText().trim();
            if (name.isEmpty()) {
                status.setForeground(new Color(220, 38, 38));
                status.setText("昵称不能为空");
                nameField.requestFocusInWindow();
                return;
            }
            AuthManager.INSTANCE.loginOffline(name);
            if (callback != null) {
                callback.onChanged();
            }
            dispose();
        });
        body.add(fixed(loginBtn, 44));
        body.add(Box.createVerticalGlue());

        JPanel foot = new JPanel();
        foot.setBackground(Color.WHITE);
        foot.setLayout(new BoxLayout(foot, BoxLayout.Y_AXIS));
        foot.setBorder(BorderFactory.createEmptyBorder(0, 32, 20, 32));
        foot.add(fixed(status, 20));
        foot.add(Box.createVerticalStrut(6));
        foot.add(hintText("离线账号的 UUID 由昵称生成，和官方离线规则一致。"));

        JPanel page = new JPanel(new BorderLayout());
        page.setBackground(Color.WHITE);
        page.add(body, BorderLayout.CENTER);
        page.add(foot, BorderLayout.SOUTH);
        return page;
    }

    // ---------------- 小部件 ----------------

    private static JLabel title(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("微软雅黑", Font.BOLD, 22));
        l.setForeground(TEXT);
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private static JLabel caption(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        l.setForeground(SUB);
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private static JLabel subText(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        l.setForeground(SUB);
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private static JLabel hintText(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("微软雅黑", Font.PLAIN, 11));
        l.setForeground(HINT);
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private static JComponent fixed(JComponent c, int height) {
        c.setAlignmentX(LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        c.setPreferredSize(new Dimension(320, height));
        return c;
    }

    private static void styleField(JTextField f) {
        f.setFont(new Font("微软雅黑", Font.PLAIN, 14));
        f.setForeground(TEXT);
        f.setBackground(Color.WHITE);   // 与页面同色，只留一圈圆角描边
        f.setCaretColor(TEXT);
        f.setBorder(roundedBorder(FIELD_BORDER, 16, new Insets(8, 12, 8, 12)));
    }

    /** 圆角描边（不填充，配白底就是圆角输入框）。 */
    private static Border roundedBorder(Color color, int radius, Insets pad) {
        return new Border() {
            @Override
            public Insets getBorderInsets(Component c) {
                return new Insets(pad.top + 1, pad.left + 1, pad.bottom + 1, pad.right + 1);
            }

            @Override
            public boolean isBorderOpaque() {
                return false;
            }

            @Override
            public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(x, y, w - 1, h - 1, radius, radius);
                g2.dispose();
            }
        };
    }

    private static JButton bigButton(String text, Color bg, Color fg) {
        return new FlatButton(text, bg, fg, 12, 14);
    }

    private static JButton smallButton(String text) {
        return new FlatButton(text, new Color(243, 245, 249), TEXT, 10, 12);
    }

    /** 顶部 Tab：透明底，选中时绿色文字 + 下方 2px 绿线。 */
    private static final class TabButton extends JButton {
        private boolean selected;

        TabButton(String text) {
            super(text);
            setFont(new Font("微软雅黑", Font.PLAIN, 14));
            setBorderPainted(false);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(6, 18, 10, 18));
        }

        @Override
        public void setSelected(boolean b) {
            super.setSelected(b);
            selected = b;
            setForeground(b ? ACCENT : SUB);
            setFont(new Font("微软雅黑", b ? Font.BOLD : Font.PLAIN, 14));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (selected) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(ACCENT);
                g2.fillRect(14, getHeight() - 3, getWidth() - 28, 2);
                g2.dispose();
            }
        }
    }
}
