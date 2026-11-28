package com.mcnewx.ui;

import javax.swing.*;
import java.awt.*;

/**
 * 圆角按钮：底色自绘（hover 略深、禁用转灰），全应用统一按钮观感，
 * 用来替代 Swing 默认的方角、有边框的 JButton。
 */
public class FlatButton extends JButton {

    private Color fill;
    private final int radius;

    public FlatButton(String text, Color fill, Color foreground, int radius, int fontSize) {
        super(text);
        this.fill = fill;
        this.radius = radius;
        setFont(new Font("微软雅黑", Font.BOLD, fontSize));
        setForeground(foreground);
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
    }

    @Override
    public void setBackground(Color bg) {
        super.setBackground(bg);
        this.fill = bg;
    }

    @Override
    public Color getBackground() {
        return fill == null ? super.getBackground() : fill;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color c;
        if (!isEnabled()) {
            c = new Color(226, 230, 236);
        } else if (getModel().isRollover()) {
            c = fill.darker();
        } else {
            c = fill;
        }
        g2.setColor(c);
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
        g2.dispose();
        super.paintComponent(g);
    }
}
