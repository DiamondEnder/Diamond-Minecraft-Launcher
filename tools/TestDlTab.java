import com.mcnewx.game.Modrinth;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 离屏渲染下载页「模组」列表（真实 Modrinth 数据 + 真实项目图标）。 */
public class TestDlTab {

    public static void main(String[] args) throws Exception {
        Class<?> catCls = Class.forName("com.mcnewx.DownloadPanel$CatButton");
        Constructor<?> catC = catCls.getDeclaredConstructor(String.class);
        catC.setAccessible(true);
        Method setActive = catCls.getDeclaredMethod("setActive", boolean.class);
        setActive.setAccessible(true);

        Class<?> hitCls = Class.forName("com.mcnewx.DownloadPanel$HitRenderer");
        Constructor<?> hitC = hitCls.getDeclaredConstructor(String.class);
        hitC.setAccessible(true);

        List<Modrinth.Hit> data;
        try {
            data = Modrinth.search("", "mod", 6);
            System.out.println("online hits=" + data.size());
        } catch (Exception e) {
            System.out.println("search failed, fallback: " + e);
            data = new ArrayList<>(Arrays.asList(
                    new Modrinth.Hit("a", "Fabric API", "Lightweight and modular API providing common hooks.", "modmuss50", 280000000L, Arrays.asList("1.21")),
                    new Modrinth.Hit("b", "Sodium", "A high-performance rendering engine replacement.", "jellysquid3", 250000000L, Arrays.asList("1.21"))));
        }
        for (Modrinth.Hit h : data) {
            System.out.println("  " + h.title + " | " + h.projectId + " | " + h.iconUrl);
        }

        JList<Modrinth.Hit> list = new JList<>(data.toArray(new Modrinth.Hit[0]));
        list.setCellRenderer((ListCellRenderer<Modrinth.Hit>) hitC.newInstance("mod"));
        list.setFixedCellHeight(52);
        list.setBackground(Color.WHITE);

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        String[] names = {"游戏", "模组", "资源包", "光影"};
        for (int i = 0; i < names.length; i++) {
            JButton b = (JButton) catC.newInstance(names[i]);
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            setActive.invoke(b, i == 1);
            left.add(b);
            left.add(Box.createVerticalStrut(8));
        }

        JPanel root = new JPanel(new BorderLayout(16, 0));
        root.setBackground(new Color(246, 248, 250));
        root.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        JPanel leftWrap = new JPanel(new BorderLayout());
        leftWrap.setOpaque(false);
        leftWrap.add(left, BorderLayout.NORTH);
        root.add(leftWrap, BorderLayout.WEST);

        JScrollPane sp = new JScrollPane(list);
        sp.setBorder(BorderFactory.createLineBorder(new Color(224, 227, 233)));
        root.add(sp, BorderLayout.CENTER);

        root.setSize(760, 360);
        layoutTree(root);

        // 第一次绘制触发图标加载，等一会儿再画第二次
        paintTo(root, 760, 360, "验证截图/dl-tab-pass1.png");
        Thread.sleep(5000);
        paintTo(root, 760, 360, "验证截图/dl-tab-new.png");
        System.out.println("OK dl-tab-new.png");
        System.exit(0);
    }

    private static void paintTo(Component c, int w, int h, String path) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        c.paint(g);
        g.dispose();
        ImageIO.write(img, "png", new File(path));
    }

    private static void layoutTree(Component c) {
        c.doLayout();
        if (c instanceof Container) {
            for (Component k : ((Container) c).getComponents()) {
                layoutTree(k);
            }
        }
    }
}
