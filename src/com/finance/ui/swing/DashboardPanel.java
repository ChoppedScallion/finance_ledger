package com.finance.ui.swing;

import com.finance.entity.*;
import com.finance.service.*;
import com.finance.util.OrderTime.Range;
import javax.swing.*;
import java.awt.*;
import java.time.*;
import static com.finance.ui.swing.Theme.*;

final class DashboardPanel extends MainFrame.Page {
    private final Services s;
    private final LedgerTable<String> recent;
    private final JPanel cards=panel(new BorderLayout());
    private final Trend trend=new Trend();
    private final boolean admin;
    DashboardPanel(MainFrame frame, Services services,User me) {
        s=services; admin=me.getRole()==Role.ADMIN;
        recent=OrdersPanel.orderTable(me.getRole());
        recent.onOpen(()->OrdersPanel.showDetail(this,s,recent.selected(),this::refresh));
        JPanel head=across(title("订单概览"),button("进入订单管理",ACCENT,()->frame.showPage("订单管理")));
        JPanel chart=surface();
        chart.add(across(heading("近六个月订单趋势  ·  按下单月份"),
                inline(label("新登记订单",13,ACCENT,true),label("其中已结单",13,PLUS,true))),BorderLayout.NORTH);
        chart.add(trend);
        add(stack(14,head,cards,chart),BorderLayout.NORTH);
        JPanel lower=surface();
        lower.add(across(heading("最近订单"),sub("按登记时间倒序  ·  最近 8 单")),BorderLayout.NORTH);
        lower.add(recent); add(lower);
    }
    private JPanel card(String name,Object n,Color color) {
        JLabel value=figure(color);
        value.setText(n.toString());
        if (color!=PAPER) return metric(name,value);
        JPanel banner=Artwork.banner();
        banner.add(stack(4,label(name,13,PAPER,false),value));
        return banner;
    }
    void refresh() {
        LocalDate today=LocalDate.now(), first=today.withDayOfMonth(1);
        Range month=new Range(first,today);
        OrderStats c=s.reportService.counts(month);
        JPanel current=row(card("当前待接单",c.waiting,PAPER),card("当前已接单",c.accepted,INK),
                card("当前处理中（含挂起）",c.processing,INK));
        JPanel period=row(card("本月登记订单",c.total,ACCENT),card("其中已结单",c.closed,PLUS),card("结单率",c.rate(),INK));
        cards.removeAll();
        if (admin) {
            OrderReport r=s.reportService.previewReport(month);
            cards.add(stack(10,current,period,row(card("本月登记订单约定金额合计",money(r.total),INK),
                    card("其中已结单约定金额合计",money(r.closed),PLUS),card("本月未填金额订单",r.missing,INK))));
        } else cards.add(stack(10,current,period));
        trend.update(first.minusMonths(5),s.reportService.counts(new Range(first.minusMonths(5),today)));
        OrdersPanel.showRows(recent,s.orders.query(null,null,null,null,null),8);
        revalidate(); repaint();
    }
    private static final class Trend extends JComponent {
        private final int[][] data=new int[6][2];
        private LocalDate first;
        private int max;
        Trend(){ setPreferredSize(new Dimension(340,145)); }
        void update(LocalDate start,OrderStats stats) {
            first=start; max=0;
            for (int i=0;i<6;i++) {
                OrderStats.Group g=stats.months.get(YearMonth.from(start.plusMonths(i)));
                data[i][0]=g==null?0:g.total; data[i][1]=g==null?0:g.closed;
                max=Math.max(max,data[i][0]);
            }
            repaint();
        }
        protected void paintComponent(Graphics g) {
            if (first==null) return;
            Graphics2D p=pen(g);
            int base=getHeight()-24,h=base-16,step=(getWidth()-44)/6;
            p.setFont(font(12,false));
            int unit=Math.max(1,(max+2)/3);
            for (int i=0;i<=3;i++) {
                int y=base-h*i/3;
                p.setColor(LINE);p.drawLine(40,y,getWidth(),y);
                p.setColor(MUTED);p.drawString(""+(unit*i),0,y+4);
            }
            for (int i=0;i<6;i++) {
                int x=40+step*i+step/2,w=Math.min(25,step/4);
                for (int j=0;j<2;j++) {
                    int n=data[i][j]; if (n==0) continue;
                    int height=Math.max(2,(int)(h*(double)n/(3*unit)));
                    p.setColor(j==0?ACCENT:PLUS);
                    p.fillRoundRect(j==0?x-w-2:x+2,base-height,w,height,7,7);
                    p.drawString(""+n,j==0?x-w:x+4,base-height-3);
                }
                p.setColor(MUTED);p.drawString(first.plusMonths(i).getMonthValue()+"月",x-10,base+18);
            }
            if (max==0) {
                p.setColor(PAPER);p.fillRect(getWidth()/2-60,base/2-13,120,20);
                p.setColor(MUTED);p.drawString("近六个月暂无订单",getWidth()/2-50,base/2);
            }
            p.dispose();
        }
    }
}
