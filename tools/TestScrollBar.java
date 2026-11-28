import com.mcnewx.ui.FlatTheme;

import javax.swing.*;

/** 自检：UIManager 指向 FlatScrollBarUI 之后，新建的滚动条真的拿到这个 UI 吗。 */
public class TestScrollBar {

    public static void main(String[] args) {
        FlatTheme.install();

        JScrollBar bar = new JScrollBar(JScrollBar.VERTICAL);
        System.out.println("JScrollBar UI = " + bar.getUI().getClass().getName());
        System.out.println("JScrollBar pref = " + bar.getPreferredSize());

        JScrollPane scroll = new JScrollPane(new JTextArea(20, 20));
        JScrollBar v = scroll.getVerticalScrollBar();
        System.out.println("JScrollPane 竖条 UI = " + v.getUI().getClass().getName());
        System.out.println("JScrollPane 竖条宽 = " + v.getPreferredSize().width);
        System.out.println("JScrollPane 竖条按钮 = " + v.getComponentCount());
    }
}
