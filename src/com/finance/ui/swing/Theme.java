package com.finance.ui.swing;

import com.finance.entity.*;
import com.finance.exception.BizException;
import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.*;
import java.util.Locale;
import java.util.function.Function;

/** 全应用共用的间距、输入控件、表格和窗口。所有尺寸为 Swing 逻辑像素。 */
public final class Theme {
    private Theme() {}
    static final String APP_NAME = "财务收支记账系统";
    static final Color CAPTION = new Color(0xE5EBFF);
    static final Color BG = new Color(0xF3F5FA), PAPER = Color.WHITE, INK = new Color(0x18213D),
            MUTED = new Color(0x61708A), LINE = new Color(0xE2E7F1), ACCENT = new Color(0x4B4DE5),
            SOFT = new Color(0xECEEFF), PLUS = new Color(0x00866F), MINUS = new Color(0xC44938),
            MINT = new Color(0xE2F7F1), ROSE = new Color(0xFFF0EB);
    static final BigDecimal LOW = BigDecimal.valueOf(500);
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu.M.d").withResolverStyle(ResolverStyle.STRICT);
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    static final DecimalFormat MONEY = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ROOT));

    public static void initLookAndFeel() {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
        catch (Exception ignored) {}
        for (String k : new String[]{"Label","Button","Table","ComboBox","TextField","PasswordField","OptionPane","TextArea","ToolTip"})
            UIManager.put(k+".font", font(14, false));
        UIManager.put("Panel.background", PAPER);
        UIManager.put("OptionPane.background", PAPER);
        UIManager.put("OptionPane.okButtonText", "确定");
        UIManager.put("OptionPane.cancelButtonText", "取消");
        UIManager.put("OptionPane.yesButtonText", "确认");
        UIManager.put("OptionPane.noButtonText", "取消");
    }
    static Font font(int size, boolean bold) {
        Font f = new Font("Microsoft YaHei UI", bold ? Font.BOLD : Font.PLAIN, size);
        return f.canDisplay('账') ? f : new Font("Dialog", f.getStyle(), size);
    }
    static String money(BigDecimal v) { return v == null ? "—" : MONEY.format(v); }
    static LocalDate date(JTextField f) {
        try { return LocalDate.parse(f.getText().trim().replace('-', '.').replace('/', '.'), DATE); }
        catch (DateTimeParseException e) {
            f.requestFocusInWindow();
            throw new BizException("日期无效，请按年、月、日填写，例如 2026.12.17");
        }
    }
    static BigDecimal number(JTextField f) {
        String v = f.getText().trim();
        if (!v.matches("[0-9]{1,11}([.][0-9]{1,2})?"))
            throw new BizException("请输入金额，整数最多 11 位，小数最多 2 位");
        return new BigDecimal(v);
    }
    static Graphics2D pen(Graphics g) {
        Graphics2D p = (Graphics2D)g.create();
        p.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        p.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return p;
    }
    static JPanel panel(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }
    static <T extends JComponent> T pad(T c,int y,int x) {
        c.setBorder(BorderFactory.createEmptyBorder(y,x,y,x));
        return c;
    }
    static JPanel row(Component... cells) {
        JPanel p = panel(new GridLayout(1,0,12,0));
        for (Component c:cells) p.add(c);
        return p;
    }
    static JPanel across(Component left, Component right) {
        JPanel p = panel(new BorderLayout(10,0));
        p.add(left,BorderLayout.CENTER);
        p.add(right,BorderLayout.EAST);
        return p;
    }
    static JPanel inline(Component... items) {
        JPanel p = panel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        for (Component item:items) {
            p.add(item,c);
            c.insets = new Insets(0,8,0,0);
        }
        c.weightx=1;
        c.insets=new Insets(0,0,0,0);
        p.add(Box.createHorizontalGlue(),c);
        return p;
    }
    static JPanel stack(int gap, Component... items) {
        JPanel p = panel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        for (Component item:items) {
            p.add(item,c);
            c.gridy++;
            c.insets = new Insets(gap,0,0,0);
        }
        return p;
    }
    static JPanel block(String label, JComponent input) {
        JPanel p = panel(new BorderLayout(0,5));
        JLabel l = sub(label);
        l.setLabelFor(input);
        p.add(l,BorderLayout.NORTH);
        p.add(input);
        return p;
    }
    static JPanel surface() {
        JPanel p = new JPanel(new BorderLayout(0,14)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a=pen(g);
                a.setColor(PAPER);
                a.fillRoundRect(0,0,getWidth()-1,getHeight()-1,26,26);
                a.setColor(LINE);
                a.drawRoundRect(0,0,getWidth()-1,getHeight()-1,26,26);
                a.dispose();
            }
        };
        p.setOpaque(false);
        return pad(p,17,20);
    }
    static JLabel label(String s,int size,Color color,boolean bold) {
        JLabel l = new JLabel();
        l.putClientProperty("html.disable", true);
        l.setText(s);
        l.setFont(font(size,bold));
        l.setForeground(color);
        return l;
    }
    static JLabel sub(String s) { return label(s,13,MUTED,false); }
    static JLabel heading(String s) { return label(s,16,INK,true); }
    static JLabel title(String s) { return label(s,24,INK,true); }
    static JLabel figure(Color c) {
        return new JLabel() {
            { setForeground(c); }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a=pen(g);
                int size=26;
                String s=getText()==null?"":getText();
                do { a.setFont(new Font("Segoe UI",Font.BOLD,size--)); }
                while(size>10 && a.getFontMetrics().stringWidth(s)>getWidth());
                a.drawString(s,0,(getHeight()+a.getFontMetrics().getAscent()-a.getFontMetrics().getDescent())/2);
                a.dispose();
            }
            @Override public Dimension getPreferredSize(){ return new Dimension(110,37); }
        };
    }
    static JPanel metric(String name,JLabel value) {
        JPanel p=surface();
        p.add(stack(4,sub(name),value));
        return p;
    }
    static JButton button(String text, Color color, Runnable action) {
        JButton b=new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a=pen(g);
                Color bg = color==null ? PAPER : color;
                if(!isEnabled()) bg=LINE;
                else if(getModel().isPressed()) bg=color==null?LINE:bg.darker();
                else if(getModel().isRollover()) bg=color==null?SOFT:bg.darker();
                a.setColor(bg);
                a.fillRoundRect(0,0,getWidth()-1,getHeight()-1,16,16);
                if(color==null || hasFocus()){
                    a.setColor(hasFocus()?ACCENT:LINE);
                    a.drawRoundRect(0,0,getWidth()-1,getHeight()-1,16,16);
                }
                a.dispose();
                super.paintComponent(g);
            }
        };
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setRolloverEnabled(true);
        b.setForeground(color==null?INK:PAPER);
        b.setFont(font(13,true));
        pad(b,8,15);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e->attempt(b,action));
        return b;
    }
    static void attempt(Component parent,Runnable action) {
        try { action.run(); }
        catch (BizException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(parent,ex.getMessage(),"请检查输入",JOptionPane.WARNING_MESSAGE);
        }
    }
    static void info(Component p,String message) {
        JOptionPane.showMessageDialog(p,message,APP_NAME,JOptionPane.INFORMATION_MESSAGE);
    }
    static boolean confirm(Component p,String message) {
        return JOptionPane.showConfirmDialog(p,message,"确认操作",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION;
    }
    static void dialog(Component parent,String title,JComponent body,String ok,Runnable action) {
        JDialog d = new JDialog(SwingUtilities.getWindowAncestor(parent),title,Dialog.ModalityType.APPLICATION_MODAL);
        JPanel content=pad(new JPanel(new BorderLayout(0,20)),24,26);
        content.add(heading(title),BorderLayout.NORTH);
        content.add(body);
        JButton submit=button(ok,ACCENT,()->{ action.run(); d.dispose(); });
        content.add(across(new JLabel(),inline(button("取消",null,d::dispose),submit)),BorderLayout.SOUTH);
        d.setContentPane(content);
        d.getRootPane().setDefaultButton(submit);
        d.getRootPane().registerKeyboardAction(e->d.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        d.pack();
        d.setSize(Math.max(410,d.getWidth()),d.getHeight());
        d.setLocationRelativeTo(parent);
        d.setVisible(true);
    }
    private static <T extends JComponent> T input(T x) {
        x.setFont(font(14,false));
        x.setForeground(INK);
        x.setBackground(PAPER);
        x.setPreferredSize(new Dimension(120,36));
        x.setMinimumSize(new Dimension(42,36));
        x.setBorder(new AbstractBorder(){
            @Override public Insets getBorderInsets(Component c, Insets i) { i.set(3,10,3,10); return i; }
            @Override public void paintBorder(Component c,Graphics g,int x,int y,int w,int h) {
                Graphics2D a=pen(g);
                a.setColor(c.hasFocus()?ACCENT:new Color(0xD4DCEA));
                a.drawRoundRect(x,y,w-1,h-1,13,13);
                a.dispose();
            }
        });
        x.addFocusListener(new FocusAdapter(){
            public void focusGained(FocusEvent e){ x.repaint(); }
            public void focusLost(FocusEvent e){ x.repaint(); }
        });
        return x;
    }
    static JTextField field(String value) { return input(new JTextField(value)); }
    static JPasswordField password() { return input(new JPasswordField()); }
    static <T> JComboBox<T> combo(Function<T,String> name) {
        JComboBox<T> box = new JComboBox<>();
        box.setUI(new BasicComboBoxUI(){
            protected JButton createArrowButton(){
                JButton b=new JButton(){
                    protected void paintComponent(Graphics g) {
                        Graphics2D a=pen(g);
                        int x=getWidth()/2,y=getHeight()/2;
                        a.setStroke(new BasicStroke(1.6f));
                        a.setColor(MUTED);
                        a.drawPolyline(new int[]{x-4,x,x+4},new int[]{y-2,y+2,y-2},3);
                        a.dispose();
                    }
                };
                b.setBorder(null);
                return b;
            }
        });
        box.setRenderer((list,value,i,selected,focus)->{
            JLabel l=label(value==null?"":name.apply(value),14,selected&&i>=0?ACCENT:INK,false);
            l.setOpaque(true);
            l.setBackground(selected&&i>=0?SOFT:PAPER);
            return i<0?l:pad(l,7,10);
        });
        return input(box);
    }
    static JComboBox<String> choices(String... values) {
        JComboBox<String> box=combo(x->x);
        for(String v:values) box.addItem(v);
        return box;
    }
}
