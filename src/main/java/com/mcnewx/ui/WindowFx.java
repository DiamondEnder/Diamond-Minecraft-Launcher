package com.mcnewx.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;

/**
 * 窗口级的轻动效：只有三种，都不夸张。
 *
 * <ul>
 *   <li>{@link #zoomIn} —— 最大化 / 还原时的"放大进"，新内容从 97% 长到 100%，120ms。</li>
 *   <li>{@link #zoomOut} —— 最小化 / 关闭时的"缩小出"，内容缩到 94% 并淡进白底，110ms。</li>
 * </ul>
 *
 * <p>实现方式是在 glassPane 上盖一张内容快照，逐帧改缩放比和透明度；
 * 不改变真实窗口尺寸，所以不会跟系统动画打架。
 */
public final class WindowFx {

    private static final Color VEIL_WHITE = new Color(252, 253, 255);

    private WindowFx() {
    }

    /** 放大：内容从 98.5% 缩放到 100%，透明度 0.92 → 1（很轻，只是让切换有落点）。 */
    public static void zoomIn(JFrame frame) {
        run(frame, 0.985, 1.0, 0.92f, 1.0f, 120, false, null);
    }

    /** 缩小：内容从 100% 缩到 97%，同时淡进白底；结束后执行 after（最小化 / 关闭）。 */
    public static void zoomOut(JFrame frame, Runnable after) {
        run(frame, 1.0, 0.97, 1.0f, 0.0f, 120, true, after);
    }

    private static void run(JFrame frame, double s0, double s1, float a0, float a1,
                            int ms, boolean dimBack, Runnable after) {
        if (frame == null) {
            if (after != null) {
                after.run();
            }
            return;
        }
        JRootPane rp = frame.getRootPane();
        Container cp = frame.getContentPane();
        if (rp == null || cp == null || !frame.isShowing()
                || cp.getWidth() <= 0 || cp.getHeight() <= 0) {
            if (after != null) {
                after.run();
            }
            return;
        }
        BufferedImage snap = new BufferedImage(cp.getWidth(), cp.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = snap.createGraphics();
        cp.paint(g2);
        g2.dispose();

        JPanel glass = (JPanel) rp.getGlassPane();
        glass.removeAll();
        glass.setLayout(new BorderLayout());
        glass.setOpaque(false);

        final double[] scale = {s0};
        final float[] alpha = {a0};
        JComponent veil = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                int w = getWidth();
                int h = getHeight();
                if (dimBack) {
                    // 缩小时把底下一层慢慢盖成白，内容才真的"退场"
                    float white = Math.max(0f, Math.min(1f, 1f - alpha[0]));
                    g2.setColor(new Color(VEIL_WHITE.getRed(), VEIL_WHITE.getGreen(),
                            VEIL_WHITE.getBlue(), (int) (white * 255)));
                    g2.fillRect(0, 0, w, h);
                }
                double sc = scale[0];
                int dw = (int) Math.round(w * sc);
                int dh = (int) Math.round(h * sc);
                g2.setComposite(AlphaComposite.SrcOver.derive(
                        Math.max(0f, Math.min(1f, alpha[0]))));
                g2.drawImage(snap, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
                g2.dispose();
            }
        };
        veil.setOpaque(false);
        glass.add(veil, BorderLayout.CENTER);
        glass.setVisible(true);
        veil.repaint();

        final long start = System.currentTimeMillis();
        javax.swing.Timer timer = new javax.swing.Timer(16, null);
        timer.addActionListener(e -> {
            double p = Math.min(1.0, (System.currentTimeMillis() - start) / (double) ms);
            double k = 1 - Math.pow(1 - p, 3); // ease-out
            scale[0] = s0 + (s1 - s0) * k;
            alpha[0] = (float) (a0 + (a1 - a0) * k);
            veil.repaint();
            if (p >= 1.0) {
                timer.stop();
                glass.removeAll();
                glass.setVisible(false);
                glass.repaint();
                if (after != null) {
                    after.run();
                }
            }
        });
        timer.start();
    }
}
