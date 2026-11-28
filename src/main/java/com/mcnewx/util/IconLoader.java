package com.mcnewx.util;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

/**
 * 图标/图片资源加载工具。
 *
 * <p><b>强制约定</b>：加载图标一律通过 classpath 资源，即
 * {@code getClass().getResourceAsStream(...)} + {@link ImageIO#read(InputStream)}，
 * <b>严禁</b>使用 {@code new ImageIcon("绝对路径")}。
 *
 * <p>理由：绝对路径在打包、跨平台、换机器后不可移植；资源必须随 jar 一起分发，
 * 统一从 {@code src/main/resources/} 下按类路径加载。
 */
public final class IconLoader {

    private IconLoader() {
    }

    /**
     * 从 classpath 的 resources 加载图片为 {@link Image}。
     *
     * @param resourcePath 相对 resources 的路径，如 {@code "/icons/mcnewx.png"}
     * @return 加载后的图片
     * @throws IllegalStateException 资源不存在或读取失败
     */
    public static Image loadImage(String resourcePath) {
        try (InputStream in = IconLoader.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalArgumentException("资源不存在: " + resourcePath);
            }
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new IllegalStateException("加载图片失败: " + resourcePath, e);
        }
    }

    /** 便捷：加载为 Swing {@link ImageIcon}（用于按钮/菜单图标）。 */
    public static ImageIcon loadIcon(String resourcePath) {
        return new ImageIcon(loadImage(resourcePath));
    }

    /** 便捷：加载窗口图标（用于 {@code frame.setIconImage(...)}）。 */
    public static Image loadWindowIcon(String resourcePath) {
        return loadImage(resourcePath);
    }

    /**
     * 加载图片并把接近纯黑的背景像素转为透明。
     *
     * <p>用于自带黑色底的 PNG（原始 logo 是 24bpp 无 alpha 图，四角纯黑）。
     * 阈值取很低（默认 12）以确保立方体本身的深青色主体不被误删。
     */
    public static BufferedImage loadWithTransparentBlack(String resourcePath, int threshold) {
        Image img = loadImage(resourcePath);
        int w = img.getWidth(null);
        int h = img.getHeight(null);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics g = out.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        int[] pixels = out.getRGB(0, 0, w, h, null, 0, w);

        // 源图自带 alpha（已是透明底）时直接用，避免下面强制不透明把柔边磨成硬边
        for (int p : pixels) {
            if (((p >>> 24) & 0xff) < 255) {
                return out;
            }
        }

        for (int i = 0; i < pixels.length; i++) {
            int rgb = pixels[i];
            int r = (rgb >> 16) & 0xff;
            int gr = (rgb >> 8) & 0xff;
            int b = rgb & 0xff;
            if (r < threshold && gr < threshold && b < threshold) {
                pixels[i] = 0;              // 全透明
            } else {
                pixels[i] = 0xff000000 | rgb;   // 保留主体，强制不透明
            }
        }
        out.setRGB(0, 0, w, h, pixels, 0, w);
        return out;
    }

    /** 便捷：加载并把黑底转透明（阈值 12）。 */
    public static BufferedImage loadWithTransparentBlack(String resourcePath) {
        return loadWithTransparentBlack(resourcePath, 12);
    }

    /**
     * 把接近纯黑的背景像素换成指定底色（不透明），得到一张可以无缝贴在浅色面板上的图标。
     *
     * <p>比"抠成透明"更适合黑底 PNG：透明版缩放到目标尺寸时，边缘的半黑像素会与面板底色
     * 混合成一圈暗边；直接换成面板底色就没有这个问题。
     */
    public static BufferedImage loadWithBackdrop(String resourcePath, java.awt.Color backdrop) {
        Image img = loadImage(resourcePath);
        int w = img.getWidth(null);
        int h = img.getHeight(null);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics g = out.createGraphics();
        g.setColor(backdrop);
        g.fillRect(0, 0, w, h);
        g.drawImage(img, 0, 0, null);
        g.dispose();
        int br = backdrop.getRed();
        int bg = backdrop.getGreen();
        int bb = backdrop.getBlue();
        int[] pixels = out.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < pixels.length; i++) {
            int r = (pixels[i] >> 16) & 0xff;
            int gr = (pixels[i] >> 8) & 0xff;
            int b = pixels[i] & 0xff;
            if (r < 60 && gr < 60 && b < 60) {
                pixels[i] = (br << 16) | (bg << 8) | bb;
            }
        }
        out.setRGB(0, 0, w, h, pixels, 0, w);
        return out;
    }

    /** 把图片等比缩放到目标画布内并居中（避免非等比拉伸变形）。 */
    public static BufferedImage fitInto(Image src, int canvasW, int canvasH) {
        int sw = src.getWidth(null);
        int sh = src.getHeight(null);
        double scale = Math.min(canvasW / (double) sw, canvasH / (double) sh);
        int w = Math.max(1, (int) Math.round(sw * scale));
        int h = Math.max(1, (int) Math.round(sh * scale));
        BufferedImage out = new BufferedImage(canvasW, canvasH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, (canvasW - w) / 2, (canvasH - h) / 2, w, h, null);
        g.dispose();
        return out;
    }
}
