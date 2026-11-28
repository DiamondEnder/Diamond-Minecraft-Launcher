import com.mcnewx.MainWindow;
import com.mcnewx.ui.FlatTheme;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** 离屏渲染主窗口「首页」，输出 PNG（不显示窗口、不抢焦点）。 */
public class TestHomeShot {

    public static void main(String[] args) throws Exception {
        FlatTheme.install();
        final MainWindow[] holder = new MainWindow[1];

        SwingUtilities.invokeAndWait(() -> {
            try {
                MainWindow w = new MainWindow();
                w.setSize(1280, 880);
                w.addNotify();
                w.validate();
                holder[0] = w;
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(4000); // 等实例扫描、Java 探测这类后台任务出结果

        SwingUtilities.invokeAndWait(() -> {
            try {
                MainWindow w = holder[0];
                if (w == null) {
                    throw new IllegalStateException("window not created");
                }
                w.validate();
                Container pane = w.getContentPane();
                BufferedImage img = new BufferedImage(pane.getWidth(), pane.getHeight(),
                        BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, img.getWidth(), img.getHeight());
                pane.paint(g);
                g.dispose();
                File out = new File("D:\\wdsj\\Diamond_Minecraft_Launcher\\验证截图\\home.png");
                out.getParentFile().mkdirs();
                ImageIO.write(img, "png", out);
                System.out.println("saved " + out.getAbsolutePath() + " " + img.getWidth() + "x" + img.getHeight());
                w.dispose();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        System.exit(0);
    }
}
