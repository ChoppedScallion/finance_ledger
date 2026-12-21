package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import com.finance.entity.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import static com.finance.ui.swing.Theme.*;
import com.finance.exception.BizException;

/** 查询使用已提交的筛选条件；刷新、切页不会用半填的输入覆盖查询。 */
final class BillsPanel extends MainFrame.Page {
    private final Services s;
    private final User me;
    private final LedgerTable<Bill> list=LedgerTable.bills();
    private final JLabel count=sub(""), totals=sub("");
    private final JTextField from=field(""), to=field(""), keyword=field("");
    private final JComboBox<String> filter=choices("全部状态","已生效","已作废");
    private final JComboBox<String> kind=choices("全部方向","收入","支出");
    private final JComboBox<Account> accountFilter=combo(a->a.getName());
    private final Account all=new Account("", "全部账户",BigDecimal.ZERO);
    private LocalDate startDate,endDate;
    private String accountId,queryText;
    private BillStatus status;
    private Direction queryDirection;

    private final JComboBox<Account> account=combo(Account::getName);
    private final JComboBox<Category> category=combo(Category::getName);
    private final JTextField amount=field(""),partner=field(""),note=field(""),extra=field("");
    private final JPanel details=panel(new GridLayout(1,0,12,0));
    private final JPanel extraBlock=block("其他类型说明",extra);
    private final JButton submit=button("确认收入",ACCENT,this::save);
    private final JLabel balance=sub("");
    private final JToggleButton income=choice(Direction.INCOME), expense=choice(Direction.EXPENSE);
    private Direction direction=Direction.INCOME;
    private final JPanel entry=surface();
    private final JPanel fields=panel(new GridLayout(0,6,10,9));

    BillsPanel(Services services,User user) {
        s=services; me=user;
        add(across(title("收支记账"),inline(button("查看详情",null,()->LedgerTable.details(this,list.selected())),
                button("作废单据",null,this::voidSelected))),BorderLayout.NORTH);
        JPanel ledger=surface();
        fields.add(block("开始日期",from)); fields.add(block("结束日期",to));
        fields.add(block("收支方向",kind)); fields.add(block("单据状态",filter));
        fields.add(block("公司账户",accountFilter)); fields.add(block("往来方",keyword));

        JPanel bar=across(inline(heading("单据明细"),count),inline(button("重置",null,()->{reset(); refresh();}),button("查询",ACCENT,this::search)));
        ledger.add(stack(9,bar,fields),BorderLayout.NORTH);
        ledger.add(list);
        ledger.add(totals,BorderLayout.SOUTH);
        add(ledger);
        for(JTextField f:new JTextField[]{keyword,from,to}) f.addActionListener(e->attempt(this,this::search));
        ButtonGroup group=new ButtonGroup();
        group.add(income);group.add(expense);
        JPanel switches=row(income,expense);
        switches.setPreferredSize(new Dimension(186,36));
        JPanel entryHeader=across(heading("新增单据"),switches);
        account.addActionListener(e->showBalance());
        category.addActionListener(e->updateDetails());
        details.add(block("往来方",partner));
        details.add(block("备注（选填）",note));
        JPanel form=stack(10,row(block("公司账户",account),block("分类",category),block("金额（元）",amount)),details);
        JPanel centered=new JPanel(new BorderLayout()) {
            public Insets getInsets() {
                int margin=Math.max(0,(getWidth()-1024)/2);
                return new Insets(0,margin,0,margin);
            }
        };
        centered.setOpaque(false);
        centered.add(stack(12,entryHeader,form,across(balance,inline(button("清空",null,this::clear),submit))));
        entry.add(centered);
        add(entry,BorderLayout.SOUTH);
        reset();
        select(Direction.INCOME);
    }
    @Override public void setBounds(int x,int y,int w,int h) {
        super.setBounds(x,y,w,h);
        if(fields==null) return;
        int cols=w<980?3:6;
        if(((GridLayout)fields.getLayout()).getColumns()!=cols) {
            fields.setLayout(new GridLayout(0,cols,10,9));
            revalidate();
        }
    }
    private JToggleButton choice(Direction dir) {
        JToggleButton b=new JToggleButton(dir.getLabel()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p=pen(g);
                p.setColor(isSelected()?(dir==Direction.INCOME?MINT:ROSE):BG);
                p.fillRoundRect(0,0,getWidth(),getHeight(),16,16);
                p.dispose();
                super.paintComponent(g);
            }
        };
        b.setOpaque(false); b.setContentAreaFilled(false); b.setBorderPainted(false);
        b.setFont(font(14,true));
        b.setForeground(dir==Direction.INCOME?PLUS:MINUS);
        b.addActionListener(e->select(dir));
        return b;
    }
    void start(Direction dir) {
        select(dir);
        entry.scrollRectToVisible(new Rectangle(0,0,entry.getWidth(),entry.getHeight()));
        amount.requestFocusInWindow();
    }
    private void select(Direction dir) {
        if(direction!=dir) extra.setText("");
        direction=dir;
        (dir==Direction.INCOME?income:expense).setSelected(true);
        submit.setText("确认"+dir.getLabel());
        income.setForeground(dir==Direction.INCOME?PLUS:MUTED);
        expense.setForeground(dir==Direction.EXPENSE?MINUS:MUTED);
        List<Category> options=s.categoryService.listByDirection(dir);
        Category previous=(Category)category.getSelectedItem();
        category.setModel(new DefaultComboBoxModel<>(options.toArray(new Category[0])));
        if(options.contains(previous)) category.setSelectedItem(previous);
        updateDetails();
    }
    private void updateDetails() {
        Category c=(Category)category.getSelectedItem();
        if(c!=null && c.getName().startsWith("其他")) details.add(extraBlock);
        else details.remove(extraBlock);
        details.revalidate(); details.repaint();
    }
    private void showBalance() {
        Account a=(Account)account.getSelectedItem();
        balance.setText(a==null?"暂无账户":"账户可用余额     ¥ "+money(a.getBalance()));
    }
    private void clear() {
        for(JTextField f:new JTextField[]{amount,partner,note,extra}) f.setText("");
    }
    private void save() {
        Account a=(Account)account.getSelectedItem();
        Category c=(Category)category.getSelectedItem();
        if(a==null || c==null) throw new BizException("请选择账户和分类");
        String remark=note.getText().trim();
        if(c.getName().startsWith("其他") && !extra.getText().isBlank())
            remark+=(remark.isEmpty()?"":"；")+extra.getText().trim();
        Bill b=s.billService.createBill(me,direction,a.getId(),c.getId(),number(amount),partner.getText(),remark);
        clear();
        refresh();
        if (BillReceipt.showFor(this,b)) {
            SwingUtilities.invokeLater(() -> start(direction));
        } else {
            scrollRectToVisible(new Rectangle(0,0,1,1));
        }
    }
    private void voidSelected() {
        Bill b=list.selected();
        if(b.getStatus()==BillStatus.VOIDED) throw new BizException("这张单据已作废");
        if(!confirm(this,"确认作废 "+b.getId()+" 并冲销余额？\n"+b.getPartner()+"    "+b.getDirection().getLabel()+" ¥ "+money(b.getAmount()))) return;
        s.billService.voidBill(me,b.getId());
        refresh();
    }
    private void reset() {
        endDate=LocalDate.now(); startDate=endDate.withDayOfMonth(1);
        from.setText(startDate.toString()); to.setText(endDate.toString());
        keyword.setText(""); filter.setSelectedIndex(0); kind.setSelectedIndex(0);
        if(accountFilter.getItemCount()>0) accountFilter.setSelectedIndex(0);
        status=null; queryDirection=null; accountId=null; queryText="";
    }
    private void search() {
        LocalDate a=date(from),b=date(to);
        if(a.isAfter(b)) throw new BizException("开始日期不能晚于结束日期");
        startDate=a; endDate=b;
        status=filter.getSelectedIndex()==0?null:filter.getSelectedIndex()==1?BillStatus.EFFECTIVE:BillStatus.VOIDED;
        queryDirection=kind.getSelectedIndex()==0?null:kind.getSelectedIndex()==1?Direction.INCOME:Direction.EXPENSE;
        accountId=accountFilter.getSelectedIndex()<=0?null:((Account)accountFilter.getSelectedItem()).getId();
        queryText=keyword.getText();
        refresh();
    }
    @Override void refresh() {
        List<Account> accounts=s.accountService.listAll();
        Account selected=(Account)account.getSelectedItem();
        Account filtering=(Account)accountFilter.getSelectedItem();
        account.setModel(new DefaultComboBoxModel<>(accounts.toArray(new Account[0])));
        if(accounts.contains(selected)) account.setSelectedItem(selected);
        accountFilter.removeAllItems(); accountFilter.addItem(all);
        accounts.forEach(accountFilter::addItem);
        if(accounts.contains(filtering)) accountFilter.setSelectedItem(filtering);
        showBalance();
        List<Bill> bills=s.billService.query(me,startDate,endDate,queryDirection,status,queryText,accountId);
        LedgerTable.showBills(list,bills,bills.size());
        count.setText(bills.size()+" 笔");
        BigDecimal in=BigDecimal.ZERO,out=BigDecimal.ZERO;
        for(Bill bill:bills) if(bill.getStatus()==BillStatus.EFFECTIVE) {
            if(bill.getDirection()==Direction.INCOME) in=in.add(bill.getAmount()); else out=out.add(bill.getAmount());
        }
        totals.setText("已生效合计      收入  ¥ "+money(in)+"        支出  ¥ "+money(out)+"        净额  ¥ "+money(in.subtract(out)));
    }
}
