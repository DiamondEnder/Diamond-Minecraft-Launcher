package com.mcnewx.ui;

import com.mcnewx.util.IconLoader;

import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * 整窗毛玻璃底座。
 *
 * <p>做法：把背景图按窗口尺寸 cover 铺开 → 缩到 1/{@link #SCALE} → 连续几次盒式模糊 →
 * 得到一张"模糊后的背景"低分辨率图。侧栏/内容区在自己的区域里按坐标取样这张图再叠半透明白，
 * 于是每个面板看到的是<b>它正下方那块背景的真实模糊</b>，而不是一块纯白。
 *
 * <p>纯 Java2D 实现，零第三方依赖；模糊只在窗口尺寸变化时重算一次。
 */
public final class Backdrop {

    /** 降采样倍数：4 表示模糊图是窗口尺寸的 1/4。 */
    private static final int SCALE = 4;

    /** 盒式模糊半径（作用在 1/4 图上，视觉半径约为 4 倍）。 */
    private static final int BLUR_RADIUS = 5;

    /** 模糊次数：3 次盒式模糊近似高斯。 */
    private static final int BLUR_PASSES = 3;

    private static Image source;
    private static BufferedImage blur;
    private static int builtW = -1;
    private static int builtH = -1;

    private Backdrop() {
    }

    /**
     * 在组件 {@code c} 的本地坐标里铺满"它所在位置对应的模糊背景"，再叠一层 {@code tint}。
     *
     * <p>组件的父级必须已经布局完成，否则坐标取不到，此时退化成纯色。
     */
    public static void paintGlass(Graphics g, JComponent c, Color tint) {
        int w = c.getWidth();
        int h = c.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        JRootPane root = c.getRootPane();
        if (root != null && c.getParent() != null) {
            ensure(root.getWidth(), root.getHeight());
            if (blur != null && builtW > 0 && builtH > 0) {
                Rectangle r = SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), root);
                int bw = blur.getWidth();
                int bh = blur.getHeight();
                // 模糊图可能比当前窗口旧（拖动缩放时复用上一张），按比例换算取样区域
                double kx = bw / (double) builtW;
                double ky = bh / (double) builtH;
                int sx = clamp((int) Math.floor(r.x * kx), 0, Math.max(0, bw - 1));
                int sy = clamp((int) Math.floor(r.y * ky), 0, Math.max(0, bh - 1));
                int sw = clamp((int) Math.ceil(r.width * kx), 1, bw - sx);
                int sh = clamp((int) Math.ceil(r.height * ky), 1, bh - sy);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                // 低分辨率模糊图拉伸回组件尺寸：双线性插值带来的平滑本身就是模糊的一部分
                g2.drawImage(blur, 0, 0, w, h, sx, sy, sx + sw, sy + sh, null);
            }
        }
        g2.setColor(tint);
        g2.fillRect(0, 0, w, h);
        g2.dispose();
    }

    /** 背景图（未模糊）供需要直接画的地方使用。 */
    public static Image source() {
        ensureSource();
        return source;
    }

    /**
     * 预览/自检用：强制按指定尺寸生成一张模糊背景并返回。
     * 正常运行时由 {@link #paintGlass} 自动触发，不需要调用这里。
     */
    public static synchronized BufferedImage buildPreview(int width, int height) {
        builtW = -1;
        builtH = -1;
        ensure(width, height);
        return blur;
    }

    private static synchronized void ensure(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        // 尺寸只差一点点时复用上一张模糊图（按比例取样即可对齐），避免拖拽缩放时反复重算
        if (blur != null && Math.abs(width - builtW) <= 40 && Math.abs(height - builtH) <= 40) {
            return;
        }
        builtW = width;
        builtH = height;
        int sw = Math.max(8, width / SCALE);
        int sh = Math.max(8, height / SCALE);
        BufferedImage small = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = small.createGraphics();
        ensureSource();
        if (source != null && source.getWidth(null) > 0) {
            double s = Math.max(sw / (double) source.getWidth(null),
                    sh / (double) source.getHeight(null));
            int dw = (int) Math.ceil(source.getWidth(null) * s);
            int dh = (int) Math.ceil(source.getHeight(null) * s);
            g2.drawImage(source, (sw - dw) / 2, (sh - dh) / 2, dw, dh, null);
        } else {
            g2.setPaint(new GradientPaint(0, 0, new Color(248, 251, 253),
                    Math.max(1, sw), Math.max(1, sh), new Color(232, 238, 246)));
            g2.fillRect(0, 0, sw, sh);
            g2.dispose();
            blur = small;
            builtW = width;
            builtH = height;
            return;
        }
        g2.dispose();
        BufferedImage b = small;
        for (int i = 0; i < BLUR_PASSES; i++) {
            b = boxBlur(b, BLUR_RADIUS);
        }
        blur = b;
        builtW = width;
        builtH = height;
    }

    private static void ensureSource() {
        if (source != null) {
            return;
        }
        try {
            source = IconLoader.loadImage("/icons/background.jpg");
        } catch (RuntimeException e) {
            source = null;   // 资源缺失时退化成纯色，不影响启动
        }
    }

    /** 可分离盒式模糊：先横后竖，各一次。 */
    private static BufferedImage boxBlur(BufferedImage in, int radius) {
        int w = in.getWidth();
        int h = in.getHeight();
        int[] src = in.getRGB(0, 0, w, h, null, 0, w);
        int[] tmp = new int[w * h];
        int[] dst = new int[w * h];

        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int r = 0, g = 0, b = 0, cnt = 0;
                int from = Math.max(0, x - radius);
                int to = Math.min(w - 1, x + radius);
                for (int xx = from; xx <= to; xx++) {
                    int p = src[row + xx];
                    r += (p >> 16) & 0xff;
                    g += (p >> 8) & 0xff;
                    b += p & 0xff;
                    cnt++;
                }
                tmp[row + x] = 0xff000000 | ((r / cnt) << 16) | ((g / cnt) << 8) | (b / cnt);
            }
        }

        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int r = 0, g = 0, b = 0, cnt = 0;
                int from = Math.max(0, y - radius);
                int to = Math.min(h - 1, y + radius);
                for (int yy = from; yy <= to; yy++) {
                    int p = tmp[yy * w + x];
                    r += (p >> 16) & 0xff;
                    g += (p >> 8) & 0xff;
                    b += p & 0xff;
                    cnt++;
                }
                dst[y * w + x] = 0xff000000 | ((r / cnt) << 16) | ((g / cnt) << 8) | (b / cnt);
            }
        }

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        out.setRGB(0, 0, w, h, dst, 0, w);
        return out;
    }

    private static int clamp(int v, int min, int max) {
        return v < min ? min : Math.min(v, max);
    }
}
