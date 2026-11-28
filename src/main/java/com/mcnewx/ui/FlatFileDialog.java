package com.mcnewx.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 自绘的文件/文件夹选择器，用来替掉 Swing 的 {@link JFileChooser}。
 *
 * <p>三种用法：
 * <ul>
 *   <li>{@link #chooseDir} —— 只选文件夹（游戏目录、图片文件夹）</li>
 *   <li>{@link #chooseOpen} —— 选文件；{@code allowDir} 为真时文件夹也能选（选 Java 主目录）</li>
 *   <li>{@link #chooseSave} —— 另存为，底部带文件名输入</li>
 * </ul>
 *
 * <p>双击文件夹进入，双击文件直接确定；路径栏可以直接粘路径回车跳转。
 */
public class FlatFileDialog extends FlatDialog {

    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color SUB = new Color(120, 125, 135);
    private static final Color HINT = new Color(160, 165, 175);
    private static final Color ACCENT = new Color(34, 197, 94);
    private static final Color NEUTRAL = new Color(243, 245, 249);
    private static final Color SEL_BG = new Color(220, 245, 228);
    private static final Color FOLDER = new Color(245, 184, 66);
    private static final Color FOLDER_DARK = new Color(214, 154, 42);

    private final boolean dirOnly;
    private final boolean allowDir;
    private final boolean save;

    private File current;
    private File result;
    private final JTextField pathField = new FlatField();
    private final DefaultListModel<Entry> model = new DefaultListModel<>();
    private final JList<Entry> list = new JList<>(model);
    private JTextField nameField;
    private final JButton okButton;

    private FlatFileDialog(Window owner, String title, File start,
                           boolean dirOnly, boolean allowDir, boolean save, String defaultName) {
        super(owner, title);
        this.dirOnly = dirOnly;
        this.allowDir = allowDir;
        this.save = save;
        this.current = (start != null && start.isDirectory()) ? start
                : (start != null && start.getParentFile() != null ? start.getParentFile()
                : new File(System.getProperty("user.home")));

        body().setBorder(BorderFactory.createEmptyBorder(headHeight(), 20, 18, 20));
        body().setLayout(new BorderLayout(0, 12));

        // --- 顶部：路径栏 + 上级 ---
        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        pathField.setPreferredSize(new Dimension(10, 34));
        pathField.addActionListener(e -> navigate(new File(pathField.getText().trim())));
        top.add(pathField, BorderLayout.CENTER);

        JButton up = new FlatButton("上一级", NEUTRAL, TEXT, 8, 12);
        up.setPreferredSize(new Dimension(78, 34));
        up.addActionListener(e -> {
            File parent = current.getParentFile();
            if (parent != null) {
                navigate(parent);
            }
        });
        top.add(up, BorderLayout.EAST);
        body().add(top, BorderLayout.NORTH);

        // --- 中间：条目列表 ---
        list.setCellRenderer(new EntryRenderer());
        list.setFixedCellHeight(34);
        list.setBackground(Color.WHITE);
        list.setSelectionBackground(SEL_BG);
        list.setSelectionForeground(TEXT);
        list.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    Entry entry = list.getSelectedValue();
                    if (entry == null) {
                        return;
                    }
                    if (entry.dir) {
                        if (save) {
                            navigate(entry.file); // 保存时双击文件夹 = 进目录
                        } else if (dirOnly || allowDir) {
                            // 允许选目录时，双击文件夹进目录；选中它要点「确定」
                            navigate(entry.file);
                        } else {
                            navigate(entry.file);
                        }
                    } else if (!dirOnly) {
                        result = entry.file;
                        dispose();
                    }
                }
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(224, 227, 233)));
        body().add(scroll, BorderLayout.CENTER);

        // --- 底部：文件名（保存）+ 按钮 ---
        JPanel bottom = new JPanel(new BorderLayout(10, 0));
        bottom.setOpaque(false);

        if (save) {
            JPanel nameRow = new JPanel(new BorderLayout(8, 0));
            nameRow.setOpaque(false);
            JLabel label = new JLabel("文件名");
            label.setFont(new Font("微软雅黑", Font.PLAIN, 12));
            label.setForeground(SUB);
            nameRow.add(label, BorderLayout.WEST);
            nameField = new FlatField();
            nameField.setText(defaultName == null ? "" : defaultName);
            nameField.setPreferredSize(new Dimension(10, 34));
            nameRow.add(nameField, BorderLayout.CENTER);
            bottom.add(nameRow, BorderLayout.CENTER);
        } else {
            JLabel tip = new JLabel(dirOnly ? "选中一个文件夹后点「选择」"
                    : (allowDir ? "选文件或文件夹都行" : "选中文件后点「打开」，双击也能直接打开"));
            tip.setFont(new Font("微软雅黑", Font.PLAIN, 11));
            tip.setForeground(HINT);
            bottom.add(tip, BorderLayout.CENTER);
        }

        JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        row.setOpaque(false);
        JButton cancel = new FlatButton("取消", NEUTRAL, TEXT, 8, 13);
        cancel.setPreferredSize(new Dimension(84, 34));
        cancel.addActionListener(e -> dispose());
        okButton = new FlatButton(save ? "保存" : (dirOnly ? "选择" : "打开"), ACCENT, Color.WHITE, 8, 13);
        okButton.setPreferredSize(new Dimension(84, 34));
        okButton.addActionListener(e -> confirm());
        row.add(cancel);
        row.add(okButton);
        bottom.add(row, BorderLayout.EAST);
        body().add(bottom, BorderLayout.SOUTH);

        setMinimumSize(new Dimension(560, 400));
        setSize(760, 540);
        setLocationRelativeTo(owner);
        setResizable(true);
        navigate(current);
    }

    // ---------------- 公开入口 ----------------

    /** 只选文件夹。 */
    public static File chooseDir(Component parent, String title, File start) {
        FlatFileDialog d = new FlatFileDialog(owner(parent), title, start, true, true, false, null);
        d.setVisible(true);
        return d.result;
    }

    /** 选文件（allowDir 时文件夹也可选）。 */
    public static File chooseOpen(Component parent, String title, File start, boolean allowDir) {
        FlatFileDialog d = new FlatFileDialog(owner(parent), title, start, false, allowDir, false, null);
        d.setVisible(true);
        return d.result;
    }

    /** 另存为。 */
    public static File chooseSave(Component parent, String title, File start, String defaultName) {
        FlatFileDialog d = new FlatFileDialog(owner(parent), title, start, false, false, true, defaultName);
        d.setVisible(true);
        return d.result;
    }

    private static Window owner(Component parent) {
        return parent == null ? null : SwingUtilities.getWindowAncestor(parent);
    }

    // ---------------- 内部逻辑 ----------------

    private void navigate(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return;
        }
        current = dir;
        pathField.setText(dir.getAbsolutePath());
        pathField.setCaretPosition(0);
        model.clear();
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        List<Entry> entries = new ArrayList<>();
        for (File f : files) {
            if (f.isHidden()) {
                continue;
            }
            if (f.isDirectory()) {
                entries.add(new Entry(f.getName(), f, true, 0));
            } else if (!dirOnly) {
                entries.add(new Entry(f.getName(), f, false, f.length()));
            }
        }
        entries.sort(Comparator.<Entry>comparingInt(e -> e.dir ? 0 : 1)
                .thenComparing(e -> e.name.toLowerCase()));
        for (Entry e : entries) {
            model.addElement(e);
        }
        if (save && nameField != null) {
            File existing = new File(current, nameField.getText().trim());
            okButton.setEnabled(!nameField.getText().trim().isEmpty());
        }
        list.repaint();
    }

    private void confirm() {
        Entry entry = list.getSelectedValue();
        if (save) {
            String name = nameField.getText().trim();
            if (name.isEmpty()) {
                return;
            }
            File target = new File(current, name);
            if (target.isDirectory()) {
                navigate(target);
                return;
            }
            result = target;
            dispose();
            return;
        }
        if (dirOnly) {
            // 选中文件夹 → 用它；选中文件或没选 → 用当前目录
            if (entry != null && entry.dir) {
                result = entry.file;
            } else {
                result = current;
            }
            dispose();
            return;
        }
        if (entry == null) {
            result = allowDir ? current : null;
            dispose();
            return;
        }
        result = entry.file;
        dispose();
    }

    // ---------------- 渲染 ----------------

    private final class EntryRenderer extends JPanel implements ListCellRenderer<Entry> {

        private final JLabel icon = new JLabel();
        private final JLabel name = new JLabel();
        private final JLabel info = new JLabel();
        private boolean selected;

        EntryRenderer() {
            super(new BorderLayout(10, 0));
            setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 12));
            icon.setPreferredSize(new Dimension(18, 18));
            name.setFont(new Font("微软雅黑", Font.PLAIN, 13));
            info.setFont(new Font("微软雅黑", Font.PLAIN, 11));
            info.setForeground(HINT);
            add(icon, BorderLayout.WEST);
            add(name, BorderLayout.CENTER);
            add(info, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Entry> list, Entry value,
                                                     int index, boolean isSelected, boolean cellHasFocus) {
            this.selected = isSelected;
            icon.setIcon(new ImageIcon(drawIcon(value.dir, 18)));
            name.setText(value.name);
            name.setForeground(TEXT);
            info.setText(value.dir ? "文件夹" : humanSize(value.size));
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(selected ? SEL_BG : Color.WHITE);
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.dispose();
        }
    }

    private static Image drawIcon(boolean dir, int size) {
        Image img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = (Graphics2D) img.getGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (dir) {
            g.setColor(FOLDER_DARK);
            g.fillRoundRect(1, 5, size - 2, size - 6, 4, 4);
            g.setColor(FOLDER);
            g.fillRoundRect(1, 3, size - 2, size - 8, 4, 4);
            g.setColor(FOLDER_DARK);
            g.fillRoundRect(3, 1, size / 2, 4, 2, 2);
        } else {
            g.setColor(new Color(226, 232, 240));
            g.fillRoundRect(3, 1, size - 6, size - 2, 3, 3);
            g.setColor(new Color(203, 213, 225));
            g.fillPolygon(new int[]{size - 8, size - 3, size - 3}, new int[]{1, 6, 1}, 3);
            g.setColor(new Color(148, 163, 184));
            for (int i = 0; i < 3; i++) {
                g.drawLine(6, 8 + i * 3, size - 6, 8 + i * 3);
            }
        }
        g.dispose();
        return img;
    }

    private static String humanSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024 * 1024) {
            return String.format("%.1f MB", bytes / (1024.0 * 1024));
        }
        return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    private static final class Entry {
        final String name;
        final File file;
        final boolean dir;
        final long size;

        Entry(String name, File file, boolean dir, long size) {
            this.name = name;
            this.file = file;
            this.dir = dir;
            this.size = size;
        }
    }
}
