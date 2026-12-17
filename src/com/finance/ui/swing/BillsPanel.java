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
        setLayout(new GridBagLayout());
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
        JLabel sub = Theme.sub("录入收入与支出，查询历史单据，作废可追溯冲销");
        JPanel pageHeader = new JPanel(new BorderLayout(0, 4));
        pageHeader.setOpaque(false);
        pageHeader.add(title, BorderLayout.NORTH);
        pageHeader.add(sub, BorderLayout.CENTER);
        addPageSection(pageHeader, 0, 10);

        JPanel entry = buildEntryCard();
        entry.setMaximumSize(new Dimension(2000, 350));
        addPageSection(entry, 1, 14);
        JPanel query = buildQueryCard();
        query.setMaximumSize(new Dimension(2000, 300));
        addPageSection(query, 2, 14);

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
        tableCard.setPreferredSize(new Dimension(1400, 360));
        tableCard.setMaximumSize(new Dimension(2000, 420));
        addPageSection(tableCard, 3, 0);
    }

    private void addPageSection(Component component, int row, int bottomGap) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 1;
        c.weighty = row == 3 ? 1 : 0;
        c.fill = row == 3 ? GridBagConstraints.BOTH : GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(row == 0 ? 0 : 4, 0, bottomGap, 0);
        add(component, c);
    }

    private JPanel buildEntryCard() {
        Theme.Card card = new Theme.Card();
        card.setLayout(new BorderLayout(0, 16));
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(Theme.h2("录入单据"), BorderLayout.WEST);
        JLabel tip = Theme.sub("选择收入或支出，填写信息后即可入账");
        header.add(tip, BorderLayout.EAST);
        card.add(header, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        addFormCell(form, fieldBlock("公司账户", accountBox), 0, 0, 1);
        addFormCell(form, fieldBlock("分类", categoryBox), 1, 0, 1);
        addFormCell(form, fieldBlock("金额（元）", amountField), 0, 1, 1);
        addFormCell(form, fieldBlock("往来方", partnerField), 1, 1, 1);
        addFormCell(form, fieldBlock("备注（可选）", remarkField), 0, 2, 2);
        customRow = fieldBlock("其他类型说明", customField);
        addFormCell(form, customRow, 0, 3, 2);
        card.add(form, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.setOpaque(false);
        Theme.Button incomeBtn = new Theme.Button("＋ 录入收入", Theme.BtnStyle.SUCCESS);
        Theme.Button expenseBtn = new Theme.Button("－ 录入支出", Theme.BtnStyle.PRIMARY);
        incomeBtn.setPreferredSize(new Dimension(150, 40));
        expenseBtn.setPreferredSize(new Dimension(150, 40));
        incomeBtn.addActionListener(e -> submit(Direction.INCOME));
        expenseBtn.addActionListener(e -> submit(Direction.EXPENSE));
        actions.add(incomeBtn);
        actions.add(expenseBtn);
        card.add(actions, BorderLayout.SOUTH);
        updateCustomRow();
        return card;
    }

    private JPanel fieldBlock(String label, JComponent input) {
        JPanel block = new JPanel(new BorderLayout(0, 5));
        block.setOpaque(false);
        block.setAlignmentX(CENTER_ALIGNMENT);
        block.add(Theme.sub(label), BorderLayout.NORTH);
        block.add(input, BorderLayout.CENTER);
        input.setPreferredSize(new Dimension(240, 36));
        return block;
    }

    private void addFormCell(JPanel form, JComponent component, int x, int y, int span) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x;
        c.gridy = y;
        c.gridwidth = span;
        c.weightx = span == 2 ? 1.0 : 0.5;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, x == 0 ? 0 : 10, 10, x == 0 && span == 1 ? 10 : 0);
        form.add(component, c);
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
        card.setLayout(new BorderLayout(0, 14));
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(Theme.h2("筛选单据"), BorderLayout.WEST);
        header.add(Theme.sub("可组合日期、状态、往来方和账户条件"), BorderLayout.EAST);
        card.add(header, BorderLayout.NORTH);
        JPanel fields = new JPanel(new GridLayout(2, 3, 14, 10));
        fields.setOpaque(false);
        fields.add(fieldBlock("开始日期", fromField));
        fields.add(fieldBlock("结束日期", toField));
        fields.add(fieldBlock("状态", statusBox));
        fields.add(fieldBlock("往来方", partnerKw));
        fields.add(fieldBlock("账户", filterAccountBox));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.setOpaque(false);
        Theme.Button queryBtn = new Theme.Button("查询单据", Theme.BtnStyle.PRIMARY);
        queryBtn.setPreferredSize(new Dimension(130, 38));
        queryBtn.addActionListener(e -> runQuery());
        actions.add(queryBtn);
        card.add(fields, BorderLayout.CENTER);
        card.add(actions, BorderLayout.SOUTH);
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









