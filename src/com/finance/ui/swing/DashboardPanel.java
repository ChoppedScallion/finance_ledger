package com.finance.ui.swing;

import com.finance.entity.*;
import com.finance.service.ReportService;
import com.finance.service.UserService;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 首页仪表盘：账户余额概览 + 收支汇总 + 最近单据。 */
public class DashboardPanel extends JPanel implements MainFrame.Refreshable {
    private final MainFrame frame;
    private final Services s;
    private final User me;
    private final JLabel totalBalance = new JLabel("¥ 0.00");
    private final JLabel incomeVal = new JLabel("¥ 0.00");
    private final JLabel expenseVal = new JLabel("¥ 0.00");
    private final JLabel netVal = new JLabel("¥ 0.00");
    private final JLabel accountCount = new JLabel("0");
    private final JLabel billCount = new JLabel("0");
    private final JLabel alertArea = new JLabel("暂无预警");
    private final DefaultTableModel recentModel = new DefaultTableModel(
            new String[]{"单号", "类型", "时间", "往来方", "金额", "账户", "状态"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };

    public DashboardPanel(MainFrame frame, Services s, User me) {
        this.frame = frame; this.s = s; this.me = me;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        buildUI();
        refresh();
    }

    private void buildUI() {
        JLabel hello = new JLabel("你好，" + me.getUsername());
        hello.setFont(Theme.F_TITLE);
        hello.setForeground(Theme.TEXT);
        hello.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = Theme.sub("今天是 " + LocalDate.now() + " · 公司账目一览");
        sub.setAlignmentX(LEFT_ALIGNMENT);
        add(hello); add(Box.createVerticalStrut(4)); add(sub);
        add(Box.createVerticalStrut(20));

        // 4 张统计卡
        JPanel stats = new JPanel(new GridLayout(1, 4, 14, 0));
        stats.setOpaque(false);
        stats.setMaximumSize(new Dimension(2000, 130));
        stats.setAlignmentX(LEFT_ALIGNMENT);
        stats.add(statCard("账户总余额", totalBalance, Theme.PRIMARY));
        stats.add(statCard("本期收入", incomeVal, Theme.INCOME));
        stats.add(statCard("本期支出", expenseVal, Theme.EXPENSE));
        stats.add(statCard("本期净额", netVal, Theme.WARN));
        add(stats);
        add(Box.createVerticalStrut(16));

        // 快捷操作 + 预警
        JPanel quickRow = new JPanel(new BorderLayout(14, 0));
        quickRow.setOpaque(false);
        quickRow.setMaximumSize(new Dimension(2000, 96));
        quickRow.setAlignmentX(LEFT_ALIGNMENT);
        Theme.Card quick = new Theme.Card();
        quick.setLayout(new BorderLayout());
        JLabel qTitle = Theme.h2("快捷操作");
        JPanel qBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        qBtns.setOpaque(false);
        Theme.Button in = new Theme.Button("＋ 录入收入", Theme.BtnStyle.SUCCESS);
        Theme.Button ex = new Theme.Button("－ 录入支出", Theme.BtnStyle.PRIMARY);
        Theme.Button qry = new Theme.Button("查询单据", Theme.BtnStyle.GHOST);
        in.setPreferredSize(new Dimension(120, 34));
        ex.setPreferredSize(new Dimension(120, 34));
        qry.setPreferredSize(new Dimension(100, 34));
        in.addActionListener(e -> frame.switchTo("bills"));
        ex.addActionListener(e -> frame.switchTo("bills"));
        qry.addActionListener(e -> frame.switchTo("bills"));
        qBtns.add(in); qBtns.add(ex); qBtns.add(qry);
        quick.add(qTitle, BorderLayout.NORTH);
        quick.add(qBtns, BorderLayout.CENTER);

        Theme.Card alert = new Theme.Card();
        alert.setLayout(new BoxLayout(alert, BoxLayout.Y_AXIS));
        JLabel aTitle = Theme.h2("余额预警");
        alertArea.setFont(Theme.F_BODY);
        alertArea.setForeground(Theme.TEXT_SUB);
        alert.add(aTitle); alert.add(Box.createVerticalStrut(10)); alert.add(alertArea);
        quickRow.add(quick, BorderLayout.CENTER);
        quickRow.add(alert, BorderLayout.EAST);
        add(quickRow);
        add(Box.createVerticalStrut(16));

        // 最近单据表
        Theme.Card tableCard = new Theme.Card();
        tableCard.setLayout(new BorderLayout(0, 12));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(Theme.h2("最近单据"), BorderLayout.WEST);
        JLabel hint = Theme.sub("共 " + "0" + " 条 · 按时间升序");
        head.add(hint, BorderLayout.EAST);
        JTable table = new JTable(recentModel);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.setRowHeight(30);
        table.setShowGrid(false);
        table.setBackground(Color.WHITE);
        table.setSelectionBackground(new Color(0xEF, 0xF6, 0xFF));
        table.getTableHeader().setBackground(Theme.FIELD);
        table.getTableHeader().setForeground(Theme.TEXT_SUB);
        table.getTableHeader().setFont(Theme.F_SMALL);
        JScrollPane sp = new JScrollPane(table);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(Color.WHITE);
        tableCard.add(head, BorderLayout.NORTH);
        tableCard.add(sp, BorderLayout.CENTER);
        tableCard.setMaximumSize(new Dimension(2000, 2000));
        tableCard.setAlignmentX(LEFT_ALIGNMENT);
        add(tableCard);
    }

    private JPanel statCard(String title, JLabel value, Color accent) {
        Theme.Card card = new Theme.Card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        JLabel t = Theme.sub(title);
        value.setFont(Theme.F_MONEY);
        value.setForeground(accent);
        card.add(t); card.add(Box.createVerticalStrut(8)); card.add(value);
        return card;
    }

    @Override public void refresh() {
        totalBalance.setText("¥ " + Theme.money(s.reportService.totalBalance()));
        LocalDate from = LocalDate.now().withDayOfMonth(1);
        LocalDate to = LocalDate.now();
        Map<Direction, BigDecimal> sum = s.reportService.summaryByDirection(from, to);
        BigDecimal inc = sum.getOrDefault(Direction.INCOME, BigDecimal.ZERO);
        BigDecimal exp = sum.getOrDefault(Direction.EXPENSE, BigDecimal.ZERO);
        incomeVal.setText("¥ " + Theme.money(inc));
        expenseVal.setText("¥ " + Theme.money(exp));
        netVal.setText("¥ " + Theme.money(inc.subtract(exp)));
        accountCount.setText(String.valueOf(s.accountService.listAll().size()));
        List<Bill> bills = s.billService.query(me, LocalDate.MIN, LocalDate.MAX, null);
        billCount.setText(String.valueOf(bills.size()));

        List<String> low = s.reportService.lowBalanceAccounts(new BigDecimal("500"));
        if (low.isEmpty()) {
            alertArea.setText("✓ 所有账户余额充足");
            alertArea.setForeground(Theme.INCOME);
        } else {
            alertArea.setText("⚠ " + String.join("、", low) + " 余额低于 500");
            alertArea.setForeground(Theme.WARN);
        }

        recentModel.setRowCount(0);
        List<Bill> all = s.billService.query(me, LocalDate.MIN, LocalDate.MAX, null);
        int start = Math.max(0, all.size() - 8);
        for (int i = all.size() - 1; i >= start; i--) {
            Bill b = all.get(i);
            recentModel.addRow(new Object[]{
                    b.getId(), b.getTypeName(),
                    b.getOccurredAt().format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")),
                    b.getPartner(), (b.getDirection() == Direction.INCOME ? "+" : "-") + Theme.money(b.getAmount()),
                    b.getAccountName(), b.getStatus().getLabel()
            });
        }
        revalidate(); repaint();
    }
}

