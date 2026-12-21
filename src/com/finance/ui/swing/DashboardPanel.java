package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import com.finance.entity.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import static com.finance.ui.swing.Theme.*;
import java.util.*;

final class DashboardPanel extends MainFrame.Page {
    private final Services s;
    private final User me;
    private final JLabel balance=figure(PAPER),income=figure(PLUS),expense=figure(MINUS),net=figure(INK);
    private final JLabel period=sub(""),alerts=sub("");
    private final LedgerTable<Bill> recent=LedgerTable.bills();
    private final Trend trend=new Trend();
    private final JPanel accounts=panel(new BorderLayout());

    DashboardPanel(MainFrame f,Services services,User user) {
        s=services; me=user;
        JPanel hero=Artwork.banner();
        hero.add(stack(4,label("账户总余额  /  元",13,new Color(0xE1E2FF),false),balance));
        JPanel stats=row(hero,metric("本月收入",income),metric("本月支出",expense),metric("本月净额",net));
        JPanel head=across(inline(title("资金概览"),period),
                inline(button("记支出",null,()->f.entry(Direction.EXPENSE)),button("＋ 记收入",ACCENT,()->f.entry(Direction.INCOME))));
        JPanel chart=surface();
        chart.add(across(heading("近六个月收支"),inline(label("收入",12,PLUS,true),label("支出",12,MINUS,true))),BorderLayout.NORTH);
        chart.add(trend);
        JPanel side=surface();
        side.add(across(heading("账户分布"),button("全部账户",null,()->f.showPage("公司账户"))),BorderLayout.NORTH);
        side.add(accounts);
        side.add(alerts,BorderLayout.SOUTH);
        JPanel mid=panel(new BorderLayout(14,0));
        side.setPreferredSize(new Dimension(320,245));
        mid.add(chart); mid.add(side,BorderLayout.EAST);
        add(stack(16,head,stats,mid),BorderLayout.NORTH);
        JPanel lower=surface();
        lower.add(across(heading("最近单据"),button("进入记账",null,()->f.showPage("收支记账"))),BorderLayout.NORTH);
        lower.add(recent);
        add(lower);
    }
    void refresh() {
        LocalDate now=LocalDate.now(),start=now.withDayOfMonth(1);
        period.setText(now.format(DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日")));
        BigDecimal total=s.reportService.totalBalance();
        balance.setText("¥ "+money(total));
        Map<Direction,BigDecimal> sum=s.reportService.summaryByDirection(start,now);
        BigDecimal in=sum.getOrDefault(Direction.INCOME,BigDecimal.ZERO);
        BigDecimal out=sum.getOrDefault(Direction.EXPENSE,BigDecimal.ZERO);
        income.setText("¥ "+money(in)); expense.setText("¥ "+money(out)); net.setText("¥ "+money(in.subtract(out)));
        LocalDate first=start.minusMonths(5);
        trend.update(first,s.reportService.monthly(first,now,Direction.INCOME),s.reportService.monthly(first,now,Direction.EXPENSE));
        List<Account> items=s.accountService.listAll();
        items.sort(Comparator.comparing(Account::getBalance).reversed());
        List<Component> bars=new ArrayList<>();
        for(Account a:items.subList(0,Math.min(3,items.size()))) {
            double part=total.signum()==0?0:a.getBalance().doubleValue()/total.doubleValue();
            JPanel bar=panel(new BorderLayout());
            bar.setPreferredSize(new Dimension(60,6));
            bar.add(new JComponent(){
                protected void paintComponent(Graphics g){
                    Graphics2D p=pen(g);
                    p.setColor(SOFT);p.fillRoundRect(0,0,getWidth(),6,6,6);
                    p.setColor(ACCENT);p.fillRoundRect(0,0,(int)(getWidth()*part),6,6,6);
                    p.dispose();
                }
            });
            bars.add(stack(6,across(sub(a.getName()),label("¥ "+money(a.getBalance()),13,INK,true)),bar));
        }
        accounts.removeAll();
        accounts.add(stack(13,bars.toArray(new Component[0])),BorderLayout.NORTH);
        int n=s.reportService.lowBalanceAccounts(LOW).size();
        alerts.setText("共 "+items.size()+" 个账户    ·    "+n+" 个余额低于 500 元");
        alerts.setForeground(n==0?MUTED:MINUS);
        LedgerTable.showBills(recent,s.billService.query(me,LocalDate.MIN,LocalDate.MAX,null),8);
        revalidate(); repaint();
    }

    private static final class Trend extends JComponent {
        private final double[][] data=new double[6][2];
        private LocalDate first=LocalDate.now();
        private double max;
        Trend(){ setPreferredSize(new Dimension(340,170)); setMinimumSize(new Dimension(210,160)); }
        void update(LocalDate start,Map<YearMonth,BigDecimal> in,Map<YearMonth,BigDecimal> out) {
            first=start; max=0;
            for(int i=0;i<6;i++){
                YearMonth m=YearMonth.from(first.plusMonths(i));
                data[i][0]=in.getOrDefault(m,BigDecimal.ZERO).doubleValue();
                data[i][1]=out.getOrDefault(m,BigDecimal.ZERO).doubleValue();
                max=Math.max(max,Math.max(data[i][0],data[i][1]));
            }
            repaint();
        }
        protected void paintComponent(Graphics g) {
            Graphics2D p=pen(g);
            int base=getHeight()-24,h=base-16;
            p.setFont(font(11,false));
            int start=14+p.getFontMetrics().stringWidth(money(BigDecimal.valueOf(max)));
            int step=(getWidth()-start)/6;
            for(int i=0;i<=3;i++){
                int y=base-h*i/3;
                p.setColor(LINE); p.drawLine(start,y,getWidth(),y);
                p.setColor(MUTED);
                if(max>0) p.drawString(money(BigDecimal.valueOf(max*i/3)),0,y+4);
            }
            for(int i=0;i<6;i++){
                int x=start+step*i+step/2, width=Math.min(22,Math.max(4,step/4));
                for(int j=0;j<2;j++){
                    if(data[i][j]<=0) continue;
                    int height=Math.max(2,(int)(h*data[i][j]/max));
                    p.setColor(j==0?new Color(0x12B79B):new Color(0xF0755C));
                    p.fillRoundRect(j==0?x-width-2:x+2,base-height,width,height,7,7);
                }
                p.setColor(MUTED);
                p.drawString(first.plusMonths(i).getMonthValue()+"月",x-10,base+18);
            }
            if(max==0) p.drawString("近六个月暂无生效单据",getWidth()/2-55,base/2);
            p.dispose();
        }
    }
}
