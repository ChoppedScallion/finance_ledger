package com.finance.util;

import com.finance.service.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** 独立的离线报表，不引用外部脚本、字体和图片。 */
public final class HtmlReportExporter {
    private HtmlReportExporter() {}

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");

    public static Path write(OrderReport report, Path directory) throws IOException {
        Path dir = Files.createDirectories(directory.toAbsolutePath().normalize());
        String name = "订单报表_" + report.range.first + "_" + report.range.last + "_" + STAMP.format(report.createdAt);
        Path temp = Files.createTempFile(dir, ".report-", ".tmp");
        try {
            Files.writeString(temp, render(report), StandardCharsets.UTF_8);
            // 不覆盖已有文件，即使短时间内重复生成相同区间。
            Path file = dir.resolve(name + ".html");
            for (int n = 2; Files.exists(file); n++) file = dir.resolve(name + "_" + n + ".html");
            return Files.move(temp, file);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static String text(Object value) {
        if (value == null) return "—";
        return value.toString().replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String money(BigDecimal amount) {
        return String.format(Locale.ROOT, "%.2f", amount);
    }

    private static void metric(StringBuilder out, String title, BigDecimal amount, String style) {
        out.append("<div>").append(title).append("<strong class='").append(style)
                .append("'>¥ ").append(money(amount)).append("</strong></div>");
    }

    private static void table(StringBuilder out, String title, String... labels) {
        out.append("<section><h2>").append(title).append("</h2><table><thead><tr>");
        for (String label : labels) out.append("<th>").append(label).append("</th>");
        out.append("</tr></thead><tbody>");
    }

    private static void row(StringBuilder out, Object... values) {
        out.append("<tr>");
        for (Object value : values) {
            out.append("<td>").append(value instanceof BigDecimal ? money((BigDecimal)value) : text(value))
                    .append("</td>");
        }
        out.append("</tr>");
    }

    private static void endTable(StringBuilder out, boolean empty, int columns) {
        if (empty) out.append("<tr><td class='empty' colspan='").append(columns)
                .append("'>区间内没有订单</td></tr>");
        out.append("</tbody></table></section>");
    }

    private static String render(OrderReport r) {
        OrderStats c=r.stats;
        StringBuilder out=new StringBuilder();
        out.append("<!doctype html><html lang='zh-CN'><meta charset='utf-8'>")
                .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
                .append("<title>订单报表</title><style>").append(CSS).append("</style><body><main>")
                .append("<header>订单管理系统<h1>订单报表</h1>")
                .append(r.range.first).append(" 至 ").append(r.range.last)
                .append("　·　登记 ").append(c.total).append(" 单　·　其中已结单 ").append(c.closed)
                .append(" 单<br>").append(OrderReport.RULE).append("</header><div class='metrics'>");
        metric(out,"区间登记订单约定金额合计",r.total,"rate");
        metric(out,"区间登记订单中已结单约定金额合计",r.closed,"complete");
        out.append("<div>结单率<strong>").append(c.rate()).append("</strong></div></div><aside>")
                .append(r.missingText()).append(" 处理中含挂起订单。</aside><div class='pair'>");
        table(out,"当前状态","区间订单状态","数量");
        c.states.forEach((k,v)->row(out,k,v));
        endTable(out,false,2);
        table(out,"订单类型","类型","数量","约定金额");
        r.types.forEach((k,v)->row(out,k,c.types.get(k),v));
        endTable(out,false,3);
        table(out,"处理人","姓名","处理中","已结单");
        c.handlers.forEach((k,v)->row(out,k,v.processing,v.closed));
        endTable(out,c.handlers.isEmpty(),3);
        table(out,"月度趋势","下单月份","新登记订单","其中已结单");
        c.months.forEach((k,v)->row(out,k,v.total,v.closed));
        endTable(out,c.months.isEmpty(),3);
        out.append("</div>");
        table(out,"大额订单排行 · 前十单","订单号","客户名称","约定金额","当前状态");
        for (OrderAdminView v:r.largest) row(out,v.id,v.customer,v.amount,v.status);
        endTable(out,r.largest.isEmpty(),4);
        table(out,"订单明细","订单号","客户","类型及补充说明","下单时间 / 登记时间","备注及处理记录","状态","约定金额","金额依据及编号");
        for (OrderAdminView v:r.rows) {
            StringBuilder notes=new StringBuilder(v.remark);
            v.records.forEach(e->notes.append("\n").append(TIME.format(e.time)).append(" ").append(e.actor).append("  ").append(e.text));
            row(out,v.id,v.customer,v.type+"\n"+v.otherTypeDescription,TIME.format(v.orderTime)+"\n"+TIME.format(v.createdAt),
                    notes,v.status,v.amount,v.amountBasis());
        }
        endTable(out,r.rows.isEmpty(),8);
        return out.append("<footer>生成人　").append(text(r.operator)).append("　生成时间　")
                .append(TIME.format(r.createdAt)).append("</footer></main></body></html>").toString();
    }

    private static final String CSS =
            "*{box-sizing:border-box}body{margin:0;background:#f2f5fc;color:#18213d;font:14px/1.6 'Microsoft YaHei',sans-serif;"
            + "font-variant-numeric:tabular-nums;overflow-wrap:anywhere}main{max-width:1120px;margin:auto;padding:32px}"
            + "header{padding:24px 30px;border-radius:18px;color:white;background:linear-gradient(115deg,#302e87,#5355e9)}"
            + "h1{font-size:32px;margin:10px 0 0}h2{font-size:16px;margin:0;padding:15px 12px;break-after:avoid}"
            + ".metrics,.pair{display:grid;gap:16px;grid-template-columns:repeat(3,minmax(0,1fr))}"
            + ".pair{grid-template-columns:repeat(2,minmax(0,1fr));align-items:start}"
            + "section,.metrics div,aside{background:white;border:1px solid #dee4f2;border-radius:14px;margin-top:16px;padding:0 8px 10px}"
            + ".metrics div,aside{padding:16px 20px;color:#526281}strong{display:block;font-size:24px}"
            + ".complete{color:#007e69}.all{color:#bd4231}.rate{color:#4647cc}"
            + "table{width:100%;border-collapse:collapse;font-size:13px}th,td{text-align:left;padding:9px;border-bottom:1px solid #e8edf6}"
            + "td{white-space:pre-wrap}th{background:#f3f5fc;color:#50607c}td:last-child,th:last-child,.pair :is(th,td):nth-child(n+3),"
            + ".pair section+section :is(th,td):nth-child(2){text-align:right}td.empty{text-align:center;color:#61708a}"
            + "footer{font-size:12px;color:#526281;margin:18px 0}tr,aside,.metrics{break-inside:avoid}"
            + "@media screen and (max-width:960px){.pair{display:block}main{padding:14px}strong{font-size:18px}}"
            + "@media screen and (max-width:600px){.metrics{display:block}th,td{padding:6px 3px;font-size:12px}.metrics strong{display:inline;margin-left:1em}}"
            + "@page{size:A4 portrait;margin:14mm}@media print{body{background:white;font-size:10pt}main{padding:0}"
            + "header{color:#18213d;background:white;padding:0 0 8px;border-bottom:2px solid #4647cc;border-radius:0}"
            + "h1{font-size:20pt;margin:0}.metrics div{padding:10px}strong{font-size:14pt}.pair{display:block}"
            + "h2{font-size:11pt;padding:8px}th,td{font-size:9pt;padding:5px 8px}section{padding:0;border:0}}";
}
