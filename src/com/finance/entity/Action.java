package com.finance.entity;

public enum Action {
    CREATE("登记订单"), ACCEPT("接单"), REJECT("拒单"), START("开始处理"),
    NOTE("添加处理记录"), CLOSE("结单"), HOLD("挂起"), RESUME("恢复"),
    CANCEL("取消订单"), PRICE("订单金额管理");
    private final String label;
    Action(String label) { this.label = label; }
    @Override public String toString() { return label; }
    public boolean needsText() {
        return this == REJECT || this == NOTE || this == CLOSE || this == HOLD || this == CANCEL;
    }
}
