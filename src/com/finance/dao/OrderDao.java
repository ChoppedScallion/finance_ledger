package com.finance.dao;

import com.finance.entity.Order;
import java.util.List;

public interface OrderDao {
    Order find(String id);
    List<Order> findAll();
    void save(Order order);
    void undoInsert(String id);
}
