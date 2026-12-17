package com.finance.util;

import com.finance.entity.Bill;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * CSV 导出工具。
 * 要点：① 写入 UTF-8 BOM，Excel 才能正确识别中文；② 字段含逗号、引号、换行时加双引号转义。
 */
public final class CsvExporter {

    /** UTF-8 的字节顺序标记（BOM）。 */
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private static final String HEADER = "单据编号,类型,时间,账户,分类,金额,往来方,备注,账户余额,状态";

    private CsvExporter() {
    }

    /**
     * 导出单据列表。
     * try-with-resources 自动关闭流，即使中途抛异常也不会泄露文件句柄。
     */
    public static void export(Path file, List<Bill> bills) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (OutputStream os = Files.newOutputStream(file);
             BufferedWriter writer = new BufferedWriter(
                     new OutputStreamWriter(os, StandardCharsets.UTF_8))) {
            os.write(UTF8_BOM);          // 必须在 writer 写任何内容之前写入
            writer.write(HEADER);
            writer.newLine();
            for (Bill b : bills) {
                writer.write(String.join(",",
                        escape(b.getId()),
                        escape(b.getTypeName()),
                        escape(b.getOccurredAt().toString()),
                        escape(b.getAccountName()),
                        escape(b.getCategoryName()),
                        b.getAmount().toPlainString(),
                        escape(b.getPartner()),
                        escape(b.getRemark()),
                        b.getBalanceAfter() == null ? "" : b.getBalanceAfter().toPlainString(),
                        escape(b.getStatus().getLabel())));
                writer.newLine();
            }
        }
    }

    /**
     * CSV 转义：
     * ① 防公式注入——字段以 = + - @ 制表符 回车 开头时前置单引号，Excel 就不会当公式执行；
     * ② 含有 , " 或换行时，整体用双引号包住，内部的 " 变成 ""。
     */
    static String escape(String s) {
        if (s == null) {
            return "";
        }
        String v = s.replace("\"", "\"\"");
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v + "\"";
        }
        return v;
    }
}
