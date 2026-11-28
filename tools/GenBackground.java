import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/** 生成启动器背景图（像素风草原 + 钻石点缀），输出到 resources。 */
public class GenBackground {

    static final int W = 1600;
    static final int H = 1000;

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // 天空
        g.setPaint(new GradientPaint(0, 0, new Color(0x86c9ec), 0, 640, new Color(0xeff9ff)));
        g.fillRect(0, 0, W, H);

        cloud(g, 160, 150, 250, 32);
        cloud(g, 700, 96, 330, 40);
        cloud(g, 1220, 186, 220, 30);
        cloud(g, 400, 300, 200, 26);

        // 远山（阶梯）
        hill(g, -40, 604, 560, 130, new Color(0x7cb389));
        hill(g, 360, 604, 640, 170, new Color(0x8dbf98));
        hill(g, 880, 604, 720, 120, new Color(0x74ab82));

        // 草地
        g.setPaint(new GradientPaint(0, 600, new Color(0x76c968), 0, H, new Color(0x3e8a3b)));
        g.fillRect(0, 600, W, H - 600);
        for (int y = 636; y < H; y += 18) {
            g.setColor(new Color(0, 0, 0, 12));
            g.fillRect(0, y, W, 4);
        }

        tree(g, 120, 700, 150, 130);
        tree(g, 310, 770, 190, 160);
        tree(g, 1372, 716, 168, 138);
        tree(g, 1532, 790, 205, 150);

        diamond(g, 984, 706, 26);
        diamond(g, 1064, 766, 18);
        diamond(g, 618, 828, 22);

        // 暗角
        g.setPaint(new RadialGradientPaint(new Point(W / 2, H / 2), Math.max(W, H) * 0.78f,
                new float[]{0.5f, 1f},
                new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 96)}));
        g.fillRect(0, 0, W, H);

        g.dispose();
        File out = new File(args.length > 0 ? args[0]
                : "src/main/resources/icons/background.png");
        File parent = out.getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        ImageIO.write(img, "png", out);
        System.out.println("written " + out.getAbsolutePath() + " " + W + "x" + H);
    }

    static void cloud(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(255, 255, 255, 226));
        g.fillRect(x, y, w, h);
        g.fillRect(x + w / 5, y - h, w * 3 / 5, h);
        g.setColor(new Color(255, 255, 255, 176));
        g.fillRect(x + w / 3, y - h - h / 2, w * 2 / 5, h / 2);
    }

    static void hill(Graphics2D g, int x, int baseY, int w, int h, Color c) {
        g.setColor(c);
        int steps = 12;
        int seg = w / steps;
        for (int i = 0; i < steps; i++) {
            int sh = (int) (h * Math.sin(Math.PI * (i + 0.5) / steps));
            g.fillRect(x + i * seg, baseY - sh, seg + 1, sh);
        }
    }

    static void tree(Graphics2D g, int cx, int baseY, int trunkH, int crownW) {
        int trunkW = 22;
        g.setColor(new Color(0x6b4b2a));
        g.fillRect(cx - trunkW / 2, baseY - trunkH, trunkW, trunkH);
        Color a = new Color(0x3f8c3a);
        Color b = new Color(0x52a84a);
        int crownH = crownW * 2 / 3;
        for (int i = 0; i < 4; i++) {
            int w = crownW - i * crownW / 5;
            int y = baseY - trunkH - crownH + i * crownH / 4;
            g.setColor(i % 2 == 0 ? a : b);
            g.fillRect(cx - w / 2, y, w, crownH / 4 + 6);
        }
    }

    static void diamond(Graphics2D g, int x, int y, int r) {
        g.setColor(new Color(0x5fd8e8));
        g.fillPolygon(new int[]{x, x + r, x, x - r}, new int[]{y - r, y, y + r, y}, 4);
        g.setColor(new Color(255, 255, 255, 190));
        g.fillPolygon(new int[]{x, x + r / 2, x}, new int[]{y - r + 3, y, y}, 3);
    }
}
