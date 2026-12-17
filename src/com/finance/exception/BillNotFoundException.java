package com.finance.exception;

/** 单据不存在。 */
public class BillNotFoundException extends BizException {
    private static final long serialVersionUID = 1L;

    public BillNotFoundException(String billId) {
        super("单据不存在：" + billId);
    }
}
