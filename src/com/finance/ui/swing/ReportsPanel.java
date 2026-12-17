package com.finance.ui.swing;

import com.finance.entity.*;
import com.finance.exception.BizException;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 收支报表：日期区间的收支汇总、收支分类汇总、收支 TOP、每月收支、余额预警。 */
public class ReportsPanel extends JPanel implements MainFrame.Refreshable {
    private final MainFrame frame;
    private final Services s;
    private final User me;
    private final JTextField fromField = Theme.field(LocalDate.now().withDayOfMonth(1).toString().replace('-', '.'));
    private final JTextField toField = Theme.field(LocalDate.now().toString().replace('-', '.'));
    private final JLabel incomeVal = new JLabel("¥ 0.00");
    private final JLabel expenseVal = new JLabel("¥ 0.00");
    private final JLabel netVal = new JLabel("¥ 0.00");
    private final DefaultTableModel incomeCatModel = model("分类", "收入金额", "占比");
    private final DefaultTableModel expenseCatModel = model("分类", "支出金额", "占比");
    private final DefaultTableModel incomeTopModel = model("排名", "单号", "往来方", "金额", "时间");
    private final DefaultTableModel expenseTopModel = model("排名", "单号", "往来方", "金额", "时间");
    private final DefaultTableModel monthModel = model("月份", "收入", "支出", "净额");
    private final JTextArea alertArea = new JTextArea("");

    private DefaultTableModel model(String... cols) {
        return new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    public ReportsPanel(MainFrame frame, Services s, User me) {
        this.frame = frame; this.s = s; this.me = me;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        buildUI();
        runReport();
    }

    private void buildUI() {
        JLabel title = Theme.title("收支报表");
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = Theme.sub("按日期区间统计收入与支出、分类分布、TOP 明细与每月趋势（仅统计已生效单据）");
        sub.setAlignmentX(LEFT_ALIGNMENT);
        add(title); add(Box.createVerticalStrut(4)); add(sub); add(Box.createVerticalStrut(18));

        // 筛选栏
        Theme.Card filterCard = new Theme.Card();
        filterCard.setLayout(new FlowLayout(FlowLayout.LEFT, 10, 10));
        filterCard.setMaximumSize(new Dimension(2000, 76));
        filterCard.setAlignmentX(LEFT_ALIGNMENT);
        filterCard.add(Theme.sub("统计区间"));
        fromField.setPreferredSize(new Dimension(120, 34));
        toField.setPreferredSize(new Dimension(120, 34));
        filterCard.add(fromField);
        filterCard.add(Theme.label("至"));
        filterCard.add(toField);
        Theme.Button genBtn = new Theme.Button("生成报表", Theme.BtnStyle.PRIMARY);
        genBtn.setPreferredSize(new Dimension(110, 34));
        genBtn.addActionListener(e -> runReport());
        filterCard.add(genBtn);
        add(filterCard);
        add(Box.createVerticalStrut(16));

        // 三张汇总卡
        JPanel stats = new JPanel(new GridLayout(1, 3, 14, 0));
        stats.setOpaque(false);
        stats.setMaximumSize(new Dimension(2000, 110));
        stats.setAlignmentX(LEFT_ALIGNMENT);
        stats.add(statCard("收入合计", incomeVal, Theme.INCOME));
        stats.add(statCard("支出合计", expenseVal, Theme.EXPENSE));
        stats.add(statCard("净额", netVal, Theme.PRIMARY));
        add(stats);
        add(Box.createVerticalStrut(16));

        // 收入分类汇总 | 支出分类汇总
        JPanel catGrid = new JPanel(new GridLayout(1, 2, 14, 0));
        catGrid.setOpaque(false);
        catGrid.setAlignmentX(LEFT_ALIGNMENT);
        catGrid.add(tableCard("收入分类汇总", incomeCatModel, Theme.INCOME));
        catGrid.add(tableCard("支出分类汇总", expenseCatModel, Theme.EXPENSE));
        add(catGrid);
        add(Box.createVerticalStrut(16));

        // 收入 TOP 3 | 支出 TOP 3
        JPanel topGrid = new JPanel(new GridLayout(1, 2, 14, 0));
        topGrid.setOpaque(false);
        topGrid.setAlignmentX(LEFT_ALIGNMENT);
        topGrid.add(tableCard("历史收入 TOP 3", incomeTopModel, Theme.INCOME));
        topGrid.add(tableCard("历史支出 TOP 3", expenseTopModel, Theme.EXPENSE));
        add(topGrid);
        add(Box.createVerticalStrut(16));

        // 每月收支 + 预警
        JPanel bottom = new JPanel(new GridLayout(1, 2, 14, 0));
        bottom.setOpaque(false);
        bottom.setMaximumSize(new Dimension(2000, 360));
        bottom.setAlignmentX(LEFT_ALIGNMENT);
        bottom.add(tableCard("每月收支", monthModel, Theme.PRIMARY));
        Theme.Card alertCard = new Theme.Card();
        alertCard.setLayout(new BorderLayout(0, 10));
        alertCard.add(Theme.h2("余额预警"), BorderLayout.NORTH);
        alertArea.setEditable(false);
        alertArea.setFont(Theme.F_BODY);
        alertArea.setBackground(Theme.FIELD);
        alertArea.setBorder(Theme.gap(10, 10, 10, 10));
        alertCard.add(new JScrollPane(alertArea), BorderLayout.CENTER);
        bottom.add(alertCard);
        add(bottom);
    }

    private JPanel statCard(String title, JLabel value, Color accent) {
        Theme.Card card = new Theme.Card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.add(Theme.sub(title));
        value.setFont(Theme.F_MONEY);
        value.setForeground(accent);
        card.add(Box.createVerticalStrut(8));
        card.add(value);
        return card;
    }

    private Theme.Card tableCard(String title, DefaultTableModel model, Color accent) {
        Theme.Card card = new Theme.Card();
        card.setLayout(new BorderLayout(0, 10));
        JLabel h = Theme.h2(title);
        h.setForeground(accent);
        card.add(h, BorderLayout.NORTH);
        JTable table = new JTable(model);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.setRowHeight(30);
        table.setShowGrid(false);
        table.setBackground(Color.WHITE);
        table.getTableHeader().setBackground(Theme.FIELD);
        table.getTableHeader().setForeground(Theme.TEXT_SUB);
        table.getTableHeader().setFont(Theme.F_SMALL);
        JScrollPane sp = new JScrollPane(table);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(Color.WHITE);
        card.add(sp, BorderLayout.CENTER);
        return card;
    }

    private void runReport() {
        try {
            LocalDate from = LocalDate.parse(fromField.getText().trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy.M.d"));
            LocalDate to = LocalDate.parse(toField.getText().trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy.M.d"));
            Map<Direction, BigDecimal> sum = s.reportService.summaryByDirection(from, to);
            BigDecimal inc = sum.getOrDefault(Direction.INCOME, BigDecimal.ZERO);
            BigDecimal exp = sum.getOrDefault(Direction.EXPENSE, BigDecimal.ZERO);
            incomeVal.setText("¥ " + Theme.money(inc));
            expenseVal.setText("¥ " + Theme.money(exp));
            netVal.setText("¥ " + Theme.money(inc.subtract(exp)));

            // 收入分类汇总
            incomeCatModel.setRowCount(0);
            for (Map.Entry<String, BigDecimal> e : s.reportService.incomeByCategory(from, to).entrySet()) {
                incomeCatModel.addRow(new Object[]{e.getKey(), Theme.money(e.getValue()), pct(e.getValue(), inc)});
            }
            // 支出分类汇总
            expenseCatModel.setRowCount(0);
            for (Map.Entry<String, BigDecimal> e : s.reportService.expenseByCategory(from, to).entrySet()) {
                expenseCatModel.addRow(new Object[]{e.getKey(), Theme.money(e.getValue()), pct(e.getValue(), exp)});
            }

            // 收入 TOP 3
            incomeTopModel.setRowCount(0);
            List<Bill> topIn = s.reportService.topIncomes(3);
            for (int i = 0; i < topIn.size(); i++) {
                Bill b = topIn.get(i);
                incomeTopModel.addRow(new Object[]{i + 1, b.getId(), b.getPartner(),
                        Theme.money(b.getAmount()),
                        b.getOccurredAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"))});
            }
            // 支出 TOP 3
            expenseTopModel.setRowCount(0);
            List<Bill> topEx = s.reportService.topExpenses(3);
            for (int i = 0; i < topEx.size(); i++) {
                Bill b = topEx.get(i);
                expenseTopModel.addRow(new Object[]{i + 1, b.getId(), b.getPartner(),
                        Theme.money(b.getAmount()),
                        b.getOccurredAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"))});
            }

            // 每月收支
            monthModel.setRowCount(0);
            Map<java.time.YearMonth, BigDecimal> mIn = s.reportService.monthlyIncome(from.getYear());
            Map<java.time.YearMonth, BigDecimal> mEx = s.reportService.monthlyExpense(from.getYear());
            java.util.Set<java.time.YearMonth> months = new java.util.TreeSet<>();
            months.addAll(mIn.keySet()); months.addAll(mEx.keySet());
            for (java.time.YearMonth m : months) {
                BigDecimal i = mIn.getOrDefault(m, BigDecimal.ZERO);
                BigDecimal e = mEx.getOrDefault(m, BigDecimal.ZERO);
                monthModel.addRow(new Object[]{m.toString(), Theme.money(i), Theme.money(e), Theme.money(i.subtract(e))});
            }

            List<String> low = s.reportService.lowBalanceAccounts(new BigDecimal("500"));
            alertArea.setText(low.isEmpty() ? "✓ 所有账户余额充足，暂无预警。"
                    : "⚠ 以下账户余额低于 500：\n" + String.join("\n", low));
            revalidate(); repaint();
        } catch (Exception ex) {
            Theme.error(this, "报表生成失败：" + ex.getMessage());
        }
    }

    private String pct(BigDecimal part, BigDecimal total) {
        if (total.signum() == 0) return "0%";
        return String.format("%.1f%%", part.multiply(new BigDecimal("100"))
                .divide(total, 1, java.math.RoundingMode.HALF_UP));
    }

    @Override public void refresh() { runReport(); }
}


