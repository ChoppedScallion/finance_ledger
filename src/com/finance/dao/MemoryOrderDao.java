package com.finance.dao;

import com.finance.entity.Order;
import java.util.List;

public final class MemoryOrderDao implements OrderDao {
    private final DataStore store;
    public MemoryOrderDao(DataStore store) { this.store = store; }
    public Order find(String id) { return store.getOrders().get(id); }
    public List<Order> findAll() { return List.copyOf(store.getOrders().values()); }
    public void save(Order order) {
        store.getOrders().put(order.id, order);
        store.markDirty();
    }
    public void undoInsert(String id) { store.getOrders().remove(id); }
}
