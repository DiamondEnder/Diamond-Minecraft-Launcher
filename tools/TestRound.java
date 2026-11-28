import com.mcnewx.ui.FlatButton;
import com.mcnewx.ui.FlatField;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** 离屏渲染：确认圆角输入框、圆角按钮、列表选中色在真实 Swing 渲染下成立。 */
public class TestRound {

    public static void main(String[] args) throws Exception {
        JPanel p = new JPanel();
        p.setBackground(new Color(245, 246, 248));
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));

        FlatField f = new FlatField();
        f.setText("搜索资源包");
        f.setPreferredSize(new Dimension(230, 30));
        f.setMaximumSize(new Dimension(230, 30));
        f.setAlignmentX(Component.LEFT_ALIGNMENT);

        FlatButton main = new FlatButton("下载", new Color(34, 197, 94), Color.WHITE, 8, 13);
        main.setPreferredSize(new Dimension(88, 32));
        main.setMaximumSize(new Dimension(88, 32));
        main.setAlignmentX(Component.LEFT_ALIGNMENT);

        FlatButton grey = new FlatButton("搜索", new Color(226, 229, 235), new Color(34, 197, 94), 8, 13);
        grey.setPreferredSize(new Dimension(88, 32));
        grey.setMaximumSize(new Dimension(88, 32));
        grey.setAlignmentX(Component.LEFT_ALIGNMENT);

        DefaultListModel<String> model = new DefaultListModel<>();
        model.addElement("Fresh Animations");
        model.addElement("Translations for Sodium");
        model.addElement("Motschen's Better Leaves");
        JList<String> list = new JList<>(model);
        list.setSelectedIndex(0);
        list.setFixedCellHeight(28);
        JScrollPane sp = new JScrollPane(list);
        sp.setPreferredSize(new Dimension(300, 90));
        sp.setMaximumSize(new Dimension(300, 90));
        sp.setAlignmentX(Component.LEFT_ALIGNMENT);

        p.add(f);
        p.add(Box.createVerticalStrut(10));
        p.add(main);
        p.add(Box.createVerticalStrut(8));
        p.add(grey);
        p.add(Box.createVerticalStrut(10));
        p.add(sp);

        JFrame fr = new JFrame();
        fr.setUndecorated(true);
        fr.getContentPane().add(p);
        fr.pack();
        BufferedImage img = new BufferedImage(Math.max(1, p.getWidth()), Math.max(1, p.getHeight()),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        p.paint(g);
        g.dispose();
        File out = new File("验证截图/round-test.png");
        ImageIO.write(img, "png", out);
        fr.dispose();
        System.out.println("ok " + img.getWidth() + "x" + img.getHeight() + " -> " + out.getAbsolutePath());
    }
}
