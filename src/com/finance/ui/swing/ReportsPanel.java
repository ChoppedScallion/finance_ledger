package com.finance.ui.swing;

import com.finance.entity.User;
import com.finance.service.*;
import com.finance.util.OrderTime.Range;
import java.awt.*;
import java.time.*;
import java.nio.file.Path;
import javax.swing.*;
import static com.finance.ui.swing.Theme.*;

final class ReportsPanel extends MainFrame.Page {
    private final Services services;
    private final JTextField from=field(LocalDate.now().withDayOfMonth(1).toString()),to=field(LocalDate.now().toString());
    private final JLabel status=sub("");
    private final JPanel totals=panel(new BorderLayout());
    private final LedgerTable<String> states=new LedgerTable<>("状态","订单数量");
    private final LedgerTable<String> types=new LedgerTable<>("订单类型","订单数量","约定金额");
    private final LedgerTable<String> handlers=new LedgerTable<>("处理人","处理中（含挂起）","已结单");
    private final LedgerTable<String> months=new LedgerTable<>("下单月份","新登记订单","其中已结单");
    private final LedgerTable<String> top=new LedgerTable<>("订单号","客户","约定金额","当前状态");
    private Range period=new Range(LocalDate.now().withDayOfMonth(1),LocalDate.now());

    ReportsPanel(Services s,User me) {
        services=s;
        JPanel bar=across(title("订单报表"),inline(from,sub("至"),to,
                button("预览",null,this::preview),button("导出 HTML",null,this::generate),
                button("导出 PNG",ACCENT,this::images)));
        top.onOpen(()->OrdersPanel.showDetail(this,s,top.selected(),this::refresh));
        states.setPreferredSize(new Dimension(320,270));
        add(stack(14,bar,sub(OrderReport.RULE),status,totals,
                row(section("区间状态  ·  处理中含挂起",states),section("订单类型",types)),
                row(section("处理人",handlers),section("按月统计",months)),
                section("大额订单排行  ·  前十单",top)),BorderLayout.NORTH);
    }
    private JPanel section(String name,JPanel table) {
        JPanel p=surface();p.add(heading(name),BorderLayout.NORTH);p.add(table);return p;
    }
    private JPanel value(String name,String text) {
        JLabel label=figure(ACCENT); label.setText(text); return metric(name,label);
    }
    private void preview() { period=new Range(date(from),date(to)); refresh(); }
    private void images() {
        preview();
        var pages=services.reportService.generateImages(period);
        Path folder=pages.get(0).getParent();
        status.setText("已导出 "+pages.size()+" 页 PNG    "+folder.getFileName());
        status.setToolTipText(folder.toString());
        try { Desktop.getDesktop().open((pages.size()==1?pages.get(0):folder).toFile()); }
        catch (Exception e) { info(this,"图片报表已保存至\n"+folder); }
    }
    private void generate() {
        preview();
        Path file=services.reportService.generateReport(period);
        status.setText("已保存至 "+file.getFileName()+"    "+status.getText());
        status.setToolTipText(file.toString());
        try { Desktop.getDesktop().open(file.toFile()); }
        catch (Exception e) { info(this,"已保存，请用浏览器打开\n"+file); }
    }
    void refresh() {
        OrderReport r=services.reportService.previewReport(period);
        from.setText(period.first.toString()); to.setText(period.last.toString());
        OrderStats c=r.stats;
        status.setText("预览    "+period.first+" 至 "+period.last+"    "+r.missingText());
        status.setToolTipText(null);
        totals.removeAll();
        totals.add(row(value("登记订单",String.valueOf(c.total)),value("结单率",c.rate()),
                value("区间订单约定金额合计",money(r.total)),value("其中已结单约定金额合计",money(r.closed))));
        states.clear();types.clear();handlers.clear();months.clear();top.clear();
        c.states.forEach((k,n)->states.addRow(k.name(),k.toString(),n));
        c.types.forEach((k,n)->types.addRow(k.name(),k.toString(),n,r.types.get(k)));
        c.handlers.forEach((k,v)->handlers.addRow(k,k,v.processing,v.closed));
        c.months.forEach((k,v)->months.addRow(k.toString(),k.toString(),v.total,v.closed));
        r.largest.forEach(v->top.addRow(v.id,v.id,v.customer,v.amount,v.status.toString()));
        revalidate(); repaint();
    }
}
