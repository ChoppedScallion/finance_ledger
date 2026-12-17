package com.finance.ui.swing;

import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.BizException;
import com.finance.util.CsvExporter;

import javax.swing.*;
import java.awt.*;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;

/** 个人设置：修改密码、管理员导出 CSV、系统信息。 */
public class SettingsPanel extends JPanel implements MainFrame.Refreshable {
    private final MainFrame frame;
    private final Services s;
    private final User me;

    public SettingsPanel(MainFrame frame, Services s, User me) {
        this.frame = frame; this.s = s; this.me = me;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        buildUI();
    }

    private void buildUI() {
        JLabel title = Theme.title("个人设置");
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = Theme.sub("账户安全与数据导出");
        sub.setAlignmentX(LEFT_ALIGNMENT);
        add(title); add(Box.createVerticalStrut(4)); add(sub); add(Box.createVerticalStrut(20));

        JPanel row = new JPanel(new GridLayout(1, 2, 14, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(2000, 260));
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.add(passwordCard());
        row.add(dataCard());
        add(row);
        add(Box.createVerticalStrut(16));

        Theme.Card info = new Theme.Card();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.add(Theme.h2("系统信息"));
        info.add(Box.createVerticalStrut(10));
        info.add(Theme.label("系统名称：财务收支记账系统 v4（图形版）"));
        info.add(Theme.label("当前用户：" + me.getUsername() + "（" + me.getRole().getLabel() + "）"));
        info.add(Theme.label("用户编号：" + me.getId()));
        info.add(Theme.label("运行环境：JDK " + System.getProperty("java.version")));
        info.add(Theme.label("存储方式：本地文本文件（data/ 目录）"));
        info.setMaximumSize(new Dimension(2000, 240));
        info.setAlignmentX(LEFT_ALIGNMENT);
        add(info);
    }

    private Theme.Card passwordCard() {
        Theme.Card card = new Theme.Card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.add(Theme.h2("修改密码"));
        card.add(Box.createVerticalStrut(14));
        card.add(Theme.sub("为保障安全，密码长度不少于 6 位，且不能是初始密码"));
        card.add(Box.createVerticalStrut(18));
        Theme.Button btn = new Theme.Button("修改我的密码", Theme.BtnStyle.PRIMARY);
        btn.setAlignmentX(LEFT_ALIGNMENT);
        btn.setPreferredSize(new Dimension(150, 38));
        btn.setMaximumSize(new Dimension(150, 38));
        btn.addActionListener(e -> doChangePassword());
        card.add(btn);
        card.add(Box.createGlue());
        return card;
    }

    private Theme.Card dataCard() {
        Theme.Card card = new Theme.Card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.add(Theme.h2("数据导出"));
        card.add(Box.createVerticalStrut(14));
        card.add(Theme.sub("导出全部单据为 CSV 文件（UTF-8 BOM，Excel 可直接打开）"));
        card.add(Box.createVerticalStrut(18));
        Theme.Button btn = new Theme.Button("导出 CSV", Theme.BtnStyle.SUCCESS);
        btn.setAlignmentX(LEFT_ALIGNMENT);
        btn.setPreferredSize(new Dimension(150, 38));
        btn.setMaximumSize(new Dimension(150, 38));
        btn.setEnabled(me.getRole() == Role.ADMIN);
        btn.addActionListener(e -> doExport());
        card.add(btn);
        if (me.getRole() != Role.ADMIN) {
            card.add(Box.createVerticalStrut(8));
            card.add(Theme.sub("仅管理员可导出"));
        }
        card.add(Box.createGlue());
        return card;
    }

    private void doChangePassword() {
        JPasswordField oldP = Theme.password();
        JPasswordField newP = Theme.password();
        JPasswordField confirmP = Theme.password();
        JPanel p = new JPanel(new GridLayout(3, 2, 8, 10));
        p.setBorder(Theme.gap(10, 10, 10, 10));
        p.add(Theme.label("当前密码")); p.add(oldP);
        p.add(Theme.label("新密码（≥6位）")); p.add(newP);
        p.add(Theme.label("确认新密码")); p.add(confirmP);
        if (JOptionPane.showConfirmDialog(this, p, "修改密码",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        String a = new String(newP.getPassword());
        if (!a.equals(new String(confirmP.getPassword()))) {
            Theme.error(this, "两次输入的新密码不一致"); return;
        }
        try {
            s.userService.changePassword(me, new String(oldP.getPassword()), a);
            Theme.info(this, "密码修改成功");
        } catch (BizException e) { Theme.error(this, e.getMessage()); }
    }

    private void doExport() {
        try {
            Path file = Paths.get("export", "bills-" + LocalDate.now() + ".csv");
            CsvExporter.export(file, s.billService.query(me, LocalDate.MIN, LocalDate.MAX, null));
            Theme.info(this, "导出成功：\n" + file.toAbsolutePath());
        } catch (BizException e) {
            Theme.error(this, e.getMessage());
        } catch (Exception e) {
            Theme.error(this, "导出失败：" + e.getMessage());
        }
    }

    @Override public void refresh() {}
}
