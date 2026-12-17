package com.finance.ui.swing;

import com.finance.entity.Role;
import com.finance.entity.User;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** 主窗口：左侧导航 + 顶部状态栏 + 卡片内容区。 */
public class MainFrame extends JFrame {
    private final Services services;
    private final User me;
    private final JPanel content = new ContentCards();
    private final List<JButton> navButtons = new ArrayList<>();
    private final JPanel navPanel = new JPanel();
    private final JLabel topTitle = Theme.title("概览");
    private final JLabel userLabel = Theme.label("");
    private DashboardPanel dashboard;

    public MainFrame(Services services, User me) {
        this.services = services;
        this.me = me;
        setTitle("财务收支记账系统 · " + me.getUsername());
        setSize(1280, 800);
        setMinimumSize(new Dimension(900, 600));
        setResizable(true);
        setLocationRelativeTo(null);
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildUI());
        addNav("概览", "overview", "01");
        addNav("收支记账", "bills", "02");
        addNav("账户管理", "accounts", "03");
        addNav("收支报表", "reports", "04");
        if (me.getRole() == Role.ADMIN) {
            addNav("用户管理", "users", "05");
        }
        addNav("个人设置", "settings", "06");

        userLabel.setText(me.getUsername() + " · " + me.getRole().getLabel());
        switchTo("overview");
    }

    private JPanel buildUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.BG);

        // 侧边栏
        navPanel.setBackground(Theme.SIDEBAR);
        navPanel.setPreferredSize(new Dimension(248, 800));
        navPanel.setLayout(new BoxLayout(navPanel, BoxLayout.Y_AXIS));
        navPanel.setBorder(Theme.gap(28, 12, 24, 12));

        JPanel brand = new JPanel();
        brand.setOpaque(false);
        brand.setLayout(new BoxLayout(brand, BoxLayout.X_AXIS));
        brand.setAlignmentX(LEFT_ALIGNMENT);
        JLabel logo = new JLabel("F");
        logo.setFont(new Font("Microsoft YaHei", Font.BOLD, 18));
        logo.setForeground(Color.WHITE);
        logo.setOpaque(true);
        logo.setBackground(new Color(0xD3, 0x9A, 0x54));
        logo.setHorizontalAlignment(SwingConstants.CENTER);
        logo.setPreferredSize(new Dimension(34, 34));
        JLabel brandText = new JLabel("  财务记账系统");
        brandText.setFont(new Font("Microsoft YaHei", Font.BOLD, 15));
        brandText.setForeground(Color.WHITE);
        brand.add(logo); brand.add(brandText);
        navPanel.add(brand);
        navPanel.add(Box.createVerticalStrut(30));
        JLabel navTitle = new JLabel("功能导航");
        navTitle.setFont(Theme.F_SMALL);
        navTitle.setForeground(new Color(0x64, 0x74, 0x8B));
        navTitle.setAlignmentX(LEFT_ALIGNMENT);
        navPanel.add(navTitle);
        navPanel.add(Box.createVerticalStrut(10));

        // 顶部栏
        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(Theme.CARD);
        top.setPreferredSize(new Dimension(0, 68));
        top.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.LINE));
        JPanel titleWrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 28, 18));
        titleWrap.setOpaque(false);
        titleWrap.add(topTitle);
        JPanel rightWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 20, 22));
        rightWrap.setOpaque(false);
        rightWrap.add(userLabel);
        JButton logout = new Theme.Button("退出登录", Theme.BtnStyle.GHOST);
        logout.setPreferredSize(new Dimension(88, 32));
        logout.addActionListener(e -> doLogout());
        rightWrap.add(logout);
        top.add(titleWrap, BorderLayout.WEST);
        top.add(rightWrap, BorderLayout.EAST);

        // 内容区
        content.setBackground(Theme.BG);
        content.setBorder(Theme.gap(28, 32, 28, 32));

        dashboard = new DashboardPanel(this, services, me);
        content.add(dashboard, "overview");
        content.add(new BillsPanel(this, services, me), "bills");
        content.add(new AccountsPanel(this, services, me), "accounts");
        content.add(new ReportsPanel(this, services, me), "reports");
        if (me.getRole() == Role.ADMIN) {
            content.add(new UsersPanel(this, services, me), "users");
        }
        content.add(new SettingsPanel(this, services, me), "settings");

        root.add(navPanel, BorderLayout.WEST);
        root.add(top, BorderLayout.NORTH);
        JScrollPane contentScroll = new JScrollPane(content);
        contentScroll.setBorder(BorderFactory.createEmptyBorder());
        contentScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        contentScroll.getViewport().setBackground(Theme.BG);
        contentScroll.getVerticalScrollBar().setUnitIncrement(18);
        root.add(contentScroll, BorderLayout.CENTER);
        return root;
    }

    private void addNav(String text, String key, String icon) {
        JButton b = new JButton("  " + icon + "     " + text);
        b.setFont(Theme.F_NAV);
        b.setForeground(new Color(0xCB, 0xD5, 0xE1));
        b.setBackground(Theme.SIDEBAR);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setMaximumSize(new Dimension(208, 48));
        b.setPreferredSize(new Dimension(208, 48));
        b.setAlignmentX(LEFT_ALIGNMENT);
        b.setBorder(Theme.gap(0, 14, 0, 10));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> switchTo(key));
        navButtons.add(b);
        navPanel.add(b);
        navPanel.add(Box.createVerticalStrut(4));
    }

    /** 切换面板并同步导航高亮与标题。 */
    public void switchTo(String key) {
        CardLayout cl = (CardLayout) content.getLayout();
        cl.show(content, key);
        int idx = 0;
        String[] keys = me.getRole() == Role.ADMIN
                ? new String[]{"overview", "bills", "accounts", "reports", "users", "settings"}
                : new String[]{"overview", "bills", "accounts", "reports", "settings"};
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(key)) idx = i;
        for (int i = 0; i < navButtons.size(); i++) {
            JButton b = navButtons.get(i);
            if (i == idx) {
                b.setBackground(Theme.SIDEBAR_ACTIVE);
                b.setForeground(Color.WHITE);
            } else {
                b.setBackground(Theme.SIDEBAR);
                b.setForeground(new Color(0xCB, 0xD5, 0xE1));
            }
        }
        String[] titles = {"总览", "收支记账", "账户管理", "收支报表",
                me.getRole() == Role.ADMIN ? "用户管理" : "收支报表", "个人设置"};
        topTitle.setText(key.equals("settings") ? "个人设置"
                : key.equals("overview") ? "总览"
                : key.equals("bills") ? "收支记账"
                : key.equals("accounts") ? "账户管理"
                : key.equals("reports") ? "收支报表" : "用户管理");
        refreshAll();
    }

    /** 通知各面板刷新数据（操作后调用）。 */
    public void refreshAll() {
        for (Component c : content.getComponents()) {
            if (c instanceof Refreshable) ((Refreshable) c).refresh();
        }
    }

    private void doLogout() {
        if (Theme.confirm(this, "确定退出登录吗？")) {
            new LoginFrame(services).setVisible(true);
            dispose();
        }
    }

    private static class ContentCards extends JPanel implements Scrollable {
        ContentCards() { super(new CardLayout()); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) { return 24; }
        @Override public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) { return Math.max(visibleRect.height - 24, 24); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    /** 面板刷新接口。 */
    public interface Refreshable {
        void refresh();
    }
}











