package com.finance.dao;

import com.finance.entity.*;
import java.util.*;

public final class DataStore {
    private final Map<String,User> users = new LinkedHashMap<>();
    private final Map<String,Order> orders = new LinkedHashMap<>();
    private boolean dirty;
    public Map<String,User> getUsers() { return users; }
    public Map<String,Order> getOrders() { return orders; }
    // 永不删单。加载时逐号验证连续性，序号文件与订单一并提交。
    public String nextOrderId() { return id(orders.size() + 1L); }
    public static String id(long n) { return String.format(Locale.ROOT,"O%06d", n); }
    public void markDirty() { dirty = true; }
    public void clearDirty() { dirty = false; }
    public boolean isDirty() { return dirty; }
}
