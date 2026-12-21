package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import com.finance.entity.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import static com.finance.ui.swing.Theme.*;

final class AccountsPanel extends MainFrame.Page {
    private final Services s;
    private final User me;
    private final LedgerTable<Account> table=new LedgerTable<>("账户编号","账户名称","期初余额","当前余额","余额状态");
    private final JLabel balance=figure(ACCENT),size=figure(INK),low=figure(MINUS);
    AccountsPanel(Services services,User user) {
        s=services;me=user;
        JPanel header=across(title("公司账户"),me.getRole()==Role.ADMIN?button("＋ 新增账户",ACCENT,this::create):sub("只读"));
        add(stack(16,header,row(metric("账户总余额",balance),metric("账户数量",size),metric("低余额账户",low))),BorderLayout.NORTH);
        JPanel card=surface();
        card.add(across(heading("账户明细"),sub("低余额提醒线   ¥ 500.00")),BorderLayout.NORTH);
        card.add(table);
        JPanel content=panel(new BorderLayout());
        content.add(card,BorderLayout.NORTH);
        add(content);
    }
    private void create() {
        JTextField name=field(""),amount=field("0.00");
        dialog(this,"新增公司账户",stack(16,block("账户名称",name),block("期初余额（元）",amount)),"创建账户",()->{
            s.accountService.createAccount(me,name.getText(),number(amount));
            refresh();
        });
    }
    void refresh() {
        table.clear();
        List<Account> items=s.accountService.listAll();
        table.setPreferredSize(new Dimension(300,36+38*Math.min(11,Math.max(3,items.size()))));
        for(Account a:items) table.addRow(a,a.getId(),a.getName(),a.getInitialBalance(),a.getBalance(),
                a.getBalance().compareTo(LOW)<0?"偏低":"正常");
        balance.setText("¥ "+money(s.reportService.totalBalance()));
        size.setText(String.valueOf(items.size()));
        int alerts=s.reportService.lowBalanceAccounts(LOW).size();
        low.setForeground(alerts==0?PLUS:MINUS);
        low.setText(String.valueOf(alerts));
        revalidate();
    }
}
