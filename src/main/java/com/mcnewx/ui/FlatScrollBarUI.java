package com.mcnewx.ui;

import javax.swing.*;
import javax.swing.plaf.ComponentUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;

/**
 * 扁平细滚动条：没有上下三角按钮、没有凹槽、没有立体边框，只有一条 8px 的圆角滑块。
 *
 * <p>把 Swing 默认那套（Metal / Windows LAF 的箭头滚动条）彻底替掉，
 * 通过 {@link FlatTheme#install()} 一次性挂到所有滚动条上。
 */
public class FlatScrollBarUI extends BasicScrollBarUI {

    /**
     * 必须有这个：JScrollBar 通过 UIManager 里的类名调用静态 createUI。
     * 不写的话会继承到 BasicScrollBarUI.createUI，返回的是默认 Basic 实例，
     * 于是箭头按钮、灰色凹槽全都回来（UIManager 明明已指向本类）。
     */
    public static ComponentUI createUI(JComponent c) {
        return new FlatScrollBarUI();
    }

    private static final Color THUMB = new Color(198, 204, 214, 200);
    private static final Color THUMB_ACTIVE = new Color(166, 174, 190, 235);
    private static final int THICKNESS = 8;

    @Override
    protected void configureScrollBarColors() {
        thumbColor = THUMB;
        trackColor = new Color(0, 0, 0, 0);
    }

    @Override
    protected JButton createDecreaseButton(int orientation) {
        return zeroButton();
    }

    @Override
    protected JButton createIncreaseButton(int orientation) {
        return zeroButton();
    }

    private JButton zeroButton() {
        JButton b = new JButton();
        Dimension zero = new Dimension(0, 0);
        b.setPreferredSize(zero);
        b.setMinimumSize(zero);
        b.setMaximumSize(zero);
        b.setFocusable(false);
        b.setBorderPainted(false);
        b.setOpaque(false);
        return b;
    }

    @Override
    protected void paintTrack(Graphics g, JComponent c, Rectangle trackBounds) {
        // 轨道透明：让下层的半透明卡片 / 背景图直接透出来
    }

    @Override
    protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
        if (r.isEmpty() || !scrollbar.isEnabled()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(isThumbRollover() || isDragging ? THUMB_ACTIVE : THUMB);
        if (scrollbar.getOrientation() == JScrollBar.VERTICAL) {
            g2.fillRoundRect(r.x + 1, r.y + 1, Math.max(3, r.width - 2), Math.max(8, r.height - 2), 6, 6);
        } else {
            g2.fillRoundRect(r.x + 1, r.y + 1, Math.max(8, r.width - 2), Math.max(3, r.height - 2), 6, 6);
        }
        g2.dispose();
    }

    @Override
    public Dimension getPreferredSize(JComponent c) {
        if (scrollbar != null && scrollbar.getOrientation() == JScrollBar.HORIZONTAL) {
            return new Dimension(48, THICKNESS);
        }
        return new Dimension(THICKNESS, 48);
    }
}
