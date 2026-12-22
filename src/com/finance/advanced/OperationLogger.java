package com.finance.advanced;

import java.time.LocalDateTime;
import com.finance.util.OrderTime;

/** 只格式化日志，交由同一文件事务提交，避免异步追加与订单写盘脱节。 */
public final class OperationLogger {
    private OperationLogger() {}
    public static String line(String operator, String action) {
        return OrderTime.show(LocalDateTime.now()) + " | " + operator + " | " + action + "\n";
    }
}
