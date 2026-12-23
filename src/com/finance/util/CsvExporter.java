package com.finance.util;

import com.finance.service.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import static com.finance.util.OrderTime.show;

public final class CsvExporter {
    private CsvExporter() {}
    private static String escape(String s) {
        String value=Objects.toString(s,"");
        if (value.matches("(?s)^[\\s\\p{Z}\\uFEFF]*[=+@-].*") || value.matches("(?s)^[\\t\\r\\n].*"))
            value="'"+value;
        return "\""+value.replace("\"","\"\"")+"\"";
    }
    public static Path export(Path directory,List<OrderAdminView> rows) throws IOException {
        Path dir=Files.createDirectories(directory.toAbsolutePath().normalize());
        String stamp=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        Path temp=Files.createTempFile(dir,".orders-",".tmp");
        try {
            try (BufferedWriter out=Files.newBufferedWriter(temp)) {
                out.write("\uFEFF订单号,客户名称,订单类型,其他类型补充说明,订单约定金额,金额依据,合同或报价编号,金额录入时间,金额录入人,状态,下单时间,登记时间,接单人,接单时间,处理人,开始处理时间,结单时间,结单说明,拒单/取消原因,创建人,备注,结单人,拒单/取消人,拒单/取消时间\r\n");
                for (OrderAdminView v:rows) {
                    StringJoiner row=new StringJoiner(",");
                    for (String field:new String[]{v.id,v.customer,v.type.toString(),v.otherTypeDescription,
                            Objects.toString(v.amount,""),v.amountSourceType==null?v.amountBasis():v.amountSourceType.toString(),
                            v.amountSourceReference,v.amountRecordedAt==null?"":show(v.amountRecordedAt),v.amountRecordedBy,
                            v.status.toString(),show(v.orderTime),show(v.createdAt),
                            v.accepted==null?"":v.accepted.actor,v.accepted==null?"":show(v.accepted.time),
                            v.handler,v.started==null?"":show(v.started.time),v.closed==null?"":show(v.closed.time),
                            v.closed==null?"":v.closed.text,v.stopped==null?"":v.stopped.text,v.creator,v.remark,
                            v.closed==null?"":v.closed.actor,v.stopped==null?"":v.stopped.actor,
                            v.stopped==null?"":show(v.stopped.time)}) row.add(escape(field));
                    out.write(row+"\r\n");
                }
            }
            Path file=dir.resolve("orders-"+stamp+".csv");
            for (int n=2;Files.exists(file);n++) file=dir.resolve("orders-"+stamp+"-"+n+".csv");
            return Files.move(temp,file);
        } finally { Files.deleteIfExists(temp); }
    }
}
