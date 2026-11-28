package com.mcnewx.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

/**
 * 无系统边框的圆角对话框。
 *
 * <p>Windows 给 JDialog 自动加的标题栏、1px 描边和方角，是整窗最"原生"的地方；
 * 这里全部自绘：透明白底窗口 + 四周柔和阴影 + 16px 圆角白卡 + 自绘关闭按钮，
 * 并且自己实现标题栏拖拽和八向边缘缩放（无边框窗口系统不会再给这些能力）。
 *
 * <p>标题栏是一条透明的覆盖条（不占内容布局），内容可以从卡片顶部一直铺到圆角边，
 * 所以左品牌栏这种"通栏"设计不会被切出一条白边。
 */
public class FlatDialog extends JDialog {

    private static final Color BORDER = new Color(224, 227, 233);
    private static final Color TEXT = new Color(26, 29, 36);
    private static final Color CLOSE_BG = new Color(236, 239, 244, 235);
    private static final Color CLOSE_HOVER = new Color(220, 38, 38);

    /** 阴影留白：窗口四周这一圈是半透明阴影，内容卡在里面。 */
    private static final int SHADOW = 10;
    private static final int RADIUS = 16;
    /** 边缘可拖拽缩放的宽度。 */
    private static final int EDGE = 7;
    /** 顶部覆盖条高度（拖拽区 + 关闭按钮）。 */
    private static final int HEAD = 46;

    private final JComponent card;
    private final JPanel headBar = new JPanel(new BorderLayout());
    private final JPanel body = new JPanel(new BorderLayout());
    private final JLabel titleLabel = new JLabel();

    private int dragX, dragY;
    private int resizeEdge;
    private Rectangle startBounds;

    public FlatDialog(Window owner, String title) {
        super(owner, title, ModalityType.APPLICATION_MODAL);

        setUndecorated(true);
        try {
            setBackground(new Color(0, 0, 0, 0)); // 逐像素透明，阴影才有渐变
        } catch (Exception ignored) {
            // 少数平台不支持半透明窗口：退化成不透明浅底
        }

        JPanel shell = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                for (int i = SHADOW; i >= 1; i--) {
                    g2.setColor(new Color(15, 23, 42, Math.max(2, 11 - i)));
                    g2.fillRoundRect(SHADOW - i, SHADOW - i,
                            getWidth() - 2 * (SHADOW - i), getHeight() - 2 * (SHADOW - i),
                            RADIUS + 2 * i, RADIUS + 2 * i);
                }
                g2.dispose();
            }
        };
        shell.setOpaque(false);
        shell.setBorder(BorderFactory.createEmptyBorder(SHADOW, SHADOW, SHADOW, SHADOW));

        card = new JComponent() {
            {
                setOpaque(false);
                setLayout(new BorderLayout());
                add(body, BorderLayout.CENTER);
                setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Color.WHITE);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, RADIUS, RADIUS);
                g2.setColor(BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, RADIUS, RADIUS);
                g2.dispose();
            }
        };

        headBar.setOpaque(false);
        headBar.setBorder(BorderFactory.createEmptyBorder(9, 22, 0, 10));
        headBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, HEAD));
        headBar.setPreferredSize(new Dimension(10, HEAD));
        headBar.setAlignmentY(0.0f); // 贴卡片顶部
        headBar.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));

        titleLabel.setFont(new Font("微软雅黑", Font.BOLD, 14));
        titleLabel.setForeground(TEXT);
        headBar.add(titleLabel, BorderLayout.CENTER);
        // 右上角不再放 X：关闭统一由窗口自己的「关闭 / 取消」按钮和 Esc 负责

        JPanel overlay = new JPanel();
        overlay.setLayout(new OverlayLayout(overlay));
        overlay.setOpaque(false);
        overlay.add(headBar);   // OverlayLayout 里先加的在最上层
        overlay.add(card);
        shell.add(overlay, BorderLayout.CENTER);
        setContentPane(shell);

        installDrag();
        installResize(shell);
        installEscape();
    }

    /** 内容区（BorderLayout），从卡片顶部开始，请自己留出 {@link #headHeight()} 的顶部空间。 */
    public JPanel body() {
        return body;
    }

    /** 标题栏上的标题文字（默认是窗口标题）。 */
    public void setHeadTitle(String text) {
        titleLabel.setText(text);
    }

    /** 内容装好之后调用：按内容大小确定窗口大小（已含阴影留白）。 */
    public void packCard() {
        pack();
    }

    /** 顶部覆盖条高度，供内容留白用。 */
    public static int headHeight() {
        return HEAD;
    }

    // ---------------- 自绘关闭按钮（标题栏已不放 X，保留实现备用） ----------------

    private JComponent buildCloseButton() {
        return new JComponent() {
            boolean hover;

            {
                setPreferredSize(new Dimension(34, 30));
                setMaximumSize(new Dimension(34, 30));
                setMinimumSize(new Dimension(34, 30));
                setToolTipText("关闭（Esc）");
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseEntered(MouseEvent e) {
                        hover = true;
                        repaint();
                    }

                    @Override
                    public void mouseExited(MouseEvent e) {
                        hover = false;
                        repaint();
                    }

                    @Override
                    public void mouseClicked(MouseEvent e) {
                        onCancel();
                    }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (hover) {
                    g2.setColor(CLOSE_HOVER);
                    g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                } else if (CLOSE_BG.getAlpha() > 0) {
                    g2.setColor(CLOSE_BG);
                    g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                }
                g2.setColor(hover ? Color.WHITE : new Color(80, 85, 95));
                g2.setStroke(new BasicStroke(2.0f));
                int p = 11;
                g2.drawLine(p, p, getWidth() - p - 1, getHeight() - p - 1);
                g2.drawLine(getWidth() - p - 1, p, p, getHeight() - p - 1);
                g2.dispose();
            }
        };
    }

    /** 按 Esc 的默认行为：关闭。子类可覆写。 */
    protected void onCancel() {
        dispose();
    }

    // ---------------- 拖拽 ----------------

    private void installDrag() {
        MouseAdapter a = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                dragX = e.getXOnScreen() - getX();
                dragY = e.getYOnScreen() - getY();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (isResizable()) {
                    setLocation(e.getXOnScreen() - dragX, e.getYOnScreen() - dragY);
                }
            }
        };
        headBar.addMouseListener(a);
        headBar.addMouseMotionListener(a);
    }

    // ---------------- 八向边缘缩放 ----------------

    private void installResize(JComponent shell) {
        MouseAdapter a = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int edge = edgeAt(e.getX(), e.getY());
                shell.setCursor(edge == 0 ? Cursor.getDefaultCursor()
                        : Cursor.getPredefinedCursor(cursorFor(edge)));
            }

            @Override
            public void mousePressed(MouseEvent e) {
                resizeEdge = edgeAt(e.getX(), e.getY());
                startBounds = getBounds();
                dragX = e.getXOnScreen();
                dragY = e.getYOnScreen();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (resizeEdge == 0 || !isResizable()) {
                    return;
                }
                int dx = e.getXOnScreen() - dragX;
                int dy = e.getYOnScreen() - dragY;
                Rectangle r = new Rectangle(startBounds);
                Dimension min = getMinimumSize();
                // 位：1 左 2 右 4 上 8 下
                if ((resizeEdge & 1) != 0) {
                    int w = Math.max(min.width, r.width - dx);
                    r.x = r.x + (r.width - w);
                    r.width = w;
                }
                if ((resizeEdge & 2) != 0) {
                    r.width = Math.max(min.width, r.width + dx);
                }
                if ((resizeEdge & 4) != 0) {
                    int h = Math.max(min.height, r.height - dy);
                    r.y = r.y + (r.height - h);
                    r.height = h;
                }
                if ((resizeEdge & 8) != 0) {
                    r.height = Math.max(min.height, r.height + dy);
                }
                setBounds(r);
            }
        };
        shell.addMouseListener(a);
        shell.addMouseMotionListener(a);
    }

    private int edgeAt(int x, int y) {
        int w = getContentPane().getWidth();
        int h = getContentPane().getHeight();
        int e = 0;
        if (x <= EDGE) {
            e |= 1;
        }
        if (x >= w - EDGE) {
            e |= 2;
        }
        if (y <= EDGE) {
            e |= 4;
        }
        if (y >= h - EDGE) {
            e |= 8;
        }
        return e;
    }

    private static int cursorFor(int edge) {
        switch (edge) {
            case 5:
            case 10:
                return Cursor.NW_RESIZE_CURSOR;
            case 6:
            case 9:
                return Cursor.NE_RESIZE_CURSOR;
            case 1:
            case 2:
                return Cursor.E_RESIZE_CURSOR;
            case 4:
            case 8:
                return Cursor.S_RESIZE_CURSOR;
            default:
                return Cursor.DEFAULT_CURSOR;
        }
    }

    private void installEscape() {
        JRootPane rp = getRootPane();
        rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "esc-close");
        rp.getActionMap().put("esc-close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                onCancel();
            }
        });
    }
}
