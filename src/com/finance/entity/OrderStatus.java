package com.finance.entity;

public enum OrderStatus {
    NEW("待接单"), ACCEPTED("已接单"), PROCESSING("处理中"), ON_HOLD("挂起中"),
    CLOSED("已结单"), REJECTED("已拒单"), CANCELLED("已取消");
    private final String label;
    OrderStatus(String label) { this.label = label; }
    @Override public String toString() { return label; }
    public boolean terminal() { return this == CLOSED || this == REJECTED || this == CANCELLED; }
    public boolean processing() { return this == PROCESSING || this == ON_HOLD; }
}
