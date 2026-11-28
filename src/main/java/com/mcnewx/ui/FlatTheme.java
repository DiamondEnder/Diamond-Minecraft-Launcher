package com.mcnewx.ui;

import javax.swing.*;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.awt.*;

/**
 * 全局去掉 Swing 默认外观里那些"一眼 Java"的部分。
 *
 * <p>覆盖项：滚动条（换成 {@link FlatScrollBarUI}）、焦点虚线框、滚动面板边框、
 * 弹窗与列表的默认底色、分割条（默认是一条厚重的 3D 灰边）。
 *
 * <p>必须在任何界面构造之前调用（{@code MainWindow.main} 的第一件事）。
 */
public final class FlatTheme {

    public static final Color LINE = new Color(232, 235, 241);

    private FlatTheme() {
    }

    public static void install() {
        // 滚动条：一条细滑块，没有箭头按钮
        UIManager.put("ScrollBarUI", FlatScrollBarUI.class.getName());
        UIManager.put("ScrollBar.width", 8);
        UIManager.put("ScrollBar.thumb", new Color(198, 204, 214, 200));
        UIManager.put("ScrollBar.track", new Color(0, 0, 0, 0));

        // 焦点虚线框一律去掉（我们自己画 hover / 选中态）
        Color none = new Color(0, 0, 0, 0);
        UIManager.put("Button.focus", none);
        UIManager.put("TextField.focus", none);
        UIManager.put("TextField.focusHighlight", none);
        UIManager.put("PasswordField.focus", none);
        UIManager.put("List.focusCellHighlightBorder", BorderFactory.createEmptyBorder());
        UIManager.put("List.focusSelectedCellHighlightBorder", BorderFactory.createEmptyBorder());
        UIManager.put("List.selectionBackground", new Color(220, 245, 228));
        UIManager.put("List.selectionForeground", new Color(26, 29, 36));
        UIManager.put("List.background", Color.WHITE);

        // 滚动面板不要再画默认的凹槽边框
        UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
        UIManager.put("Table.scrollPaneBorder", BorderFactory.createEmptyBorder());

        // 分割条：细一点，边框去掉（具体的线由 FlatSplit 自己画）
        UIManager.put("SplitPane.dividerSize", 8);
        UIManager.put("SplitPaneDivider.border", BorderFactory.createEmptyBorder());
        UIManager.put("SplitPane.border", BorderFactory.createEmptyBorder());

        // 默认弹窗 / 对话框用白底，别用 Metal 的灰
        UIManager.put("OptionPane.background", Color.WHITE);
        UIManager.put("OptionPane.messageForeground", new Color(26, 29, 36));
        UIManager.put("Panel.background", Color.WHITE);
        UIManager.put("ToolTip.background", new Color(255, 255, 255, 240));
        UIManager.put("ToolTip.foreground", new Color(60, 65, 74));
        UIManager.put("ToolTip.border", BorderFactory.createLineBorder(new Color(222, 226, 232)));
    }

    /**
     * 把 JSplitPane 的默认 3D 分割条换成一条 1px 浅线（两侧留白，不再有凸起/凹槽）。
     *
     * @param width 中间留白宽度，一般是 8–12
     */
    public static void flatSplit(JSplitPane split, int width) {
        if (split == null) {
            return;
        }
        split.setBorder(null);
        split.setOpaque(false);
        split.setDividerSize(width);
        split.setContinuousLayout(true);
        split.setUI(new BasicSplitPaneUI() {
            @Override
            public BasicSplitPaneDivider createDefaultDivider() {
                return new BasicSplitPaneDivider(this) {
                    @Override
                    public void paint(Graphics g) {
                        int w = getWidth();
                        int h = getHeight();
                        if (w <= 0 || h <= 0) {
                            return;
                        }
                        g.setColor(LINE);
                        g.fillRect((w - 1) / 2, 0, 1, h);
                    }
                };
            }
        });
    }
}
