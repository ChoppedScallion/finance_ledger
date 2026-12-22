package com.finance.service;

import com.finance.entity.*;
import com.finance.util.OrderTime.Range;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

public final class OrderReport {
    public static final String RULE="区间按下单时间归属；已结单数 / 金额指区间内登记订单中目前已结单的部分，不是按结单时间统计。";
    public final Range range;
    public final String operator;
    public final LocalDateTime createdAt=LocalDateTime.now().withNano(0);
    public final OrderStats stats;
    public final BigDecimal total, closed;
    public final int missing;
    public final Map<OrderType,BigDecimal> types;
    public final List<OrderAdminView> largest, rows;

    OrderReport(String operator,Range range,OrderStats stats,List<Order> orders) {
        this.operator=operator; this.range=range; this.stats=stats;
        BigDecimal sum=new BigDecimal("0.00"), done=sum;
        int blank=0;
        Map<OrderType,BigDecimal> amounts=new EnumMap<>(OrderType.class);
        for (OrderType t:OrderType.values()) amounts.put(t,sum);
        for (Order o:orders) {
            if (o.amount==null) { blank++; continue; }
            sum=sum.add(o.amount);
            if (o.status==OrderStatus.CLOSED) done=done.add(o.amount);
            amounts.merge(o.type,o.amount,BigDecimal::add);
        }
        total=sum; closed=done; missing=blank;
        types=Collections.unmodifiableMap(amounts);
        rows=orders.stream().map(OrderAdminView::new).collect(Collectors.toUnmodifiableList());
        largest=rows.stream().filter(v->v.amount!=null)
                .sorted(Comparator.comparing((OrderAdminView v)->v.amount).reversed().thenComparing(v->v.id))
                .limit(10).collect(Collectors.toUnmodifiableList());
    }
    public String missingText() { return "未填金额的 "+missing+" 单未计入金额合计。"; }
}
