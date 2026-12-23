package com.finance.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 订单快照。每次成功操作只追加一条事件，处理记录是 NOTE 事件的有序子集。 */
public final class Order {
    public final String id, customer, otherTypeDescription, remark, handlerId, handler;
    public final OrderType type;
    public final LocalDateTime orderTime, createdAt;
    public final List<Event> events;
    public final OrderStatus status;
    public final BigDecimal amount;

    public static final class Event {
        public final LocalDateTime time;
        public final String actorId, actor, text;
        public final Action action;
        public final OrderStatus from, to;
        public final BigDecimal before, after;
        public final AmountSourceType sourceType;
        public final String sourceReference;

        public Event(LocalDateTime time, String actorId, String actor, Action action,
                     OrderStatus from, OrderStatus to, String text, BigDecimal before, BigDecimal after) {
            this(time,actorId,actor,action,from,to,text,before,after,null,"");
        }

        public Event(LocalDateTime time, String actorId, String actor, Action action,
                     OrderStatus from, OrderStatus to, String text, BigDecimal before, BigDecimal after,
                     AmountSourceType sourceType, String sourceReference) {
            this.sourceType = sourceType;
            this.sourceReference = sourceReference;
            this.time = time;
            this.actorId = actorId;
            this.actor = actor;
            this.action = action;
            this.from = from;
            this.to = to;
            this.text = text;
            this.before = before;
            this.after = after;
        }
    }

    public Order(String id, String customer, OrderType type, String extra, String remark,
                 LocalDateTime orderTime, LocalDateTime createdAt, String handlerId, String handler,
                 List<Event> events) {
        this.id = id;
        this.customer = customer;
        this.type = type;
        this.otherTypeDescription = extra;
        this.remark = remark;
        this.orderTime = orderTime;
        this.createdAt = createdAt;
        this.handlerId = handlerId;
        this.handler = handler;
        this.events = List.copyOf(events);
        status = events.get(events.size() - 1).to;
        BigDecimal current = null;
        for (Event e : events) {
            if (e.action == Action.PRICE || e.action == Action.CREATE) current = e.after;
        }
        amount = current;
    }

    public Order append(Event e, User assignee) {
        List<Event> history = new ArrayList<>(events);
        history.add(e);
        return new Order(id, customer, type, otherTypeDescription, remark, orderTime, createdAt,
                assignee == null ? handlerId : assignee.getId(),
                assignee == null ? handler : assignee.getUsername(), history);
    }
}
