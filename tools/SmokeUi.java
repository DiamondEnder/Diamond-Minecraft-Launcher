import com.mcnewx.auth.AuthManager;
import com.mcnewx.ui.AccountsDialog;
import com.mcnewx.ui.FlatDialog;
import com.mcnewx.ui.FlatFileDialog;

import javax.swing.*;
import java.io.File;
import java.lang.reflect.Constructor;

/** 冒烟：新窗口能不能正常打包出来（不显示，只验证构造/布局/尺寸）。 */
public class SmokeUi {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                System.out.println("accounts=" + AuthManager.INSTANCE.list().size()
                        + " current=" + (AuthManager.INSTANCE.getCurrent() == null ? "none"
                        : AuthManager.INSTANCE.getCurrent().getUsername()));

                FlatDialog plain = new FlatDialog(null, "冒烟");
                plain.pack();
                System.out.println("FlatDialog " + plain.getSize());
                plain.dispose();

                AccountsDialog ad = new AccountsDialog(null, null);
                ad.pack();
                System.out.println("AccountsDialog " + ad.getSize());
                ad.dispose();

                Constructor<?> c = FlatFileDialog.class.getDeclaredConstructor(
                        java.awt.Window.class, String.class, File.class,
                        boolean.class, boolean.class, boolean.class, String.class);
                c.setAccessible(true);
                FlatFileDialog fd = (FlatFileDialog) c.newInstance(null, "测试",
                        new File(System.getProperty("user.home")), false, false, false, null);
                fd.pack();
                System.out.println("FlatFileDialog " + fd.getSize());
                fd.dispose();
                System.out.println("SMOKE OK");
            } catch (Throwable t) {
                t.printStackTrace();
            }
        });
        System.exit(0);
    }
}
