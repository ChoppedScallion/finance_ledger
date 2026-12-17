package com.finance.ui.swing;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.math.BigDecimal;
import java.text.DecimalFormat;

/**
 * 视觉主题与通用组件。
 * 统一配色、字体、圆角控件，业务代码不直接碰 UIManager，全部走这里。
 */
public final class Theme {
    private Theme() {}

    // ================= 配色 =================
    public static final Color BG = new Color(0xF5, 0xF3, 0xEC);        // 页面底色
    public static final Color SIDEBAR = new Color(0x17, 0x32, 0x2B);   // 侧边栏深蓝
    public static final Color SIDEBAR_ACTIVE = new Color(0x28, 0x4B, 0x3E);
    public static final Color PRIMARY = new Color(0x1C, 0x6B, 0x50);
    public static final Color PRIMARY_DARK = new Color(0x17, 0x58, 0x42);
    public static final Color INCOME = new Color(0x1C, 0x8A, 0x60);    // 收入绿
    public static final Color EXPENSE = new Color(0xDC, 0x26, 0x26);   // 支出红
    public static final Color WARN = new Color(0xD9, 0x77, 0x06);
    public static final Color TEXT = new Color(0x20, 0x2B, 0x26);
    public static final Color TEXT_SUB = new Color(0x64, 0x74, 0x8B);
    public static final Color CARD = Color.WHITE;
    public static final Color LINE = new Color(0xE6, 0xE1, 0xD5);
    public static final Color FIELD = new Color(0xFC, 0xFB, 0xF7);

    // ================= 字体 =================
    public static final Font F_TITLE = new Font("Microsoft YaHei", Font.BOLD, 25);
    public static final Font F_H2 = new Font("Microsoft YaHei", Font.BOLD, 15);
    public static final Font F_BODY = new Font("Microsoft YaHei", Font.PLAIN, 14);
    public static final Font F_SMALL = new Font("Microsoft YaHei", Font.PLAIN, 12);
    public static final Font F_MONEY = new Font("Microsoft YaHei", Font.BOLD, 26);
    public static final Font F_NAV = new Font("Microsoft YaHei", Font.PLAIN, 14);

    private static final DecimalFormat MONEY_FMT = new DecimalFormat("#,##0.00");

    public static String money(BigDecimal v) {
        return v == null ? "0.00" : MONEY_FMT.format(v);
    }

    public static void initLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // 用默认外观兜底，不影响功能
        }
        UIManager.put("Label.font", F_BODY);
        UIManager.put("Button.font", F_BODY);
        UIManager.put("TextField.font", F_BODY);
        UIManager.put("ComboBox.font", F_BODY);
        UIManager.put("Table.font", F_BODY);
        UIManager.put("TableHeader.font", F_SMALL);
        UIManager.put("Panel.background", BG);
        UIManager.put("Table.background", CARD);
        UIManager.put("Table.selectionBackground", new Color(0xE4, 0xF0, 0xE9));
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("Table.gridColor", LINE);
        UIManager.put("TableHeader.background", new Color(0xF1, 0xEF, 0xE8));
        UIManager.put("Component.focusColor", PRIMARY);
    }

    // ================= 文本 =================
    public static JLabel title(String text) {
        JLabel l = new JLabel(text);
        l.setFont(F_TITLE);
        l.setForeground(TEXT);
        return l;
    }

    public static JLabel h2(String text) {
        JLabel l = new JLabel(text);
        l.setFont(F_H2);
        l.setForeground(TEXT);
        return l;
    }

    public static JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setFont(F_BODY);
        l.setForeground(TEXT);
        return l;
    }

    public static JLabel sub(String text) {
        JLabel l = new JLabel(text);
        l.setFont(F_SMALL);
        l.setForeground(TEXT_SUB);
        return l;
    }

    // ================= 卡片容器 =================
    /** 白底圆角卡片，带 1px 边框和轻微阴影。 */
    public static class Card extends JPanel {
        private final int arc;
        public Card() { this(14); }
        public Card(int arc) {
            this.arc = arc;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g2.setColor(new Color(0x0F, 0x17, 0x2A, 12));
            g2.fill(new RoundRectangle2D.Float(1, 2, w - 2, h - 2, arc, arc));
            g2.setColor(CARD);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 2, h - 2, arc, arc));
            g2.setColor(LINE);
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 3, h - 3, arc, arc));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 纯色圆角块，用于侧边栏选中态、标签等。 */
    public static class RoundedBox extends JPanel {
        private final Color bg;
        private final int arc;
        public RoundedBox(Color bg, int arc) {
            this.bg = bg; this.arc = arc; setOpaque(false);
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, arc, arc));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    // ================= 按钮 =================
    public enum BtnStyle { PRIMARY, GHOST, DANGER, SUCCESS }

    /** 扁平圆角按钮，带 hover 反馈，无原生边框。 */
    public static class Button extends JButton {
        private final BtnStyle style;
        private boolean hover = false;
        public Button(String text, BtnStyle style) {
            super(text);
            this.style = style;
            setFont(F_BODY);
            setForeground(Color.WHITE);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }
        private Color base() {
            switch (style) {
                case GHOST: return new Color(0xF1, 0xF5, 0xF9);
                case DANGER: return EXPENSE;
                case SUCCESS: return INCOME;
                default: return PRIMARY;
            }
        }
        private Color fg() {
            return style == BtnStyle.GHOST ? TEXT : Color.WHITE;
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color c = base();
            if (hover) c = c.brighter();
            if (!isEnabled()) c = new Color(0xCB, 0xD5, 0xE1);
            g2.setColor(c);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 8, 8));
            g2.dispose();
            setForeground(fg());
            super.paintComponent(g);
        }
    }

    // ================= 表单一行 =================
    public static JTextField field(String text) {
        JTextField f = new JTextField(text);
        f.setFont(F_BODY);
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE),
                BorderFactory.createEmptyBorder(7, 10, 7, 10)));
        f.setBackground(FIELD);
        return f;
    }

    public static JPasswordField password() {
        JPasswordField f = new JPasswordField();
        f.setFont(F_BODY);
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE),
                BorderFactory.createEmptyBorder(7, 10, 7, 10)));
        f.setBackground(FIELD);
        return f;
    }

    public static Border gap(int top, int left, int bottom, int right) {
        return BorderFactory.createEmptyBorder(top, left, bottom, right);
    }

    // ================= 弹窗 =================
    public static void info(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, "提示", JOptionPane.INFORMATION_MESSAGE);
    }
    public static void error(Component parent, String msg) {
        JOptionPane.showMessageDialog(parent, msg, "操作未成功", JOptionPane.ERROR_MESSAGE);
    }
    public static boolean confirm(Component parent, String msg) {
        return JOptionPane.showConfirmDialog(parent, msg, "请确认",
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }
}




