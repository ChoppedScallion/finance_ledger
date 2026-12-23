package com.finance.service;

import com.finance.entity.*;
import java.math.BigDecimal;
import java.util.*;
import java.time.LocalDateTime;
import static com.finance.util.OrderTime.show;

public final class OrderAdminView extends OrderPublicView {
    public final BigDecimal amount;
    public final AmountSourceType amountSourceType;
    public final String amountSourceReference, amountRecordedBy;
    public final LocalDateTime amountRecordedAt;
    private final List<String> fullHistory;
    // 订单只追加事件。保留末次事件用于识别审核期间的任何变动，包括同秒更正。
    private final Order.Event lastEvent;
    boolean stillCurrent(Order o) { return lastEvent==o.events.get(o.events.size()-1); }

    public String closeBlocker() {
        if (status!=OrderStatus.PROCESSING) return "只有处理中的订单才能结单，挂起订单请先恢复";
        if (accepted==null || started==null || handlerId.isBlank()) return "请核对接单、指派和开始处理记录";
        if (records.isEmpty()) return "请先添加处理记录";
        if (amount==null || amount.signum()<=0) return "请先补录约定金额";
        if (amountSourceType==null || amountSourceReference==null || amountSourceReference.isBlank())
            return "请更正金额并补齐合同或报价依据";
        return "";
    }

    OrderAdminView(Order o) {
        super(o);
        lastEvent=o.events.get(o.events.size()-1);
        amount=o.amount;
        List<String> lines = new ArrayList<>();
        int i=0;
        Order.Event previous=null;
        for (Order.Event e : o.events) {
            if (e.action == Action.PRICE) {
                String change=previous==null ? "补录金额" : "更正金额";
                lines.add(show(e.time)+"   "+e.actor+"   "+change+"   "+e.from+"   "
                        +Objects.toString(e.before,"未填")+" → "+e.after+"   "
                        +(previous==null?"":basis(previous)+" → ")+basis(e)
                        +(previous==null?"":"   更正原因 "+(e.text.isEmpty()?"历史未留存":e.text)));
            } else {
                lines.add(history.get(i++).toString()+(e.after==null ? "" : "   首次录入金额 "+e.after+"   "+basis(e)));
            }
            if (e.after!=null) previous=e;
        }
        amountSourceType=previous==null?null:previous.sourceType;
        amountSourceReference=previous==null?"":previous.sourceReference;
        amountRecordedBy=previous==null?"":previous.actor;
        amountRecordedAt=previous==null?null:previous.time;
        fullHistory=List.copyOf(lines);
    }
    private static String basis(Order.Event event) {
        return event.sourceType==null?"历史未留存":event.sourceType+" "+event.sourceReference;
    }
    public String amountBasis() {
        if (amount==null) return "未登记";
        return amountSourceType==null?"历史未留存":amountSourceType+" "+amountSourceReference;
    }
    @Override public List<String> lines() { return fullHistory; }
}
