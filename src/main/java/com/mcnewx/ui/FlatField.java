package com.mcnewx.ui;

import javax.swing.*;
import java.awt.*;

/**
 * 圆角输入框：白底 + 浅灰圆角描边，聚焦时描边转绿。
 *
 * <p>JTextField 默认是直角矩形，放进圆角界面里会显得格格不入，
 * 所以把它的底色和描边都改成自绘，再让文字照常由原来的 UI 画。
 */
public class FlatField extends JTextField {

    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color BORDER = new Color(224, 227, 233);
    private static final Color FOCUS = new Color(34, 197, 94);

    private Color fill = Color.WHITE;
    private final int radius;

    public FlatField() {
        this(10);
    }

    public FlatField(int radius) {
        this.radius = radius;
        setOpaque(false);
        setFont(new Font("微软雅黑", Font.PLAIN, 13));
        setForeground(TEXT);
        setCaretColor(TEXT);
        setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
    }

    @Override
    public void setBackground(Color c) {
        super.setBackground(c);
        this.fill = c;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(fill);
        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        g2.setColor(hasFocus() ? FOCUS : BORDER);
        g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        g2.dispose();
        super.paintComponent(g);
    }
}
