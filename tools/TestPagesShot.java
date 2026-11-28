import com.mcnewx.MainContentPanel;
import com.mcnewx.MainWindow;
import com.mcnewx.ui.FlatTheme;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;

/** 离屏渲染主窗口指定页面，输出 PNG（不显示窗口）。用法：TestPagesShot <pageKey> <outPath> */
public class TestPagesShot {

    public static void main(String[] args) throws Exception {
        String page = args.length > 0 ? args[0] : "home";
        String outPath = args.length > 1 ? args[1] : "shots/" + page + ".png";

        FlatTheme.install();
        final MainWindow[] holder = new MainWindow[1];

        SwingUtilities.invokeAndWait(() -> {
            try {
                MainWindow w = new MainWindow();
                w.setSize(1600, 1100);
                w.addNotify();
                w.validate();
                holder[0] = w;
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(4500);

        SwingUtilities.invokeAndWait(() -> {
            try {
                MainContentPanel c = findContent(holder[0]);
                if (c != null) {
                    c.switchTo(pageOf(page));
                }
                holder[0].validate();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        Thread.sleep(5000); // 等下载列表、图标加载

        SwingUtilities.invokeAndWait(() -> {
            try {
                MainWindow w = holder[0];
                w.validate();
                Container pane = w.getContentPane();
                BufferedImage img = new BufferedImage(pane.getWidth(), pane.getHeight(),
                        BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, img.getWidth(), img.getHeight());
                paintTree(pane, g);
                g.dispose();
                File out = new File(outPath);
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

    private static void paintTree(Container c, Graphics2D g) {
        c.paint(g);
    }

    private static String pageOf(String key) {
        switch (key) {
            case "download": return "下载";
            case "toolbox": return "工具箱";
            case "settings": return "设置";
            case "instances": return "实例";
            default: return "首页";
        }
    }

    private static MainContentPanel findContent(Container root) throws Exception {
        for (Component c : root.getComponents()) {
            if (c instanceof MainContentPanel) {
                return (MainContentPanel) c;
            }
            if (c instanceof Container) {
                MainContentPanel r = findContent((Container) c);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }
}
