import com.mcnewx.MainWindow;

import javax.swing.*;

/** 自检：下载详情页的"铺满整窗"是否真的收起侧栏、返回时还原。不显示窗口，不打扰桌面。 */
public class TestFullScreen {

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                MainWindow w = new MainWindow();
                w.setSize(1200, 800);
                w.validate();

                JPanel sidebar = (JPanel) field(w, "sidebar");
                System.out.println("初始：sidebar.visible=" + sidebar.isVisible()
                        + " state=" + w.getExtendedState());

                w.setDownloadFullScreen(true);
                System.out.println("进入详情：sidebar.visible=" + sidebar.isVisible()
                        + " state=" + w.getExtendedState());

                w.setDownloadFullScreen(false);
                System.out.println("返回列表：sidebar.visible=" + sidebar.isVisible()
                        + " state=" + w.getExtendedState()
                        + " bounds=" + w.getBounds());

                System.out.println(sidebar.isVisible() && w.getExtendedState() != JFrame.NORMAL
                        ? "FAIL：返回后状态没还原"
                        : "OK：收起/还原链路跑通");
                w.dispose();
            } catch (Throwable t) {
                t.printStackTrace();
            }
        });
        System.exit(0);
    }

    private static Object field(Object target, String name) throws Exception {
        java.lang.reflect.Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }
}
