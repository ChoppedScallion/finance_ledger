package com.finance.ui.swing;

import com.finance.entity.User;
import com.finance.exception.BizException;
import com.finance.service.FinancialReport;
import com.finance.service.ReportService;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

import static com.finance.ui.swing.Theme.*;

final class ReportsPanel extends MainFrame.Page {
    private final ReportService report;
    private final User me;
    private LocalDate end=LocalDate.now(),start=end.withDayOfMonth(1);
    private final JTextField from=field(start.toString()),to=field(end.toString());
    private final JLabel income=figure(PLUS),expense=figure(MINUS),net=figure(ACCENT),alert=sub("");
    private final JLabel status=sub("");
    private final JButton open=button("打开报表",null,this::openFile);
    private Path savedFile;
    private final LedgerTable<YearMonth> monthly=new LedgerTable<>("月份","收入","支出","净额");
    private final LedgerTable<String> categories=new LedgerTable<>("方向","分类","金额","方向内占比");
    private final LedgerTable<String> largest=new LedgerTable<>("方向","排名","单号","日期","往来方","金额");

    ReportsPanel(Services s,User user) {
        report=s.reportService; me=user;
        JPanel bar=across(title("收支报表"),inline(sub("统计区间"),from,sub("至"),to,
                button("生成报表",ACCENT,this::generate)));
        open.setVisible(false);
        JPanel top=row(metric("收入合计",income),metric("支出合计",expense),metric("区间净额",net));
        JPanel a=surface(), b=surface(), c=surface();
        a.add(heading("分类构成"),BorderLayout.NORTH); a.add(categories);
        b.add(heading("每月收支"),BorderLayout.NORTH); b.add(monthly);
        c.add(across(heading("大额单据"),sub("区间内收入、支出各取前三笔")),BorderLayout.NORTH);
        c.add(largest);
        largest.setPreferredSize(new Dimension(300,212));
        categories.setPreferredSize(new Dimension(300,202));
        monthly.setPreferredSize(new Dimension(300,202));
        largest.onOpen(()->LedgerTable.details(this,report.reportBill(me,largest.selected())));
        c.add(alert,BorderLayout.SOUTH);
        add(stack(16,stack(6,bar,across(status,open)),top,row(a,b)),BorderLayout.NORTH);
        add(c);
    }

    @Override void refresh() {
        render(report.previewReport(me,start,end),null);
    }

    private void generate() {
        ReportService.GeneratedReport result=report.generateReport(me,date(from),date(to));
        render(result.report,result.file);
    }

    private void render(FinancialReport r, Path file) {
        start=r.from; end=r.to;
        from.setText(start.toString()); to.setText(end.toString());
        savedFile=file;
        String period=start+" 至 "+end+"    "+(r.billCount==0?"暂无已生效单据":"已生效 "+r.billCount+" 笔");
        status.setText(file==null?"预览    "+period:period+"    "+r.createdAt.format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                +" 已保存至 export/reports/");
        status.setForeground(file==null?MUTED:PLUS);
        status.setToolTipText(file==null?null:file.toString());
        open.setVisible(file!=null);
        open.setToolTipText(status.getToolTipText());
        income.setText("¥ "+money(r.income)); expense.setText("¥ "+money(r.expense)); net.setText("¥ "+money(r.net));
        categories.clear(); largest.clear(); monthly.clear();
        for(FinancialReport.CategoryRow c:r.categories)
            categories.addRow(c.name,c.direction.getLabel(),c.name,c.amount,c.percent.toPlainString()+"%");
        for(FinancialReport.MonthRow m:r.months)
            monthly.addRow(m.month,m.month,m.income,m.expense,m.net);
        for(FinancialReport.RankedBill b:r.largest)
            largest.addRow(b.id,b.direction.getLabel(),b.rank,b.id,b.date,b.partner,b.amount);
        String threshold=FinancialReport.LOW_BALANCE+" 元";
        alert.setText(r.lowAccounts.isEmpty()?"当前没有低于 "+threshold+" 的账户":
                "当前余额低于 "+threshold+"    "+String.join("、",r.lowAccounts));
        alert.setToolTipText(alert.getText());
    }

    private void openFile() {
        if(savedFile==null) return;
        try {
            Desktop.getDesktop().open(savedFile.toFile());
        } catch (IOException | UnsupportedOperationException | SecurityException | IllegalArgumentException ex) {
            throw new BizException("无法自动打开，请用浏览器打开以下文件或重新生成。\n"+savedFile,ex);
        }
    }
}
