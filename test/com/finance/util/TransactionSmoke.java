package com.finance.util;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** 模拟订单文件和序号已替换，写日志之前出现 I/O 异常。 */
public final class TransactionSmoke {
    private TransactionSmoke() {}
    public static boolean verify(Path folder) throws IOException {
        Files.createDirectories(folder.resolve("orders"));
        Path serial=Files.writeString(folder.resolve("sequence.txt"),"0");
        Path log=Files.writeString(folder.resolve("operation.log"),"原日志");
        Path newOrder=folder.resolve("orders/O000001.txt");
        FileTransaction transaction=new FileTransaction(folder) {
            @Override void replace(Path file,byte[] data) throws IOException {
                if (file.equals(log)) throw new IOException("模拟日志写入失败");
                super.replace(file,data);
            }
        };
        Map<String,String> changes=new LinkedHashMap<>();
        changes.put("orders/O000001.txt","新订单");
        changes.put("sequence.txt","1");
        changes.put("operation.log","新日志");
        try { transaction.commit(changes); return false; }
        catch (IOException e) {
            return "模拟日志写入失败".equals(e.getMessage()) && e.getSuppressed().length==0
                    && !Files.exists(newOrder) && Files.readString(serial).equals("0")
                    && Files.readString(log).equals("原日志") && Files.notExists(folder.resolve(".pending"));
        }
    }
}
