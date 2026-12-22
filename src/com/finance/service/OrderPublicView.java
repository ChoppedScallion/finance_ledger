package com.finance.service;

import com.finance.entity.*;
import java.time.LocalDateTime;
import java.util.*;
import static com.finance.util.OrderTime.show;

/** 仅复制可公开的数据，不保留实体引用。 */
public class OrderPublicView {
    public final String id, customer, otherTypeDescription, remark, handlerId, handler, creator;
    public final OrderType type;
    public final OrderStatus status;
    public final LocalDateTime orderTime, createdAt;
    public final List<Entry> history, records;
    public final Entry accepted, started, closed, stopped;

    public static final class Entry {
        public final String actorId, actor, text;
        public final Action action;
        public final LocalDateTime time;
        public final OrderStatus from, to;
        private Entry(Order.Event e) {
            time=e.time; actorId=e.actorId; actor=e.actor; text=e.text;
            action=e.action; from=e.from; to=e.to;
        }
        @Override public String toString() {
            return show(time)+"   "+actor+"   "+action+"   "+(from==null?"新建":from)+" → "+to+"   "+text;
        }
    }
    OrderPublicView(Order o) {
        id=o.id; customer=o.customer; type=o.type; otherTypeDescription=o.otherTypeDescription;
        remark=o.remark; handlerId=o.handlerId; handler=o.handler; status=o.status;
        orderTime=o.orderTime; createdAt=o.createdAt; creator=o.events.get(0).actor;
        List<Entry> all = new ArrayList<>(), notes = new ArrayList<>();
        Entry accept=null, start=null, close=null, stop=null;
        for (Order.Event event : o.events) {
            if (event.action==Action.PRICE) continue;
            Entry e = new Entry(event);
            all.add(e);
            switch (e.action) {
                case ACCEPT: accept=e; break;
                case START: start=e; break;
                case NOTE: notes.add(e); break;
                case CLOSE: close=e; break;
                case CANCEL: case REJECT: stop=e; break;
                default: break;
            }
        }
        accepted=accept; started=start; closed=close; stopped=stop;
        history=List.copyOf(all); records=List.copyOf(notes);
    }
    public List<String> lines() {
        List<String> result = new ArrayList<>();
        for (Entry e : history) result.add(e.toString());
        return result;
    }
}
