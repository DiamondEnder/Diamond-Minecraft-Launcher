package com.mcnewx.ui;

import com.mcnewx.auth.AccountSession;
import com.mcnewx.auth.AuthManager;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/**
 * 账户管理窗口：所有账号排成一行一行的卡片，点进某一行就是这个账号自己的页面。
 *
 * <p>「添加账户」走 {@link LoginDialog}（离线 / 正版都在里面），登录成功直接回到列表。
 */
public class AccountsDialog extends FlatDialog {

    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color HINT = new Color(160, 165, 175);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color LINE = new Color(232, 235, 241);
    private static final Color ROW_HOVER = new Color(247, 249, 251);
    private static final Color NEUTRAL = new Color(243, 245, 249);
    private static final Color[] AVATAR_COLORS = {
            new Color(34, 197, 94), new Color(59, 130, 246), new Color(147, 114, 239),
            new Color(245, 158, 11), new Color(236, 72, 153), new Color(20, 184, 166)
    };

    private final CardLayout cards = new CardLayout();
    private final JPanel deck = new JPanel(cards);
    private final JPanel listBox = new JPanel();
    private final Runnable onChanged;
    private final Window owner;

    public AccountsDialog(Window owner, Runnable onChanged) {
        super(owner, "账户");
        this.owner = owner;
        this.onChanged = onChanged;

        body().setBorder(BorderFactory.createEmptyBorder(headHeight(), 22, 20, 22));
        deck.setOpaque(false);
        body().add(deck, BorderLayout.CENTER);
        deck.add(buildListPage(), "list");
        deck.add(buildDetailPage(), "detail");

        // 底部固定「关闭」：两页都看得到，不用去找右上角的 X
        JPanel footBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        footBar.setOpaque(false);
        JButton closeBtn = new FlatButton("关闭", new Color(243, 245, 249), new Color(26, 29, 36), 8, 13);
        closeBtn.setPreferredSize(new Dimension(88, 32));
        closeBtn.addActionListener(e -> dispose());
        footBar.add(closeBtn);
        body().add(footBar, BorderLayout.SOUTH);

        setMinimumSize(new Dimension(660, 500));
        setSize(820, 660);
        setLocationRelativeTo(owner);
        setResizable(true);
        refreshList();
    }

    // ---------------- 列表页 ----------------

    private JPanel buildListPage() {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setOpaque(false);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = new JLabel("全部账户");
        title.setFont(new Font("微软雅黑", Font.BOLD, 15));
        title.setForeground(TEXT);
        header.add(title, BorderLayout.WEST);

        JButton add = new FlatButton("添加账户", ACCENT, Color.WHITE, 8, 13);
        add.setPreferredSize(new Dimension(108, 34));
        add.addActionListener(e -> addAccount());
        header.add(add, BorderLayout.EAST);
        page.add(header, BorderLayout.NORTH);

        listBox.setOpaque(false);
        listBox.setLayout(new BoxLayout(listBox, BoxLayout.Y_AXIS));
        JScrollPane scroll = new JScrollPane(listBox);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        page.add(scroll, BorderLayout.CENTER);

        JLabel tip = new JLabel("点一行进入该账号的页面；同一台电脑可以登录多个账号，随时切换。");
        tip.setFont(new Font("微软雅黑", Font.PLAIN, 11));
        tip.setForeground(HINT);
        page.add(tip, BorderLayout.SOUTH);
        return page;
    }

    private void refreshList() {
        listBox.removeAll();
        List<AccountSession> all = AuthManager.INSTANCE.list();
        AccountSession cur = AuthManager.INSTANCE.getCurrent();
        if (all.isEmpty()) {
            JLabel empty = new JLabel("还没有账号。点右上角「添加账户」，离线或微软正版都能登。");
            empty.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            empty.setForeground(SUB);
            empty.setBorder(BorderFactory.createEmptyBorder(24, 4, 0, 0));
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            listBox.add(empty);
        } else {
            for (AccountSession s : all) {
                boolean active = cur != null && cur.getUuid().equalsIgnoreCase(s.getUuid());
                listBox.add(new AccountRow(s, active));
                listBox.add(Box.createVerticalStrut(6));
            }
        }
        listBox.revalidate();
        listBox.repaint();
    }

    // ---------------- 详情页（每个账号自己的页面） ----------------

    private final JLabel dAvatar = new JLabel();
    private final JLabel dName = new JLabel();
    private final JLabel dType = new JLabel();
    private final JTextField dUuid = new JTextField();
    private final JButton dUse = new FlatButton("设为当前账号", ACCENT, Color.WHITE, 8, 13);
    private final JButton dRefresh = new FlatButton("刷新正版令牌", NEUTRAL, TEXT, 8, 13);
    private final JButton dRemove = new FlatButton("移除此账户", NEUTRAL, new Color(220, 38, 38), 8, 13);
    private AccountSession detailAccount;

    private JPanel buildDetailPage() {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setOpaque(false);

        JButton back = new FlatButton("← 返回账户列表", NEUTRAL, TEXT, 8, 12);
        back.setPreferredSize(new Dimension(132, 30));
        back.addActionListener(e -> cards.show(deck, "list"));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        top.setOpaque(false);
        top.add(back);
        page.add(top, BorderLayout.NORTH);

        JPanel card = new Card();
        card.setLayout(new BorderLayout(16, 14));
        card.setOpaque(false);

        dAvatar.setPreferredSize(new Dimension(64, 64));
        JPanel head = new JPanel(new BorderLayout(16, 0));
        head.setOpaque(false);
        head.add(dAvatar, BorderLayout.WEST);

        JPanel names = new JPanel();
        names.setOpaque(false);
        names.setLayout(new BoxLayout(names, BoxLayout.Y_AXIS));
        dName.setFont(new Font("微软雅黑", Font.BOLD, 22));
        dName.setForeground(TEXT);
        dName.setAlignmentX(Component.LEFT_ALIGNMENT);
        dType.setFont(new Font("微软雅黑", Font.PLAIN, 12));
        dType.setForeground(SUB);
        dType.setAlignmentX(Component.LEFT_ALIGNMENT);
        names.add(dName);
        names.add(Box.createVerticalStrut(4));
        names.add(dType);
        head.add(names, BorderLayout.CENTER);
        card.add(head, BorderLayout.NORTH);

        JPanel mid = new JPanel();
        mid.setOpaque(false);
        mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
        JLabel uuidLabel = new JLabel("UUID");
        uuidLabel.setFont(new Font("微软雅黑", Font.PLAIN, 11));
        uuidLabel.setForeground(HINT);
        uuidLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        dUuid.setEditable(false);
        dUuid.setFont(new Font("Consolas", Font.PLAIN, 12));
        dUuid.setForeground(SUB);
        dUuid.setBackground(Color.WHITE);
        dUuid.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
        dUuid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 20));
        dUuid.setAlignmentX(Component.LEFT_ALIGNMENT);
        mid.add(uuidLabel);
        mid.add(dUuid);
        card.add(mid, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        for (JButton b : new JButton[]{dUse, dRefresh, dRemove}) {
            b.setPreferredSize(new Dimension(b == dRemove ? 112 : 124, 34));
            actions.add(b);
        }
        dUse.addActionListener(e -> {
            if (detailAccount != null && AuthManager.INSTANCE.setCurrent(detailAccount.getUuid())) {
                refreshList();
                notifyChanged();
            }
        });
        dRefresh.addActionListener(e -> refreshToken());
        dRemove.addActionListener(e -> removeAccount());
        page.add(card, BorderLayout.CENTER);
        page.add(actions, BorderLayout.SOUTH);
        return page;
    }

    private void showDetail(AccountSession s) {
        detailAccount = s;
        boolean active = AuthManager.INSTANCE.getCurrent() != null
                && AuthManager.INSTANCE.getCurrent().getUuid().equalsIgnoreCase(s.getUuid());
        dName.setText(s.getUsername() + (active ? "  ·  使用中" : ""));
        dType.setText((s.isMicrosoft() ? "微软正版账号" : "离线账号") + "  ·  "
                + ("legacy".equals(s.getUserType()) ? "离线 UUID" : "正版 UUID"));
        dUuid.setText(s.getUuid());
        dUuid.setCaretPosition(0);
        dAvatar.setIcon(avatarIcon(s, 64));
        dRefresh.setEnabled(s.isMicrosoft());
        dUse.setEnabled(!active);
        cards.show(deck, "detail");
    }

    // ---------------- 动作 ----------------

    private void addAccount() {
        LoginDialog login = new LoginDialog(this, () -> {
            refreshList();
            notifyChanged();
        });
        login.setVisible(true);
        refreshList();
        notifyChanged();
    }

    private void refreshToken() {
        if (detailAccount == null || !detailAccount.isMicrosoft()) {
            return;
        }
        AuthManager.INSTANCE.setCurrent(detailAccount.getUuid());
        JButton b = dRefresh;
        b.setEnabled(false);
        b.setText("刷新中…");
        new Thread(() -> {
            boolean ok = AuthManager.INSTANCE.refreshMicrosoft();
            SwingUtilities.invokeLater(() -> {
                b.setEnabled(true);
                b.setText("刷新正版令牌");
                refreshList();
                notifyChanged();
                AccountSession now = AuthManager.INSTANCE.getCurrent();
                if (ok && now != null) {
                    Dialogs.info(AccountsDialog.this, "刷新成功", "已换到新的令牌，这次登录不用重新验证。");
                    showDetail(now);
                } else {
                    Dialogs.error(AccountsDialog.this, "刷新失败",
                    "没有拿到新令牌。可能是网络不通，或者这个账号的登录已经过期。\n"
                            + "重新登录一次就能恢复。");
                }
            });
        }, "account-refresh").start();
    }

    private void removeAccount() {
        if (detailAccount == null) {
            return;
        }
        boolean ok = Dialogs.confirm(this, "移除账户",
                "确定把「" + detailAccount.getUsername() + "」从这台电脑的账号列表里移除吗？\n"
                        + "只是删掉本地记录，游戏里的数据不受影响。");
        if (!ok) {
            return;
        }
        AuthManager.INSTANCE.remove(detailAccount.getUuid());
        detailAccount = null;
        refreshList();
        notifyChanged();
        cards.show(deck, "list");
    }

    private void notifyChanged() {
        if (onChanged != null) {
            onChanged.run();
        }
    }

    // ---------------- 头像 ----------------

    private static ImageIcon avatarIcon(AccountSession s, int size) {
        int idx = Math.abs(s.getUuid().hashCode()) % AVATAR_COLORS.length;
        Image img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = (Graphics2D) img.getGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(AVATAR_COLORS[idx]);
        g.fillRoundRect(0, 0, size, size, size / 3, size / 3);
        String initial = s.getUsername() == null || s.getUsername().isEmpty()
                ? "?" : s.getUsername().substring(0, 1).toUpperCase();
        g.setColor(Color.WHITE);
        g.setFont(new Font("微软雅黑", Font.BOLD, size * 2 / 5));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(initial, (size - fm.stringWidth(initial)) / 2, (size - fm.getHeight()) / 2 + fm.getAscent());
        g.dispose();
        return new ImageIcon(img);
    }

    // ---------------- 列表行 ----------------

    private final class AccountRow extends JPanel {

        private boolean hover;

        AccountRow(AccountSession s, boolean active) {
            super(new BorderLayout(12, 0));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 14));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
            setPreferredSize(new Dimension(10, 62));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            JLabel avatar = new JLabel(avatarIcon(s, 38));
            add(avatar, BorderLayout.WEST);

            JPanel texts = new JPanel();
            texts.setOpaque(false);
            texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
            JLabel name = new JLabel(s.getUsername());
            name.setFont(new Font("微软雅黑", Font.BOLD, 14));
            name.setForeground(TEXT);
            name.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel type = new JLabel(s.isMicrosoft() ? "微软正版" : "离线");
            type.setFont(new Font("微软雅黑", Font.PLAIN, 11));
            type.setForeground(SUB);
            type.setAlignmentX(Component.LEFT_ALIGNMENT);
            texts.add(name);
            texts.add(Box.createVerticalStrut(3));
            texts.add(type);
            add(texts, BorderLayout.CENTER);

            if (active) {
                JLabel badge = new JLabel("使用中");
                badge.setFont(new Font("微软雅黑", Font.PLAIN, 11));
                badge.setForeground(ACCENT);
                badge.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(new Color(34, 197, 94, 90), 1),
                        BorderFactory.createEmptyBorder(3, 8, 3, 8)));
                JPanel east = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
                east.setOpaque(false);
                east.add(badge);
                add(east, BorderLayout.EAST);
            }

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

                @Override
                public void mouseClicked(MouseEvent e) {
                    showDetail(s);
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(hover ? ROW_HOVER : Color.WHITE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
