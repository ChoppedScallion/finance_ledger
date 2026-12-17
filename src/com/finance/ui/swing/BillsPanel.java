package com.finance.ui.swing;

import com.finance.entity.*;
import com.finance.exception.BizException;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 收支记账：左侧录入表单，右侧单据查询与作废。 */
public class BillsPanel extends JPanel implements MainFrame.Refreshable {
    private final MainFrame frame;
    private final Services s;
    private final User me;

    private final JComboBox<Account> accountBox = new JComboBox<>();
    private final JComboBox<Category> categoryBox = new JComboBox<>();
    private final JTextField amountField = Theme.field("");
    private final JTextField partnerField = Theme.field("");
    private final JTextField remarkField = Theme.field("");
    private final JTextField customField = Theme.field("");
    private JPanel customRow;   // 「其他类型说明」整行，仅选「其他」时显示
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"单号", "类型", "时间", "分类", "往来方", "金额", "账户", "余额", "状态", "录入人"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable table;
    private final JTextField fromField = Theme.field(LocalDate.now().withDayOfMonth(1).toString().replace('-', '.'));
    private final JTextField toField = Theme.field(LocalDate.now().toString().replace('-', '.'));
    private final JComboBox<String> statusBox = new JComboBox<>(new String[]{"全部状态", "只看已生效", "只看已作废"});
    private final JTextField partnerKw = Theme.field("");
    private final JComboBox<String> filterAccountBox = new JComboBox<>();

    public BillsPanel(MainFrame frame, Services s, User me) {
        this.frame = frame; this.s = s; this.me = me;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        table = new JTable(model);
        // 让账户/分类下拉框显示名称而不是对象地址
        accountBox.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                if (value instanceof Account) setText(((Account) value).getName());
                return this;
            }
        });
        categoryBox.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                if (value instanceof Category) setText(((Category) value).getName());
                return this;
            }
        });
        // 只有选中「其他」分类时才显示补充说明输入区
        categoryBox.addActionListener(e -> updateCustomRow());
        buildUI();
        refresh();
    }

    private void buildUI() {
        JLabel title = Theme.title("收支记账");
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = Theme.sub("录入收入与支出，查询历史单据，作废可追溯冲销");
        sub.setAlignmentX(LEFT_ALIGNMENT);
        add(title); add(Box.createVerticalStrut(4)); add(sub); add(Box.createVerticalStrut(18));

        JPanel top = new JPanel(new GridLayout(1, 2, 16, 0));
        top.setOpaque(false);
        top.setMaximumSize(new Dimension(2000, 400));
        top.setAlignmentX(LEFT_ALIGNMENT);
        top.add(buildEntryCard());
        top.add(buildQueryCard());
        add(top);
        add(Box.createVerticalStrut(16));

        Theme.Card tableCard = new Theme.Card();
        tableCard.setLayout(new BorderLayout(0, 12));
        JPanel th = new JPanel(new BorderLayout());
        th.setOpaque(false);
        th.add(Theme.h2("单据列表"), BorderLayout.WEST);
        JPanel ops = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        ops.setOpaque(false);
        Theme.Button voidBtn = new Theme.Button("作废选中单据", Theme.BtnStyle.DANGER);
        Theme.Button refreshBtn = new Theme.Button("刷新", Theme.BtnStyle.GHOST);
        voidBtn.setPreferredSize(new Dimension(130, 32));
        refreshBtn.setPreferredSize(new Dimension(66, 32));
        voidBtn.addActionListener(e -> doVoid());
        refreshBtn.addActionListener(e -> runQuery());
        ops.add(voidBtn); ops.add(refreshBtn);
        th.add(ops, BorderLayout.EAST);
        tableCard.add(th, BorderLayout.NORTH);

        table.setRowHeight(34);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.setShowGrid(false);
        table.setBackground(Color.WHITE);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);
        int[] widths = {82, 66, 125, 76, 100, 88, 92, 82, 66, 72};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.setSelectionBackground(new Color(0xEF, 0xF6, 0xFF));
        table.getTableHeader().setBackground(Theme.FIELD);
        table.getTableHeader().setForeground(Theme.TEXT_SUB);
        table.getTableHeader().setFont(Theme.F_SMALL);
        JScrollPane sp = new JScrollPane(table);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(Color.WHITE);
        tableCard.add(sp, BorderLayout.CENTER);
        tableCard.setPreferredSize(new Dimension(700, 330));
        tableCard.setMaximumSize(new Dimension(2000, 420));
        tableCard.setAlignmentX(LEFT_ALIGNMENT);
        add(tableCard);
    }

    private JPanel buildEntryCard() {
        Theme.Card card = new Theme.Card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.add(Theme.h2("录入单据"));
        card.add(Box.createVerticalStrut(14));

        // 方向切换
        JPanel dirRow = new JPanel(new GridLayout(1, 2, 8, 0));
        dirRow.setOpaque(false);
        Theme.Button incomeBtn = new Theme.Button("录入收入", Theme.BtnStyle.SUCCESS);
        Theme.Button expenseBtn = new Theme.Button("录入支出", Theme.BtnStyle.PRIMARY);
        incomeBtn.setPreferredSize(new Dimension(140, 34));
        expenseBtn.setPreferredSize(new Dimension(140, 34));
        incomeBtn.addActionListener(e -> submit(Direction.INCOME));
        expenseBtn.addActionListener(e -> submit(Direction.EXPENSE));
        dirRow.add(incomeBtn); dirRow.add(expenseBtn);
        card.add(dirRow);
        card.add(Box.createVerticalStrut(14));

        card.add(formRow("公司账户", accountBox));
        card.add(Box.createVerticalStrut(8));
        card.add(formRow("分类", categoryBox));
        card.add(Box.createVerticalStrut(8));
        card.add(formRow("金额", amountField));
        card.add(Box.createVerticalStrut(8));
        card.add(formRow("往来方", partnerField));
        card.add(Box.createVerticalStrut(8));
        card.add(formRow("备注（可选）", remarkField));

        // 「其他类型说明」：仅在选择「其他」分类时显示
        customRow = new JPanel();
        customRow.setLayout(new BoxLayout(customRow, BoxLayout.Y_AXIS));
        customRow.setOpaque(false);
        customRow.setAlignmentX(LEFT_ALIGNMENT);
        customRow.add(Box.createVerticalStrut(8));
        customRow.add(formRow("其他类型说明", customField));
        JLabel hint = Theme.sub("已选「其他」，请补充说明（会拼进备注）");
        hint.setAlignmentX(LEFT_ALIGNMENT);
        customRow.add(Box.createVerticalStrut(4));
        customRow.add(hint);
        card.add(customRow);
        updateCustomRow();
        return card;
    }

    /** 根据当前分类是否「其他」显示/隐藏补充说明区。 */
    private void updateCustomRow() {
        if (customRow == null) return;
        Object sel = categoryBox.getSelectedItem();
        boolean isOther = sel != null && "其他".equals(((Category) sel).getName());
        customRow.setVisible(isOther);
        if (!isOther) customField.setText("");
        customRow.revalidate();
        customRow.repaint();
    }

    private JPanel buildQueryCard() {
        Theme.Card card = new Theme.Card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.add(Theme.h2("查询筛选"));
        card.add(Box.createVerticalStrut(14));
        JPanel row1 = new JPanel(new GridLayout(1, 2, 8, 0));
        row1.setOpaque(false);
        row1.add(labeled("开始日期", fromField));
        row1.add(labeled("结束日期", toField));
        card.add(row1);
        card.add(Box.createVerticalStrut(8));
        card.add(labeled("状态", statusBox));
        card.add(Box.createVerticalStrut(8));
        card.add(labeled("往来方（含即命中）", partnerKw));
        card.add(Box.createVerticalStrut(8));
        card.add(labeled("账户", filterAccountBox));
        card.add(Box.createVerticalStrut(16));
        Theme.Button queryBtn = new Theme.Button("查询单据", Theme.BtnStyle.PRIMARY);
        queryBtn.setAlignmentX(LEFT_ALIGNMENT);
        queryBtn.setPreferredSize(new Dimension(120, 36));
        queryBtn.setMaximumSize(new Dimension(120, 36));
        queryBtn.addActionListener(e -> runQuery());
        card.add(queryBtn);
        card.add(Box.createGlue());
        return card;
    }

    private JPanel formRow(String label, JComponent c) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.setAlignmentX(LEFT_ALIGNMENT);
        p.setPreferredSize(new Dimension(320, 58));
        p.setMaximumSize(new Dimension(2000, 58));
        p.add(Theme.sub(label), BorderLayout.NORTH);
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    private JPanel labeled(String label, JComponent c) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.setPreferredSize(new Dimension(320, 58));
        p.setMaximumSize(new Dimension(2000, 58));
        p.add(Theme.sub(label), BorderLayout.NORTH);
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    private void submit(Direction dir) {
        try {
            Account acc = (Account) accountBox.getSelectedItem();
            Category cat = (Category) categoryBox.getSelectedItem();
            if (acc == null || cat == null) throw new BizException("请先选择账户和分类");
            BigDecimal amount = new BigDecimal(amountField.getText().trim());
            String partner = partnerField.getText().trim();
            String remark = remarkField.getText().trim();
            if ("其他".equals(cat.getName()) && !customField.getText().trim().isEmpty()) {
                String extra = customField.getText().trim();
                remark = remark.isEmpty() ? extra : remark + "；" + extra;
            }
            Bill b = s.billService.createBill(me, dir, acc.getId(), cat.getId(),
                    amount, partner, remark);
            Theme.info(this, "录入成功\n单号：" + b.getId() + "\n账户：" + acc.getName()
                    + "\n" + acc.getName() + " 余额：" + Theme.money(b.getBalanceAfter()));
            amountField.setText(""); partnerField.setText("");
            remarkField.setText(""); customField.setText("");
            refresh();
            frame.refreshAll();
        } catch (BizException ex) {
            Theme.error(this, ex.getMessage());
        } catch (NumberFormatException ex) {
            Theme.error(this, "金额格式不正确，请输入数字");
        }
    }

    private void doVoid() {
        int row = table.getSelectedRow();
        if (row < 0) { Theme.error(this, "请先选中一条单据"); return; }
        String id = (String) model.getValueAt(row, 0);
        if (!Theme.confirm(this, "确定作废单据 " + id + " 吗？余额将自动冲销。")) return;
        try {
            s.billService.voidBill(me, id);
            Theme.info(this, "单据 " + id + " 已作废，余额已冲销");
            refresh(); frame.refreshAll();
        } catch (BizException ex) {
            Theme.error(this, ex.getMessage());
        }
    }

    private void runQuery() {
        try {
            LocalDate from = parseDate(fromField.getText());
            LocalDate to = parseDate(toField.getText());
            BillStatus status = statusBox.getSelectedIndex() == 1 ? BillStatus.EFFECTIVE
                    : statusBox.getSelectedIndex() == 2 ? BillStatus.VOIDED : null;
            String kw = partnerKw.getText().trim();
            String accId = filterAccountBox.getSelectedIndex() <= 0
                    ? null : s.accountService.listAll().get(filterAccountBox.getSelectedIndex() - 1).getId();
            List<Bill> list = s.billService.query(me, from, to, null, status,
                    kw.isEmpty() ? null : kw, accId);
            fillTable(list);
        } catch (Exception ex) {
            Theme.error(this, "查询失败：" + ex.getMessage());
        }
    }

    private LocalDate parseDate(String text) {
        return LocalDate.parse(text.trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy.M.d"));
    }

    private void fillTable(List<Bill> list) {
        model.setRowCount(0);
        for (Bill b : list) {
            model.addRow(new Object[]{
                    b.getId(), b.getTypeName(),
                    b.getOccurredAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                    b.getCategoryName(), b.getPartner(),
                    (b.getDirection() == Direction.INCOME ? "+" : "-") + Theme.money(b.getAmount()),
                    b.getAccountName(), Theme.money(b.getBalanceAfter()),
                    b.getStatus().getLabel(), b.getCreatedBy()
            });
        }
    }

    @Override public void refresh() {
        // 重载下拉框（保留当前选择）
        Object accSel = accountBox.getSelectedItem();
        Object catSel = categoryBox.getSelectedItem();
        int accIdx = filterAccountBox.getSelectedIndex();
        accountBox.removeAllItems();
        for (Account a : s.accountService.listAll()) accountBox.addItem(a);
        categoryBox.removeAllItems();
        for (Category c : s.categoryService.listAll()) categoryBox.addItem(c);
        filterAccountBox.removeAllItems();
        filterAccountBox.addItem("全部账户");
        for (Account a : s.accountService.listAll()) filterAccountBox.addItem(a.getName());
        if (accSel != null) for (int i = 0; i < accountBox.getItemCount(); i++)
            if (accSel.toString().equals(accountBox.getItemAt(i).toString())) { accountBox.setSelectedIndex(i); break; }
        if (catSel != null) for (int i = 0; i < categoryBox.getItemCount(); i++)
            if (catSel.toString().equals(categoryBox.getItemAt(i).toString())) { categoryBox.setSelectedIndex(i); break; }
        if (accIdx < filterAccountBox.getItemCount()) filterAccountBox.setSelectedIndex(accIdx);
        updateCustomRow();
        runQuery();
    }
}








