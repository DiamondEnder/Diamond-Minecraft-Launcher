import com.mcnewx.ui.FlatTheme;
import com.mcnewx.ui.LoginDialog;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;

/** 自检：登录对话框离屏渲染成 PNG（不弹窗、不抢焦点）。 */
public class TestLoginShot {

    public static void main(String[] args) throws Exception {
        FlatTheme.install();
        SwingUtilities.invokeAndWait(() -> {
            try {
                LoginDialog d = new LoginDialog(null, () -> { });
                d.setSize(780, 560);
                d.addNotify();
                d.validate();
                shoot(d, "验证截图\\login-ms.png");
                clickTab(d, "离线登录");
                d.validate();
                shoot(d, "验证截图\\login-offline.png");
                clickTab(d, "正版登录");
                showFakeCode(d);
                d.validate();
                shoot(d, "验证截图\\login-code.png");
                d.dispose();
                System.out.println("OK");
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    private static void showFakeCode(LoginDialog d) throws Exception {
        Field box = LoginDialog.class.getDeclaredField("codeBox");
        box.setAccessible(true);
        JComponent c = (JComponent) box.get(d);
        Field code = LoginDialog.class.getDeclaredField("codeLabel");
        code.setAccessible(true);
        ((JLabel) code.get(d)).setText("ABCD-1234");
        c.setVisible(true);
        d.revalidate();
    }

    private static void shoot(JDialog d, String path) throws Exception {
        BufferedImage img = new BufferedImage(d.getWidth(), d.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, d.getWidth(), d.getHeight());
        d.getContentPane().paint(g);
        g.dispose();
        File out = new File(path);
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        System.out.println("saved " + out.getAbsolutePath());
    }

    private static void clickTab(Container c, String text) {
        for (Component child : c.getComponents()) {
            if (child instanceof JButton && text.equals(((JButton) child).getText())) {
                ((JButton) child).doClick();
                return;
            }
            if (child instanceof Container) {
                clickTab((Container) child, text);
            }
        }
    }
}
