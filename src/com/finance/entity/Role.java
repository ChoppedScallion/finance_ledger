package com.finance.entity;

/** 角色：管理员可以做所有事，普通用户只能操作自己的单据。 */
public enum Role {
    ADMIN("管理员"),
    USER("普通用户");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
