package com.finance.entity;

public enum OrderType {
    NORMAL("普通订单"), URGENT("加急订单"), CUSTOM("定制订单"), OTHER("其他");
    private final String label;
    OrderType(String label) { this.label = label; }
    @Override public String toString() { return label; }
}
