package com.finance.ui.swing;

import com.finance.entity.User;
import com.finance.exception.BizException;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;

/** 登录窗口：首启管理员向导 / 登录 / 注册，成功后回调 MainFrame。 */
public class LoginFrame extends JFrame {
    private final Services services;
    private final JTextField username = Theme.field("");
    private final JPasswordField password = Theme.password();
    private final JButton loginBtn = new Theme.Button("登 录", Theme.BtnStyle.PRIMARY);
    private final JButton registerBtn = new Theme.Button("注 册", Theme.BtnStyle.GHOST);

    public LoginFrame(Services services) {
        this.services = services;
        setTitle("财务收支记账系统 · 登录");
        setSize(900, 540);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setResizable(false);
        setContentPane(buildUI());
        getRootPane().setDefaultButton(loginBtn);
        loginBtn.addActionListener(this::doLogin);
        registerBtn.addActionListener(e -> doRegister());
        // 空库首次启动：先设置管理员
        if (!services.userService.hasAdmin()) {
            SwingUtilities.invokeLater(this::setupFirstAdmin);
        }
    }

    private JPanel buildUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.BG);

        // 左侧品牌区
        JPanel left = new JPanel();
        left.setBackground(Theme.SIDEBAR);
        left.setPreferredSize(new Dimension(390, 540));
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setBorder(Theme.gap(70, 42, 40, 42));

        JLabel logo = new JLabel("F");
        logo.setFont(new Font("Microsoft YaHei", Font.BOLD, 40));
        logo.setForeground(Color.WHITE);
        logo.setOpaque(true);
        logo.setBackground(Theme.PRIMARY);
        logo.setHorizontalAlignment(SwingConstants.CENTER);
        logo.setPreferredSize(new Dimension(56, 56));
        logo.setMaximumSize(new Dimension(56, 56));
        logo.setAlignmentX(LEFT_ALIGNMENT);

        JLabel name = new JLabel("财务收支记账系统");
        name.setFont(new Font("Microsoft YaHei", Font.BOLD, 24));
        name.setForeground(Color.WHITE);
        name.setAlignmentX(LEFT_ALIGNMENT);
        JLabel ver = new JLabel("Finance Ledger  ·  v4 图形版");
        ver.setFont(Theme.F_SMALL);
        ver.setForeground(new Color(0x94, 0xA3, 0xB8));
        ver.setAlignmentX(LEFT_ALIGNMENT);

        String points = "<html><div style='color:#CBD5E1;font-size:13px;line-height:2.0;'>"
                + "● 公司账户统一收支，账目清晰可追溯<br>"
                + "● 单据驱动记账，余额自动冲销<br>"
                + "● 收支报表与余额预警，一目了然<br>"
                + "● 角色权限分离，操作日志留痕</div></html>";
        JLabel features = new JLabel(points);
        features.setAlignmentX(LEFT_ALIGNMENT);
        features.setBorder(Theme.gap(36, 0, 0, 0));

        left.add(logo);
        left.add(Box.createVerticalStrut(18));
        left.add(name);
        left.add(Box.createVerticalStrut(6));
        left.add(ver);
        left.add(features);
        left.add(Box.createGlue());
        JLabel copyright = new JLabel("© 2026  Finance Ledger");
        copyright.setFont(Theme.F_SMALL);
        copyright.setForeground(new Color(0x64, 0x74, 0x8B));
        copyright.setAlignmentX(LEFT_ALIGNMENT);
        left.add(copyright);

        // 右侧表单区
        JPanel right = new JPanel(new GridBagLayout());
        right.setBackground(Theme.BG);
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setPreferredSize(new Dimension(340, 320));
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JLabel hi = Theme.title("欢迎回来");
        hi.setAlignmentX(LEFT_ALIGNMENT);
        JLabel tip = Theme.sub("请输入账号和密码，继续管理公司账目");
        tip.setAlignmentX(LEFT_ALIGNMENT);

        JLabel uLabel = Theme.label("用户名");
        uLabel.setAlignmentX(LEFT_ALIGNMENT);
        username.setMaximumSize(new Dimension(340, 38));
        username.setAlignmentX(LEFT_ALIGNMENT);
        JLabel pLabel = Theme.label("密码");
        pLabel.setAlignmentX(LEFT_ALIGNMENT);
        password.setMaximumSize(new Dimension(340, 38));
        password.setAlignmentX(LEFT_ALIGNMENT);

        JPanel btns = new JPanel(new GridLayout(1, 2, 10, 0));
        btns.setOpaque(false);
        btns.setAlignmentX(LEFT_ALIGNMENT);
        btns.setMaximumSize(new Dimension(340, 40));
        loginBtn.setPreferredSize(new Dimension(150, 40));
        registerBtn.setPreferredSize(new Dimension(150, 40));
        btns.add(loginBtn); btns.add(registerBtn);

        form.add(hi);
        form.add(Box.createVerticalStrut(6));
        form.add(tip);
        form.add(Box.createVerticalStrut(28));
        form.add(uLabel);
        form.add(Box.createVerticalStrut(8));
        form.add(username);
        form.add(Box.createVerticalStrut(18));
        form.add(pLabel);
        form.add(Box.createVerticalStrut(8));
        form.add(password);
        form.add(Box.createVerticalStrut(26));
        form.add(btns);
        right.add(form);

        root.add(left, BorderLayout.WEST);
        root.add(right, BorderLayout.CENTER);
        return root;
    }

    private void doLogin(ActionEvent e) {
        try {
            User user = services.userService.login(username.getText(),
                    new String(password.getPassword()));
            password.setText("");
            if (services.userService.isUsingDefaultPassword(user)) {
                Theme.info(this, "检测到您仍在使用初始密码，请先修改密码。");
                if (!changeDefaultPassword(user)) return;
            }
            new MainFrame(services, user).setVisible(true);
            dispose();
        } catch (BizException ex) {
            Theme.error(this, ex.getMessage());
        }
    }

    /** 强制改初始密码；返回 true 表示改密成功可继续。 */
    private boolean changeDefaultPassword(User user) {
        JPasswordField oldP = Theme.password();
        JPasswordField newP = Theme.password();
        JPasswordField confirmP = Theme.password();
        JPanel p = new JPanel(new GridLayout(3, 2, 8, 10));
        p.setBorder(Theme.gap(10, 10, 10, 10));
        p.add(Theme.label("当前密码")); p.add(oldP);
        p.add(Theme.label("新密码（≥6位）")); p.add(newP);
        p.add(Theme.label("确认新密码")); p.add(confirmP);
        while (true) {
            int r = JOptionPane.showConfirmDialog(this, p, "修改初始密码",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return false;
            String a = new String(newP.getPassword());
            String b = new String(confirmP.getPassword());
            if (!a.equals(b)) { Theme.error(this, "两次输入的新密码不一致"); continue; }
            try {
                services.userService.changePassword(user,
                        new String(oldP.getPassword()), a);
                Theme.info(this, "密码修改成功");
                return true;
            } catch (BizException ex) {
                Theme.error(this, ex.getMessage());
            }
        }
    }

    private void doRegister() {
        JTextField u = Theme.field("");
        JPasswordField p = Theme.password();
        JPasswordField p2 = Theme.password();
        JPanel panel = new JPanel(new GridLayout(3, 2, 8, 10));
        panel.setBorder(Theme.gap(10, 10, 10, 10));
        panel.add(Theme.label("用户名")); panel.add(u);
        panel.add(Theme.label("密码（≥6位）")); panel.add(p);
        panel.add(Theme.label("确认密码")); panel.add(p2);
        int r = JOptionPane.showConfirmDialog(this, panel, "注册普通用户",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;
        String pw = new String(p.getPassword());
        if (!pw.equals(new String(p2.getPassword()))) {
            Theme.error(this, "两次密码不一致"); return;
        }
        try {
            services.userService.register(u.getText(), pw);
            Theme.info(this, "注册成功，角色为普通用户，请登录");
        } catch (BizException ex) {
            Theme.error(this, ex.getMessage());
        }
    }

    private void setupFirstAdmin() {
        Theme.info(this, "首次启动：系统将引导您创建管理员账号。");
        JTextField u = Theme.field("");
        JPasswordField p = Theme.password();
        JPasswordField p2 = Theme.password();
        JPanel panel = new JPanel(new GridLayout(3, 2, 8, 10));
        panel.setBorder(Theme.gap(10, 10, 10, 10));
        panel.add(Theme.label("管理员用户名")); panel.add(u);
        panel.add(Theme.label("密码（≥6位）")); panel.add(p);
        panel.add(Theme.label("确认密码")); panel.add(p2);
        while (true) {
            int r = JOptionPane.showConfirmDialog(this, panel, "首次启动 · 设置管理员",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) {
                int c = JOptionPane.showConfirmDialog(this, "未设置管理员，系统将退出。确定退出？",
                        "提示", JOptionPane.YES_NO_OPTION);
                if (c == JOptionPane.YES_OPTION) { dispose(); System.exit(0); }
                continue;
            }
            String pw = new String(p.getPassword());
            if (!pw.equals(new String(p2.getPassword()))) {
                Theme.error(this, "两次密码不一致"); continue;
            }
            try {
                User admin = services.userService.createFirstAdmin(u.getText(), pw);
                Theme.info(this, "管理员 " + admin.getUsername() + " 创建成功，请登录。");
                return;
            } catch (BizException ex) {
                Theme.error(this, ex.getMessage() + "，请重新设置");
            }
        }
    }
}
