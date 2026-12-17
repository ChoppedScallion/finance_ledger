package com.finance.entity;

/** 单据状态：录入即 EFFECTIVE，作废后变为 VOIDED（单据保留，便于追溯）。 */
public enum BillStatus {
    EFFECTIVE("已生效"),
    VOIDED("已作废");

    private final String label;

    BillStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
