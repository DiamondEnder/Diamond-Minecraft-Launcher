package com.mcnewx.ui;

import javax.swing.*;
import java.awt.*;

/**
 * 圆角白底卡片容器（亮色扁平化风格）。
 *
 * <p>用于各管理页中把一块内容包成"卡片"：白色圆角底 + 细浅灰边框，
 * 内部用 BorderLayout 布局并自带内边距。
 */
public class Card extends JPanel {

    private final int radius;
    private final Color fill;
    private final Color border;

    /** 默认：半透明白底（208/255，让背景图透出来一点）、14px 圆角、浅灰细边框。 */
    public Card() {
        this(14, new Color(255, 255, 255, 208), new Color(224, 227, 233));
    }

    public Card(int radius, Color fill, Color border) {
        this.radius = radius;
        this.fill = fill;
        this.border = border;
        setOpaque(false);
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(fill);
        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        g2.setColor(border);
        g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        g2.dispose();
        super.paintComponent(g);
    }
}
