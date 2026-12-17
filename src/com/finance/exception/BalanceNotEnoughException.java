package com.finance.exception;

import java.math.BigDecimal;

/** 余额不足：支出金额超过账户当前余额时抛出，并告诉用户差多少。 */
public class BalanceNotEnoughException extends BizException {
    private static final long serialVersionUID = 1L;

    public BalanceNotEnoughException(String accountName, BigDecimal current, BigDecimal needed) {
        super(String.format("账户「%s」余额不足：当前 %s，需要 %s",
                accountName, current.toPlainString(), needed.toPlainString()));
    }
}
