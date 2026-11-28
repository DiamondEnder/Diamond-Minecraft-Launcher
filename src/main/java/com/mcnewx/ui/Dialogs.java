package com.mcnewx.ui;

import javax.swing.*;
import java.awt.*;

/**
 * 统一的消息框：白底、统一字体、圆角按钮。
 *
 * <p>替代 {@link JOptionPane} 的系统默认外观（金属灰底 + 方角按钮），
 * 让弹窗和启动器本体是同一套视觉语言。
 */
public final class Dialogs {

    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color NEUTRAL = new Color(243, 245, 249);

    private Dialogs() {
    }

    /** 提示（只有一个「知道了」）。 */
    public static void info(Component parent, String title, String message) {
        show(parent, title, message, null, new String[]{"知道了"});
    }

    /** 出错提示。 */
    public static void error(Component parent, String title, String message) {
        show(parent, title, message, null, new String[]{"知道了"});
    }

    /** 确认（确定 / 取消），确定返回 true。 */
    public static boolean confirm(Component parent, String title, String message) {
        return show(parent, title, message, null, new String[]{"确定", "取消"}) == 0;
    }

    /** 带自定义内容的确认框（比如安装实例名面板）。 */
    public static boolean customConfirm(Component parent, String title, JComponent body,
                                        String okText, String cancelText) {
        return show(parent, title, null, body, new String[]{okText, cancelText}) == 0;
    }

    /** 多选一，返回按钮下标。 */
    public static int choose(Component parent, String title, String message, String... options) {
        return show(parent, title, message, null, options);
    }

    private static int show(Component parent, String title, String message, JComponent body,
                            String[] options) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        final int[] result = {0};
        FlatDialog d = new FlatDialog(owner, title) {
            @Override
            protected void onCancel() {
                result[0] = -1; // 关窗 = 取消，不会误判成点了第一个按钮
                dispose();
            }
        };

        JPanel root = d.body();
        root.setLayout(new BorderLayout(0, 18));
        root.setOpaque(false);
        root.setBorder(BorderFactory.createEmptyBorder(46, 24, 20, 24));

        if (body != null) {
            root.add(body, BorderLayout.CENTER);
        } else {
            JLabel msg = new JLabel("<html><body style='width:360px'>" + esc(message) + "</body></html>");
            msg.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            msg.setForeground(TEXT);
            root.add(msg, BorderLayout.CENTER);
        }

        final int[] dummy = {0};
        JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        row.setOpaque(false);
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean primary = i == 0;
            FlatButton b = primary
                    ? new FlatButton(options[i], ACCENT, Color.WHITE, 10, 13)
                    : new FlatButton(options[i], NEUTRAL, TEXT, 10, 13);
            int w = b.getFontMetrics(b.getFont()).stringWidth(options[i]) + 46;
            b.setPreferredSize(new Dimension(Math.max(90, w), 36));
            b.addActionListener(e -> {
                result[0] = idx;
                d.dispose();
            });
            row.add(b);
        }
        root.add(row, BorderLayout.SOUTH);

        d.packCard();
        d.setLocationRelativeTo(parent);
        d.setVisible(true);
        return result[0];
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\n", "<br>");
    }
}
