package com.finance.service;

import com.finance.entity.OrderType;
import java.time.LocalDateTime;

public final class CreateOrder {
    public final String customer, otherTypeDescription, remark;
    public final OrderType type;
    public final LocalDateTime orderTime;

    public CreateOrder(String customer, OrderType type, String extra, LocalDateTime orderTime, String remark) {
        this.customer = customer;
        this.type = type;
        this.otherTypeDescription = extra;
        this.orderTime = orderTime;
        this.remark = remark;
    }
}
