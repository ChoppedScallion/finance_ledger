package com.finance.ui.swing;

import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.BizException;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/** 用户管理（管理员）：查看、新增、改角色、删除、重置密码、检索。 */
public class UsersPanel extends JPanel implements MainFrame.Refreshable {
    private final MainFrame frame;
    private final Services s;
    private final User me;
    private final JTextField searchField = Theme.field("");
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"用户ID", "用户名", "角色", "创建时间"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable table;

    public UsersPanel(MainFrame frame, Services s, User me) {
        this.frame = frame; this.s = s; this.me = me;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        table = new JTable(model);
        buildUI();
        refresh();
    }

    private void buildUI() {
        JLabel title = Theme.title("用户管理");
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = Theme.sub("仅管理员可用：新增用户、调整角色、重置密码与检索");
        sub.setAlignmentX(LEFT_ALIGNMENT);
        add(title); add(Box.createVerticalStrut(4)); add(sub); add(Box.createVerticalStrut(18));

        Theme.Card toolbar = new Theme.Card();
        toolbar.setLayout(new FlowLayout(FlowLayout.LEFT, 8, 10));
        toolbar.setMaximumSize(new Dimension(2000, 76));
        toolbar.setAlignmentX(LEFT_ALIGNMENT);
        searchField.setPreferredSize(new Dimension(180, 34));
        toolbar.add(searchField);
        toolbar.add(btn("搜索", Theme.BtnStyle.PRIMARY, e -> doSearch()));
        toolbar.add(btn("新增用户", Theme.BtnStyle.SUCCESS, e -> doCreate()));
        toolbar.add(btn("改角色", Theme.BtnStyle.GHOST, e -> doChangeRole()));
        toolbar.add(btn("重置密码", Theme.BtnStyle.GHOST, e -> doReset()));
        toolbar.add(btn("删除用户", Theme.BtnStyle.DANGER, e -> doDelete()));
        toolbar.add(btn("全部", Theme.BtnStyle.GHOST, e -> refresh()));
        add(toolbar);
        add(Box.createVerticalStrut(16));

        Theme.Card tableCard = new Theme.Card();
        tableCard.setLayout(new BorderLayout(0, 12));
        tableCard.add(Theme.h2("用户列表"), BorderLayout.NORTH);
        table.setRowHeight(32);
        table.setShowGrid(false);
        table.setBackground(Color.WHITE);
        table.getTableHeader().setBackground(Theme.FIELD);
        table.getTableHeader().setForeground(Theme.TEXT_SUB);
        table.getTableHeader().setFont(Theme.F_SMALL);
        JScrollPane sp = new JScrollPane(table);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(Color.WHITE);
        tableCard.add(sp, BorderLayout.CENTER);
        tableCard.setMaximumSize(new Dimension(2000, 2000));
        tableCard.setAlignmentX(LEFT_ALIGNMENT);
        add(tableCard);
        add(Box.createVerticalStrut(12));
        JLabel hint = Theme.sub("提示：重置密码后，该用户密码变为 123456；管理员密码须本人修改。");
        hint.setAlignmentX(LEFT_ALIGNMENT);
        add(hint);
    }

    private JButton btn(String text, Theme.BtnStyle style, java.awt.event.ActionListener l) {
        Theme.Button b = new Theme.Button(text, style);
        b.setPreferredSize(new Dimension(90, 34));
        b.addActionListener(l);
        return b;
    }

    private String selectedId() {
        int row = table.getSelectedRow();
        if (row < 0) { Theme.error(this, "请先选中一个用户"); return null; }
        return (String) model.getValueAt(row, 0);
    }

    private void doSearch() {
        try {
            fill(s.userService.searchUsers(me, searchField.getText()));
        } catch (BizException e) { Theme.error(this, e.getMessage()); }
    }

    private void doCreate() {
        JTextField u = Theme.field("");
        JPasswordField p = Theme.password();
        JComboBox<Role> role = new JComboBox<>(Role.values());
        JPanel panel = new JPanel(new GridLayout(3, 2, 8, 10));
        panel.setBorder(Theme.gap(10, 10, 10, 10));
        panel.add(Theme.label("用户名")); panel.add(u);
        panel.add(Theme.label("密码（≥6位）")); panel.add(p);
        panel.add(Theme.label("角色")); panel.add(role);
        if (JOptionPane.showConfirmDialog(this, panel, "新增用户",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            s.userService.createUserByAdmin(me, u.getText(), new String(p.getPassword()),
                    (Role) role.getSelectedItem());
            Theme.info(this, "用户创建成功");
            refresh(); frame.refreshAll();
        } catch (BizException e) { Theme.error(this, e.getMessage()); }
    }

    private void doChangeRole() {
        String id = selectedId(); if (id == null) return;
        JComboBox<Role> role = new JComboBox<>(Role.values());
        if (JOptionPane.showConfirmDialog(this, role, "修改角色为",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        try {
            s.userService.changeRole(me, id, (Role) role.getSelectedItem());
            Theme.info(this, "角色已修改");
            refresh();
        } catch (BizException e) { Theme.error(this, e.getMessage()); }
    }

    private void doReset() {
        String id = selectedId(); if (id == null) return;
        if (!Theme.confirm(this, "确定重置用户 " + id + " 的密码为 123456 吗？")) return;
        try {
            s.userService.resetPassword(me, id);
            Theme.info(this, "密码已重置为 123456");
        } catch (BizException e) { Theme.error(this, e.getMessage()); }
    }

    private void doDelete() {
        String id = selectedId(); if (id == null) return;
        if (!Theme.confirm(this, "确定删除用户 " + id + " 吗？此操作不可撤销。")) return;
        try {
            s.userService.deleteUser(me, id);
            Theme.info(this, "用户已删除");
            refresh(); frame.refreshAll();
        } catch (BizException e) { Theme.error(this, e.getMessage()); }
    }

    private void fill(List<User> users) {
        model.setRowCount(0);
        for (User u : users) {
            model.addRow(new Object[]{u.getId(), u.getUsername(),
                    u.getRole().getLabel(), u.getCreatedAt().toString()});
        }
    }

    @Override public void refresh() { fill(s.userService.listUsers(me)); }
}

