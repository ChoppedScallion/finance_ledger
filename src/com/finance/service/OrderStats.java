package com.finance.service;

import com.finance.entity.*;
import java.time.YearMonth;
import java.util.*;
import static com.finance.entity.OrderStatus.*;

public final class OrderStats {
    public static final class Group {
        public final int total, closed, processing;
        private Group(int total,int closed,int processing) {
            this.total=total; this.closed=closed; this.processing=processing;
        }
        private static Group add(Group a,Group b) {
            return new Group(a.total+b.total,a.closed+b.closed,a.processing+b.processing);
        }
    }
    public final int waiting, accepted, processing, total, closed;
    public final Map<OrderStatus,Integer> states;
    public final Map<OrderType,Integer> types;
    public final Map<String,Group> handlers;
    public final Map<YearMonth,Group> months;

    OrderStats(List<Order> all,List<Order> subset) {
        int w=0,a=0,p=0;
        for (Order o:all) {
            if (o.status==NEW) w++;
            if (o.status==ACCEPTED) a++;
            if (o.status.processing()) p++;
        }
        waiting=w; accepted=a; processing=p;
        Map<OrderStatus,Integer> counts=new EnumMap<>(OrderStatus.class);
        Map<OrderType,Integer> byType=new EnumMap<>(OrderType.class);
        Map<String,Group> byPerson=new TreeMap<>();
        Map<YearMonth,Group> byMonth=new TreeMap<>();
        for (OrderStatus s:OrderStatus.values()) if (s!=ON_HOLD) counts.put(s,0);
        for (OrderType t:OrderType.values()) byType.put(t,0);
        for (Order o:subset) {
            counts.merge(o.status.processing()?PROCESSING:o.status,1,Integer::sum);
            byType.merge(o.type,1,Integer::sum);
            Group delta=new Group(1,o.status==CLOSED?1:0,o.status.processing()?1:0);
            byMonth.merge(YearMonth.from(o.orderTime),delta,Group::add);
            if (!o.handler.isEmpty()) byPerson.merge(o.handler,delta,Group::add);
        }
        total=subset.size(); closed=counts.get(CLOSED);
        states=Collections.unmodifiableMap(counts); types=Collections.unmodifiableMap(byType);
        handlers=Collections.unmodifiableMap(byPerson); months=Collections.unmodifiableMap(byMonth);
    }
    public String rate() { return total==0?"—":String.format(Locale.ROOT,"%.1f%%",closed*100.0/total); }
}
