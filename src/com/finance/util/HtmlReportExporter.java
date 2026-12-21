package com.finance.util;

import com.finance.service.FinancialReport;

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

    public static Path write(FinancialReport report, Path directory) throws IOException {
        Path dir = Files.createDirectories(directory.toAbsolutePath().normalize());
        String name = "收支报表_" + report.from + "_" + report.to + "_" + STAMP.format(report.createdAt);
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
        return String.format(Locale.ROOT, "%,.2f", amount);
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
                .append("'>区间内没有已生效单据</td></tr>");
        out.append("</tbody></table></section>");
    }

    private static String render(FinancialReport r) {
        StringBuilder out = new StringBuilder();
        out.append("<!doctype html><html lang='zh-CN'><meta charset='utf-8'>")
                .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
                .append("<title>收支报表 · ").append(r.from).append(" 至 ").append(r.to)
                .append("</title><style>").append(CSS).append("</style><body><main>")
                .append("<header>财务收支记账系统<h1>收支报表</h1>")
                .append(r.from).append(" 至 ").append(r.to).append("　·　已生效单据 ")
                .append(r.billCount).append(" 笔　·　人民币元</header>")
                .append("<div class='metrics'>");
        metric(out, "收入合计", r.income, "income");
        metric(out, "支出合计", r.expense, "expense");
        metric(out, "区间净额", r.net, "net");
        out.append("</div><div class='pair'>");
        table(out, "分类构成", "方向", "分类", "金额", "方向内占比");
        for (FinancialReport.CategoryRow c : r.categories)
            row(out, c.direction.getLabel(), c.name, c.amount, c.percent.toPlainString() + "%");
        endTable(out, r.categories.isEmpty(), 4);
        table(out, "每月收支", "月份", "收入", "支出", "净额");
        for (FinancialReport.MonthRow m : r.months) row(out, m.month, m.income, m.expense, m.net);
        endTable(out, r.months.isEmpty(), 4);
        out.append("</div>");
        table(out, "大额单据 · 收入和支出各取前三笔", "方向", "排名", "单号", "日期", "往来方", "金额");
        for (FinancialReport.RankedBill b : r.largest)
            row(out, b.direction.getLabel(), b.rank, b.id, b.date, b.partner, b.amount);
        endTable(out, r.largest.isEmpty(), 6);
        out.append("<aside>生成时余额低于 ").append(FinancialReport.LOW_BALANCE)
                .append(" 元的账户　").append(r.lowAccounts.isEmpty() ? "无" : text(String.join("、", r.lowAccounts)))
                .append("</aside><footer>仅统计起止日期内的已生效单据，含首尾两天。月度仅列出有记录的月份。<br>")
                .append("生成人　").append(text(r.createdBy)).append("　　 生成时间　")
                .append(TIME.format(r.createdAt)).append("</footer></main></body></html>");
        return out.toString();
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
            + ".income{color:#007e69}.expense{color:#bd4231}.net{color:#4647cc}"
            + "table{width:100%;border-collapse:collapse;font-size:13px}th,td{text-align:left;padding:9px;border-bottom:1px solid #e8edf6}"
            + "th{background:#f3f5fc;color:#50607c}td:last-child,th:last-child,.pair :is(th,td):nth-child(n+3),"
            + ".pair section+section :is(th,td):nth-child(2){text-align:right}td.empty{text-align:center;color:#61708a}"
            + "footer{font-size:12px;color:#526281;margin:18px 0}tr,aside,.metrics{break-inside:avoid}"
            + "@media screen and (max-width:960px){.pair{display:block}main{padding:14px}strong{font-size:18px}}"
            + "@media screen and (max-width:600px){.metrics{display:block}th,td{padding:6px 3px;font-size:12px}.metrics strong{display:inline;margin-left:1em}}"
            + "@page{size:A4 portrait;margin:14mm}@media print{body{background:white;font-size:10pt}main{padding:0}"
            + "header{color:#18213d;background:white;padding:0 0 8px;border-bottom:2px solid #4647cc;border-radius:0}"
            + "h1{font-size:20pt;margin:0}.metrics div{padding:10px}strong{font-size:14pt}.pair{display:block}"
            + "h2{font-size:11pt;padding:8px}th,td{font-size:9pt;padding:5px 8px}section{padding:0;border:0}}";
}
