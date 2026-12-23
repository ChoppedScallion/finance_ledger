package com.finance.util;

import com.finance.entity.*;
import com.finance.entity.Order.Event;
import com.finance.service.OrderStatusMachine;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static com.finance.util.OrderTime.*;

final class OrderCodec {
    private OrderCodec() {}
    static void check(boolean condition) {
        if (!condition) throw new IllegalArgumentException("字段或历史记录不一致");
    }
    static String row(Object... values) {
        StringJoiner result = new StringJoiner("|");
        for (Object value : values) {
            String s = value instanceof Enum ? ((Enum<?>)value).name() : Objects.toString(value, "");
            result.add(s.replace("\\","\\\\").replace("|","\\p").replace("\n","\\n").replace("\r","\\r"));
        }
        return result + "\n";
    }
    static String[] fields(String line, int count) {
        String[] parts = line.split("\\|", -1);
        check(parts.length == count);
        for (int j = 0; j < count; j++) {
            String s = parts[j];
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\\') {
                    char escaped = s.charAt(++i);
                    int k = "\\pnr".indexOf(escaped);
                    c = "\\|\n\r".charAt(k);
                }
                out.append(c);
            }
            parts[j] = out.toString();
        }
        return parts;
    }
    static String encode(Order o) {
        StringBuilder b = new StringBuilder("# 订单号|客户|类型|补充说明|备注|下单时间|登记时间|处理人ID|处理人|状态|金额\n");
        b.append(row(o.id,o.customer,o.type,o.otherTypeDescription,o.remark,show(o.orderTime),
                show(o.createdAt),o.handlerId,o.handler,o.status,o.amount));
        // 旧事件保留九列，新增的金额事件追加依据。上一次依据来自前一笔金额事件。
        boolean sourced=o.events.stream().anyMatch(e->e.sourceType!=null);
        b.append("# 时间|操作人ID|操作人|动作|原状态|新状态|说明|原值|新值")
                .append(sourced?"|依据类型|依据编号":"").append('\n');
        for (Event e : o.events) {
            b.append(row(show(e.time),e.actorId,e.actor,e.action,e.from,e.to,e.text,e.before,e.after));
            if (e.sourceType!=null) {
                b.setLength(b.length()-1);
                b.append('|').append(row(e.sourceType,e.sourceReference));
            }
        }
        return b.toString();
    }
    private static BigDecimal price(String value) {
        if (value.isEmpty()) return null;
        BigDecimal amount = Money.normalize(new BigDecimal(value));
        check(amount.toPlainString().equals(value));
        return amount;
    }
    static Order decode(String data) {
        String[] lines = data.split("\n");
        String[] f = fields(lines[1],11);
        OrderType type = OrderType.valueOf(f[2]);
        check(!f[1].isBlank() && (type == OrderType.OTHER ? !f[3].isBlank() : f[3].isEmpty()));
        LocalDateTime placed = LocalDateTime.parse(f[5],TIME), created = LocalDateTime.parse(f[6],TIME);
        check(!placed.isAfter(created));
        List<Event> history = new ArrayList<>();
        OrderStatus state = null;
        BigDecimal amount = null;
        boolean assigned = false, sourced = false;
        for (int i = 3; i < lines.length; i++) {
            int width = 1+(int)lines[i].chars().filter(c->c=='|').count();
            check(width==9 || width==11);
            String[] a = fields(lines[i],width);
            LocalDateTime time = LocalDateTime.parse(a[0],TIME);
            Action action = Action.valueOf(a[3]);
            OrderStatus next = OrderStatusMachine.next(state,action);
            check(!a[1].isBlank() && !a[2].isBlank() && (!action.needsText() || !a[6].isBlank()));
            if (action == Action.CREATE) check(time.equals(created));
            if (action == Action.ACCEPT) assigned = true;
            BigDecimal old = price(a[7]), value = price(a[8]);
            if (action == Action.PRICE || action == Action.CREATE) {
                check(Objects.equals(amount,old) && (value != null || action == Action.CREATE));
                amount = value;
            } else check(old == null && value == null);
            AmountSourceType source = null;
            String reference = "";
            if (width==11) {
                check(value!=null && !a[10].isBlank() && a[10].equals(a[10].strip()));
                check(old==null ? a[6].isEmpty() : !a[6].isBlank());
                source = AmountSourceType.valueOf(a[9]);
                reference = a[10];
                sourced = true;
            } else if (value!=null) check(!sourced && a[6].isEmpty());
            history.add(new Event(time,a[1],a[2],action,state,next,a[6],old,value,source,reference));
            state = next;
        }
        check(assigned ? !f[7].isBlank() && !f[8].isBlank() : f[7].isEmpty() && f[8].isEmpty());
        Order order = new Order(f[0],f[1],type,f[3],f[4],placed,created,f[7],f[8],history);
        check(encode(order).equals(data));
        return order;
    }
}
