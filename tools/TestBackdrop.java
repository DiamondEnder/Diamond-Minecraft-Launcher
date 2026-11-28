import com.mcnewx.ui.Backdrop;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/** 自检：确认毛玻璃用的模糊背景确实被降采样 + 模糊，而不是原图直接缩。 */
public class TestBackdrop {

    public static void main(String[] args) throws Exception {
        int w = 1000;
        int h = 700;
        BufferedImage b = Backdrop.buildPreview(w, h);
        if (b == null) {
            System.out.println("FAIL 模糊图未生成");
            return;
        }
        System.out.println("size=" + b.getWidth() + "x" + b.getHeight());

        // 统计：相邻像素平均差异。真模糊时这个值应明显小于清晰缩略图的同项指标
        double diff = 0;
        int n = 0;
        for (int y = 1; y < b.getHeight(); y++) {
            for (int x = 1; x < b.getWidth(); x++) {
                diff += Math.abs((b.getRGB(x, y) & 0xff) - (b.getRGB(x - 1, y) & 0xff));
                diff += Math.abs((b.getRGB(x, y) & 0xff) - (b.getRGB(x, y - 1) & 0xff));
                n += 2;
            }
        }
        System.out.printf("adjacentDelta=%.2f%n", diff / n);

        File out = new File("验证截图/backdrop_preview.png");
        ImageIO.write(b, "png", out);
        System.out.println("preview=" + out.getAbsolutePath());
    }
}
