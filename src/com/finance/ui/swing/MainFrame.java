package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import com.finance.entity.*;
import static com.finance.ui.swing.Theme.*;
import com.finance.context.UserContext;
import java.util.LinkedHashMap;
import java.util.Map;

/** 各页面独立计算高度，短页填充视口，长页只允许纵向滚动。 */
public final class MainFrame extends JFrame {
    private static final String SETTINGS = "个人设置";
    private final Services services;
    private final JPanel nav=panel(new GridBagLayout());
    private final Map<String,Page> pages=new LinkedHashMap<>();
    private final ButtonGroup tabs=new ButtonGroup();
    private final JScrollPane scroll=new JScrollPane();
    private final BillsPanel bills;
    private Page current;

    public MainFrame(Services s,User me) {
        super(APP_NAME);
        setIconImages(Artwork.windowIcons());
        WindowCaption.install(this);
        services=s;
        UserContext.login(me);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        JPanel root=new JPanel(new BorderLayout());
        root.setBackground(BG);
        JPanel bar=pad(new JPanel(new BorderLayout(20,0)),0,24);
        bar.setPreferredSize(new Dimension(0,64));
        JLabel brand=label(APP_NAME,17,INK,true);
        brand.setIcon(Artwork.logo(34));
        brand.setIconTextGap(9);
        bar.add(brand,BorderLayout.WEST);
        nav.setLayout(new GridLayout(1,0,3,0));
        bar.add(across(nav,new JLabel()),BorderLayout.CENTER);
        JToggleButton avatar=avatar(me);
        bar.add(inline(avatar,button("退出",null,this::logout)),BorderLayout.EAST);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BG);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        root.add(bar,BorderLayout.NORTH);
        root.add(scroll);
        setContentPane(root);
        bills=new BillsPanel(s,me);
        page("概览",new DashboardPanel(this,s,me));
        page("收支记账",bills);
        page("公司账户",new AccountsPanel(s,me));
        if(me.getRole()==Role.ADMIN) {
            page("收支报表",new ReportsPanel(s,me));
            page("成员管理",new UsersPanel(s,me));
        }
        bindPage(SETTINGS,new SettingsPanel(s,me),avatar);
        setSize(1260,830);
        setMinimumSize(new Dimension(900,580));
        setLocationRelativeTo(null);
        setExtendedState(MAXIMIZED_BOTH);
        showPage("概览");
    }
    private JToggleButton avatar(User user) {
        String name = user.getUsername().strip();
        int first = name.isEmpty() ? '?' : Character.toUpperCase(name.codePointAt(0));
        JToggleButton avatar = new JToggleButton(new String(Character.toChars(first))) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a = pen(g);
                int size = Math.min(getWidth(), getHeight());
                if (isSelected() || hasFocus()) {
                    a.setColor(ACCENT);
                    a.setStroke(new BasicStroke(1.5f));
                    a.drawOval(1, 1, size - 3, size - 3);
                }
                a.setColor(getModel().isRollover() || getModel().isPressed() ? ACCENT.darker() : ACCENT);
                a.fillOval(4, 4, size - 9, size - 9);
                a.dispose();
                super.paintComponent(g);
            }
        };
        avatar.setPreferredSize(new Dimension(44,44));
        avatar.setBorder(BorderFactory.createEmptyBorder());
        avatar.setContentAreaFilled(false);
        avatar.setOpaque(false);
        avatar.setFocusPainted(false);
        avatar.setRolloverEnabled(true);
        avatar.setForeground(PAPER);
        avatar.setFont(font(16,true));
        avatar.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        avatar.setToolTipText(SETTINGS+" · "+name+" · "+user.getRole().getLabel());
        avatar.getAccessibleContext().setAccessibleName(SETTINGS+" "+name);
        return avatar;
    }

    private void page(String name,Page page) {
        JToggleButton b=new JToggleButton(name){
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a=pen(g);
                if(isSelected() || getModel().isRollover() || hasFocus()){
                    a.setColor(isSelected()?SOFT:BG);
                    a.fillRoundRect(0,12,getWidth(),getHeight()-24,16,16);
                }
                a.dispose();
                super.paintComponent(g);
            }
        };
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setFont(font(14,true));
        b.setForeground(MUTED);
        pad(b,0,5);
        b.addItemListener(e->b.setForeground(b.isSelected()?ACCENT:MUTED));
        nav.add(b);
        bindPage(name,page,b);
    }
    private void bindPage(String name,Page page,JToggleButton b) {
        b.addActionListener(e->showPage(name));
        tabs.add(b);
        page.tab=b;
        pages.put(name,page);
    }
    void showPage(String name) {
        Page page=pages.get(name);
        if(page==null) return;
        current=page;
        page.tab.setSelected(true);
        scroll.setViewportView(page);
        page.refresh();
        scroll.getViewport().setViewPosition(new Point());
        scroll.revalidate();
    }
    void entry(Direction direction){
        showPage("收支记账");
        SwingUtilities.invokeLater(()->{if(current==bills) bills.start(direction);});
    }
    private void logout(){
        if(!confirm(this,"退出当前账号？")) return;
        UserContext.logout();
        new LoginFrame(services).setVisible(true);
        dispose();
    }
    abstract static class Page extends JPanel implements Scrollable {
        private JToggleButton tab;
        Page() {
            super(new BorderLayout(0,16));
            setOpaque(false);
            pad(this,22,28);
        }
        @Override public Insets getInsets() {
            int x=Math.max(24,(getWidth()-1376)/2);
            return new Insets(22,x,22,x);
        }
        abstract void refresh();
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return getParent()!=null && getParent().getHeight()>=getPreferredSize().height;}
        public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 26;}
        public int getScrollableBlockIncrement(Rectangle r,int o,int d){return Math.max(26,r.height-26);}
    }
}
