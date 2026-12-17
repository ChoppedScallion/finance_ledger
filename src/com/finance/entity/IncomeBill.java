package com.finance.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 收入单：余额增加。 */
public class IncomeBill extends Bill {
    private static final long serialVersionUID = 1L;

    public IncomeBill() {
    }

    /** 短构造器：发生时间取当前时间，通过 this(...) 调用全参构造器。 */
    public IncomeBill(String id, BigDecimal amount, Account account, Category category,
                      String payer, String remark, String createdBy) {
        this(id, amount, LocalDateTime.now(), account, category, payer, remark, createdBy);
    }

    public IncomeBill(String id, BigDecimal amount, LocalDateTime occurredAt, Account account,
                      Category category, String payer, String remark, String createdBy) {
        super(id, amount, occurredAt, account, category, payer, remark, createdBy);
    }

    @Override
    public Direction getDirection() {
        return Direction.INCOME;
    }

    @Override
    public String getTypeName() {
        return "收入单";
    }

    @Override
    public String getCounterpart() {
        return "付款方:" + getPartner();
    }
}
