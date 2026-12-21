package com.finance.service;

import com.finance.exception.BizException;
import com.finance.util.Money;
import java.math.BigDecimal;
import java.time.LocalDate;

final class LedgerRules {
    private LedgerRules() {}

    static void dates(LocalDate start, LocalDate end) {
        if (start == null || end == null || start.isAfter(end)) {
            throw new BizException("请填写完整日期，开始日期不能晚于结束日期");
        }
    }

    static void text(String value, boolean column) {
        if (value == null) return;
        if (value.contains("\n") || value.contains("\r") || (column && value.contains("|"))) {
            throw new BizException(column ? "名称不能包含换行或竖线" : "文本不能包含换行");
        }
    }

    static BigDecimal amount(BigDecimal value, boolean opening) {
        if (opening && value != null && value.signum() == 0) return new BigDecimal("0.00");
        try {
            return Money.normalize(value);
        } catch (IllegalArgumentException e) {
            throw new BizException(e.getMessage(), e);
        }
    }
}
