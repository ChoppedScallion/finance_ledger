package com.finance.service;

import com.finance.entity.*;
import java.math.BigDecimal;
import java.util.*;
import static com.finance.util.OrderTime.show;

public final class OrderAdminView extends OrderPublicView {
    public final BigDecimal amount;
    private final List<String> fullHistory;
    OrderAdminView(Order o) {
        super(o);
        amount=o.amount;
        List<String> lines = new ArrayList<>();
        int i=0;
        for (Order.Event e : o.events) {
            if (e.action == Action.PRICE) {
                lines.add(show(e.time)+"   "+e.actor+"   "+e.action+"   "+e.from+" → "+e.to+"   "
                        +Objects.toString(e.before,"未填")+" → "+e.after);
            } else {
                lines.add(history.get(i++).toString()+(e.after==null ? "" : "   初始金额 "+e.after));
            }
        }
        fullHistory=List.copyOf(lines);
    }
    @Override public List<String> lines() { return fullHistory; }
}
