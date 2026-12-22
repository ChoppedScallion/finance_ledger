package com.finance.entity;

public enum Role {
    ADMIN("管理员"), CLERK("接单员"), HANDLER("处理员");
    private final String label;
    Role(String label) { this.label = label; }
    public String getLabel() { return label; }
}
