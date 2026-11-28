import com.mcnewx.ui.LoginDialog;

import javax.swing.*;

/** 自检：登录对话框能否正常构造、内容是否装配完整（不显示窗口）。 */
public class TestLogin {

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LoginDialog d = new LoginDialog(null, () -> { });
            System.out.println("size=" + d.getWidth() + "x" + d.getHeight());
            System.out.println("rootChildren=" + d.getContentPane().getComponentCount());
            d.pack();
            System.out.println("packed=" + d.getWidth() + "x" + d.getHeight());
            d.dispose();
        });
        System.out.println("OK");
    }
}
