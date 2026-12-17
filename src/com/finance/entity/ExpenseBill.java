package com.finance.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 支出单：余额减少。 */
public class ExpenseBill extends Bill {
    private static final long serialVersionUID = 1L;

    public ExpenseBill() {
    }

    public ExpenseBill(String id, BigDecimal amount, Account account, Category category,
                       String payee, String remark, String createdBy) {
        this(id, amount, LocalDateTime.now(), account, category, payee, remark, createdBy);
    }

    public ExpenseBill(String id, BigDecimal amount, LocalDateTime occurredAt, Account account,
                       Category category, String payee, String remark, String createdBy) {
        super(id, amount, occurredAt, account, category, payee, remark, createdBy);
    }

    @Override
    public Direction getDirection() {
        return Direction.EXPENSE;
    }

    @Override
    public String getTypeName() {
        return "支出单";
    }

    @Override
    public String getCounterpart() {
        return "收款方:" + getPartner();
    }
}
