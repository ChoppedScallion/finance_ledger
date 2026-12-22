package com.finance.service;

import com.finance.dao.OrderDao;
import com.finance.entity.Order;
import com.finance.exception.BizException;
import com.finance.util.*;
import com.finance.util.OrderTime.Range;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

public final class ReportService {
    private final UnitOfWork uow;
    private final OrderDao dao;
    private final Path export;
    public ReportService(UnitOfWork uow,OrderDao dao,Path export) {
        this.uow=uow; this.dao=dao; this.export=export;
    }
    private List<Order> between(List<Order> all,Range range) {
        if (range==null) throw new BizException("请指定统计区间");
        return all.stream().filter(o->range.includes(o.orderTime)).collect(Collectors.toList());
    }
    public OrderStats counts(Range range) {
        uow.requireMember();
        List<Order> all=dao.findAll();
        return new OrderStats(all,between(all,range));
    }
    public OrderReport previewReport(Range range) {
        String operator=uow.requireAdmin().getUsername();
        List<Order> all=dao.findAll(), rows=between(all,range);
        return new OrderReport(operator,range,new OrderStats(all,rows),rows);
    }
    public Path generateReport(Range range) {
        uow.requireAdmin();
        try { return HtmlReportExporter.write(previewReport(range),export.resolve("reports")); }
        catch (IOException e) { throw new BizException("报表保存失败，请检查目录和写入权限",e); }
    }
    public List<Path> generateImages(Range range) {
        OrderReport report=previewReport(range);
        try { return PngReportExporter.write(report,export.resolve("reports")); }
        catch (IOException e) { throw new BizException("图片报表保存失败，请检查目录和写入权限",e); }
    }
    public Path exportCsv() {
        uow.requireAdmin();
        try {
            return CsvExporter.export(export,dao.findAll().stream().map(OrderAdminView::new).collect(Collectors.toList()));
        } catch (IOException e) { throw new BizException("CSV 保存失败，请检查目录和写入权限",e); }
    }
}
