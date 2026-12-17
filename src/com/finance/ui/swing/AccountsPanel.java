package com.finance.ui.swing;

import com.finance.entity.Account;
import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.BizException;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.util.List;

/** 账户管理：公司银行卡余额列表 + 管理员新增账户。 */
public class AccountsPanel extends JPanel implements MainFrame.Refreshable {
    private final MainFrame frame;
    private final Services s;
    private final User me;
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"账户编号", "账户名称", "期初余额", "当前余额", "状态"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JLabel totalLabel = new JLabel("¥ 0.00");
    private final JLabel accountCountLabel = new JLabel("0 张");

    public AccountsPanel(MainFrame frame, Services s, User me) {
        this.frame = frame; this.s = s; this.me = me;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        buildUI();
        refresh();
    }

    private void buildUI() {
        JLabel title = Theme.title("账户管理");
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = Theme.sub("所有账户均为公司账户，录入收支时直接选择对应银行卡");
        sub.setAlignmentX(LEFT_ALIGNMENT);
        add(title); add(Box.createVerticalStrut(4)); add(sub); add(Box.createVerticalStrut(20));

        JPanel stats = new JPanel(new GridLayout(1, 2, 14, 0));
        stats.setOpaque(false);
        stats.setMaximumSize(new Dimension(2000, 110));
        stats.setAlignmentX(LEFT_ALIGNMENT);
        Theme.Card totalCard = new Theme.Card();
        totalCard.setLayout(new BoxLayout(totalCard, BoxLayout.Y_AXIS));
        totalCard.add(Theme.sub("账户总余额"));
        totalLabel.setFont(Theme.F_MONEY);
        totalLabel.setForeground(Theme.PRIMARY);
        totalCard.add(Box.createVerticalStrut(8));
        totalCard.add(totalLabel);
        stats.add(totalCard);

        Theme.Card countCard = new Theme.Card();
        countCard.setLayout(new BoxLayout(countCard, BoxLayout.Y_AXIS));
        countCard.add(Theme.sub("账户数量"));
        accountCountLabel.setFont(Theme.F_MONEY);
        accountCountLabel.setForeground(Theme.TEXT);
        countCard.add(Box.createVerticalStrut(8));
        countCard.add(accountCountLabel);
        stats.add(countCard);
        add(stats);
        add(Box.createVerticalStrut(16));

        Theme.Card tableCard = new Theme.Card();
        tableCard.setLayout(new BorderLayout(0, 12));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(Theme.h2("账户列表"), BorderLayout.WEST);
        if (me.getRole() == Role.ADMIN) {
            Theme.Button addBtn = new Theme.Button("＋ 新增账户", Theme.BtnStyle.PRIMARY);
            addBtn.setPreferredSize(new Dimension(110, 32));
            addBtn.addActionListener(e -> doCreate());
            head.add(addBtn, BorderLayout.EAST);
        }
        tableCard.add(head, BorderLayout.NORTH);

        JTable table = new JTable(model);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.setRowHeight(34);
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
    }

    private void doCreate() {
        JTextField name = Theme.field("");
        JTextField balance = Theme.field("0.00");
        JPanel p = new JPanel(new GridLayout(2, 2, 8, 10));
        p.setBorder(Theme.gap(10, 10, 10, 10));
        p.add(Theme.label("账户名称")); p.add(name);
        p.add(Theme.label("期初余额")); p.add(balance);
        int r = JOptionPane.showConfirmDialog(this, p, "新增公司账户",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;
        try {
            Account a = s.accountService.createAccount(me, name.getText(),
                    new BigDecimal(balance.getText().trim()));
            Theme.info(this, "账户「" + a.getName() + "」创建成功");
            refresh(); frame.refreshAll();
        } catch (BizException ex) {
            Theme.error(this, ex.getMessage());
        } catch (NumberFormatException ex) {
            Theme.error(this, "期初余额格式不正确");
        }
    }

    @Override public void refresh() {
        model.setRowCount(0);
        List<Account> accounts = s.accountService.listAll();
        for (Account a : accounts) {
            BigDecimal bal = a.getBalance();
            String status = bal.compareTo(new BigDecimal("500")) < 0 ? "⚠ 余额偏低" : "正常";
            model.addRow(new Object[]{a.getId(), a.getName(),
                    Theme.money(a.getInitialBalance()), Theme.money(bal), status});
        }
        totalLabel.setText("¥ " + Theme.money(s.reportService.totalBalance()));
        accountCountLabel.setText(accounts.size() + " 张");
        revalidate(); repaint();
    }
}

