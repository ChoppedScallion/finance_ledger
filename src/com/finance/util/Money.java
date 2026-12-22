package com.finance.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 金额约束工具：金额上限 99,999,999,999.99，最多两位小数，四舍五入到分。
 */
public final class Money {

    /** 单笔金额上限（约 999 亿）。 */
    public static final BigDecimal MAX = new BigDecimal("99999999999.99");
    /** 单笔金额下限（不含 0）。 */
    public static final BigDecimal MIN = new BigDecimal("0.01");

    private Money() {
    }

    /**
     * 规范化金额：四舍五入到两位小数，并校验范围。
     *
     * @throws IllegalArgumentException 超出 [0.01, 99,999,999,999.99]
     */
    public static BigDecimal normalize(BigDecimal raw) {
        if (raw == null) {
            throw new IllegalArgumentException("金额不能为空");
        }
        if (raw.compareTo(new BigDecimal("0.005")) < 0 || raw.compareTo(MAX.add(new BigDecimal("0.005"))) >= 0) {
            throw new IllegalArgumentException("金额四舍五入后应在 0.01 到 99,999,999,999.99 元之间");
        }
        BigDecimal v = raw.setScale(2, RoundingMode.HALF_UP);
        if (v.compareTo(MIN) < 0) {
            throw new IllegalArgumentException("金额必须大于 0");
        }
        if (v.compareTo(MAX) > 0) {
            throw new IllegalArgumentException("单笔金额不能超过 99,999,999,999.99");
        }
        return v;
    }
}
