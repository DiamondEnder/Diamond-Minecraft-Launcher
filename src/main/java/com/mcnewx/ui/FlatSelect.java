package com.mcnewx.ui;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 扁平化下拉选择器：白底圆角 + 细边框 + 自绘箭头 + 扁平圆角弹窗列表。
 *
 * <p>自带外观的两处坑都按"全部透明、只由自绘负责"处理：
 * <ul>
 *   <li>按钮：{@code contentAreaFilled(false)} + {@code setOpaque(false)}，圆角白底在 paintComponent 里画，
 *       四角不会再被 Swing 的白矩形填成方的。</li>
 *   <li>弹窗：{@code JPopupMenu} 透明、边框清零，里面只放一个自绘圆角面板；
 *       列表与滚动条都设透明，圆角外侧不会出现矩形白块。</li>
 * </ul>
 */
public class FlatSelect<E> extends JPanel {

    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color BORDER = new Color(222, 226, 232);
    private static final Color HOVER = new Color(247, 248, 250);
    private static final Color DISABLED = new Color(246, 247, 249);
    private static final Color ACTIVE = new Color(220, 245, 228);
    private static final Color POPUP_BORDER = new Color(214, 219, 226);

    /** 按钮圆角。 */
    private static final int RADIUS = 8;
    /** 弹窗圆角。 */
    private static final int POPUP_RADIUS = 12;

    private final JButton button = new JButton() {
        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = !isEnabled() ? DISABLED
                    : (getModel().isRollover() ? HOVER : Color.WHITE);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, RADIUS, RADIUS);
            g2.setColor(BORDER);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, RADIUS, RADIUS);
            g2.dispose();
            super.paintComponent(g);
        }
    };

    private final List<E> items = new ArrayList<>();
    private E selected;
    private Consumer<E> onChange;
    private String placeholder = "请选择";
    private int popupHeight = 220;

    public FlatSelect() {
        setLayout(new BorderLayout());
        setOpaque(false);

        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setOpaque(false);
        button.setForeground(TEXT);
        button.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setIcon(new ChevronIcon());
        button.setHorizontalTextPosition(SwingConstants.LEFT);
        button.setIconTextGap(0);
        button.setBorder(new PaddedBorder(2, 12, 2, 8));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> showPopup());
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.repaint();
            }
        });
        add(button, BorderLayout.CENTER);
        refreshText();
    }

    public void setItems(List<E> list) {
        items.clear();
        items.addAll(list);
        if (selected != null && !items.contains(selected)) {
            selected = null;
        }
        refreshText();
    }

    public E getSelected() {
        return selected;
    }

    public void setSelected(E value) {
        if (selected == value) {
            return;
        }
        selected = value;
        refreshText();
        if (onChange != null) {
            onChange.accept(value);
        }
    }

    /** 只改选中值，不触发 onChange（用于程序回填）。 */
    public void setSelectedSilently(E value) {
        selected = value;
        refreshText();
    }

    public void setOnChange(Consumer<E> callback) {
        this.onChange = callback;
    }

    public void setPlaceholder(String text) {
        this.placeholder = text;
        refreshText();
    }

    public void setPopupHeight(int px) {
        this.popupHeight = px;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (button != null) {
            button.setEnabled(enabled);
            button.repaint();
        }
    }

    private void refreshText() {
        button.setText(selected == null ? placeholder : String.valueOf(selected));
        button.setForeground(selected == null ? SUB : TEXT);
    }

    private void showPopup() {
        if (!button.isEnabled() || items.isEmpty()) {
            return;
        }

        // 外层完全透明：圆角只由内部的 RoundPanel 画，四个角不会再有白方块
        JPopupMenu popup = new JPopupMenu();
        popup.setOpaque(false);
        popup.setBackground(new Color(0, 0, 0, 0));
        popup.setBorder(new EmptyBorder(0, 0, 0, 0));

        DefaultListModel<E> model = new DefaultListModel<>();
        for (E item : items) {
            model.addElement(item);
        }
        JList<E> list = new JList<>(model);
        list.setOpaque(false);
        list.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        list.setFixedCellHeight(32);
        list.setBackground(new Color(0, 0, 0, 0));
        list.setSelectionBackground(ACTIVE);
        list.setSelectionForeground(TEXT);
        list.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(
                        l, value, index, isSelected, cellHasFocus);
                label.setOpaque(isSelected);   // 选中行才填底色，其余交给圆角面板
                label.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
                label.setFont(new Font("微软雅黑", Font.PLAIN, 13));
                label.setForeground(TEXT);
                return label;
            }
        });
        if (selected != null) {
            list.setSelectedValue(selected, true);
        }

        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setOpaque(false);
        scroll.getHorizontalScrollBar().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(32);

        // 宽度按最长的一项算：Java 路径那种长文本不会再被硬切掉
        FontMetrics fm = button.getFontMetrics(new Font("微软雅黑", Font.PLAIN, 13));
        int maxText = 0;
        for (E item : items) {
            maxText = Math.max(maxText, fm.stringWidth(String.valueOf(item)));
        }
        int width = Math.max(160, Math.max(button.getWidth(), maxText + 46));
        int screenW = Toolkit.getDefaultToolkit().getScreenSize().width;
        width = Math.min(width, Math.min(680, screenW - 80));
        int height = Math.min(popupHeight, Math.max(34, items.size() * 32 + 8));
        scroll.setPreferredSize(new Dimension(width - 20, height));

        RoundPanel round = new RoundPanel();
        round.setLayout(new BorderLayout());
        round.setBorder(new EmptyBorder(4, 4, 4, 4));
        round.add(scroll, BorderLayout.CENTER);
        round.setPreferredSize(new Dimension(width, height + 8));
        popup.add(round);

        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 1) {
                    E value = list.getSelectedValue();
                    if (value != null) {
                        popup.setVisible(false);
                        setSelected(value);
                    }
                }
            }
        });
        popup.show(button, 0, button.getHeight() + 2);
    }

    /** 弹窗内容层：自绘 12px 圆角白底 + 1px 细边框，其余全透明。 */
    private static final class RoundPanel extends JPanel {
        RoundPanel() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(0, 0, w - 1, h - 1, POPUP_RADIUS, POPUP_RADIUS);
            g2.setColor(POPUP_BORDER);
            g2.drawRoundRect(0, 0, w - 1, h - 1, POPUP_RADIUS, POPUP_RADIUS);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 右侧小箭头（自绘 V 形，避免字体缺字）。 */
    private static final class ChevronIcon implements Icon {
        @Override
        public int getIconWidth() {
            return 12;
        }

        @Override
        public int getIconHeight() {
            return 12;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(140, 146, 156));
            int w = 8;
            int h = 4;
            int cx = x + 6;
            int cy = y + 6;
            g2.setStroke(new BasicStroke(1.6f));
            g2.drawLine(cx - w / 2, cy - h / 2, cx, cy + h / 2);
            g2.drawLine(cx, cy + h / 2, cx + w / 2, cy - h / 2);
            g2.dispose();
        }
    }

    /** 只提供内边距、不画任何东西的边框（背景由 paintComponent 负责）。 */
    private static final class PaddedBorder extends AbstractBorder {
        private final Insets insets;

        PaddedBorder(int top, int left, int bottom, int right) {
            this.insets = new Insets(top, left, bottom, right);
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return insets;
        }

        @Override
        public Insets getBorderInsets(Component c, Insets target) {
            target.set(insets.top, insets.left, insets.bottom, insets.right);
            return target;
        }
    }
}
