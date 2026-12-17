package com.finance.entity;

/** 方向：收入使余额增加，支出使余额减少。 */
public enum Direction {
    INCOME("收入"),
    EXPENSE("支出");

    private final String label;

    Direction(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
