package com.finance.service;

import com.finance.dao.*;
import com.finance.entity.*;
import com.finance.exception.*;
import com.finance.util.Money;
import com.finance.util.OrderTime.Range;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import static com.finance.entity.Action.*;

public final class OrderService {
    private final UnitOfWork uow;
    private final OrderDao dao;
    private final Clock clock;

    public OrderService(UnitOfWork uow, OrderDao dao, Clock clock) {
        this.uow=uow; this.dao=dao; this.clock=clock;
    }
    private static BigDecimal normalize(BigDecimal value) {
        try { return Money.normalize(value); }
        catch (IllegalArgumentException e) { throw new BizException(e.getMessage(),e); }
    }
    private static String required(String text,String label) {
        if (text==null || text.isBlank()) throw new BizException(label+"不能为空");
        return text.strip();
    }
    private Order get(String id) {
        Order o=dao.find(id);
        if (o==null) throw new BizException("未找到该订单");
        return o;
    }
    public synchronized String create(CreateOrder form) {
        Permissions.require(uow.requireMember(),CREATE,null);
        return insert(form,null,null,"");
    }
    /** 仅记录客户已确认的订单总额。尚未确认时，金额、类型和编号同时留空。 */
    public synchronized String createAdmin(CreateOrder form,BigDecimal amount,AmountSourceType type,String reference) {
        uow.requireAdmin();
        if (amount==null && type==null && (reference==null || reference.isBlank())) return insert(form,null,null,"");
        return insert(form,normalize(amount),type,source(type,reference));
    }
    private static String source(AmountSourceType type,String reference) {
        if (type==null) throw new BizException("请选择客户合同或已确认报价");
        return required(reference,"合同或报价编号");
    }
    private String insert(CreateOrder form,BigDecimal amount,AmountSourceType type,String reference) {
        User user=uow.requireMember();
        if (form==null || form.type==null) throw new BizException("请选择订单类型");
        String customer=required(form.customer,"客户名称");
        String extra=form.type==OrderType.OTHER ? required(form.otherTypeDescription,"其他类型补充说明") : "";
        LocalDateTime now=LocalDateTime.now(clock);
        if (form.orderTime!=null && form.orderTime.isAfter(now)) throw new BizException("下单时间不能晚于当前时间");
        LocalDateTime created=now.withNano(0);
        LocalDateTime placed=form.orderTime==null ? created : form.orderTime.withNano(0);
        String id=uow.store.nextOrderId();
        if (dao.find(id)!=null) throw new BizException("订单编号重复，请核对数据");
        Order.Event first=new Order.Event(created,user.getId(),user.getUsername(),CREATE,null,
                OrderStatus.NEW,"",null,amount,type,reference);
        Order order=new Order(id,customer,form.type,extra,Objects.toString(form.remark,""),
                placed,created,"","",List.of(first));
        uow.commitOrRollback(user.getUsername(),CREATE+" "+id,()->dao.save(order),()->dao.undoInsert(id));
        return id;
    }
    public synchronized void act(String id,Action action,String input) {
        if (action==CLOSE) {
            uow.requireAdmin();
            throw new BizException("请先打开结单审核，核对流程和约定金额");
        }
        if (action==PRICE || action==CREATE || action==null) throw new AuthException("请选择正确的操作入口");
        update(id,action,input,null,null,"");
    }
    /** 未定价订单补录与已定价订单更正分开校验，避免用补录覆盖原值。 */
    public synchronized void supplementAmount(String id,BigDecimal value,AmountSourceType type,String reference) {
        uow.requireAdmin();
        if (get(id).amount!=null) throw new BizException("已有约定金额，请使用更正并填写原因");
        update(id,PRICE,"",normalize(value),type,source(type,reference));
    }
    public synchronized void correctAmount(String id,BigDecimal value,AmountSourceType type,String reference,String reason) {
        uow.requireAdmin();
        if (get(id).amount==null) throw new BizException("尚无约定金额，请先补录");
        update(id,PRICE,required(reason,"更正原因"),normalize(value),type,source(type,reference));
    }
    private void update(String id,Action action,String input,BigDecimal value,AmountSourceType type,String reference) {
        User user=uow.requireMember();
        Order o=get(id);
        Permissions.require(user,action,o);
        OrderStatus next=OrderStatusMachine.next(o.status,action);
        User assignee=null;
        String text=action==PRICE ? input : "";
        if (action==ACCEPT) {
            assignee=uow.store.getUsers().get(required(input,"处理人"));
            if (assignee==null || assignee.getRole()!=Role.HANDLER) throw new BizException("只能指派一名处理员");
            text="指派给 "+assignee.getUsername();
        } else if (action.needsText()) {
            text=required(input,action==NOTE?"处理记录":action==CLOSE?"结单说明":action+"原因");
        }
        Order.Event e=new Order.Event(LocalDateTime.now(clock).withNano(0),user.getId(),user.getUsername(),
                action,o.status,next,text,action==PRICE?o.amount:null,value,type,reference);
        Order updated=o.append(e,assignee);
        String operation=action==PRICE ? (o.amount==null?"补录金额":"更正金额") : action.toString();
        uow.commitOrRollback(user.getUsername(),operation+" "+id,()->dao.save(updated),()->dao.save(o));
    }

    /** 仅接受管理员刚刚核对的订单快照，结单说明对所有成员可见。 */
    public synchronized void confirmClose(OrderAdminView reviewed,String explanation) {
        uow.requireAdmin();
        if (reviewed==null || !reviewed.stillCurrent(get(reviewed.id)))
            throw new BizException("订单已变动，请重新打开结单审核");
        String blocker=reviewed.closeBlocker();
        if (!blocker.isEmpty()) throw new BizException(blocker);
        update(reviewed.id,CLOSE,explanation,null,null,"");
    }

    public List<Action> options(String id) {
        User u=uow.requireMember();
        Order o=get(id);
        List<Action> result=new ArrayList<>();
        for (Action a:Action.values()) {
            if (a==CREATE) continue;
            try {
                Permissions.require(u,a,o);
                OrderStatusMachine.next(o.status,a);
                if (a==CLOSE && !new OrderAdminView(o).closeBlocker().isEmpty()) continue;
                result.add(a);
            } catch (BizException ignored) { /* 当前不可用 */ }
        }
        return result;
    }
    public Map<String,String> handlers(boolean includeHistory) {
        User me=uow.requireMember();
        if (!includeHistory) Permissions.require(me,ACCEPT,null);
        Map<String,String> result=new LinkedHashMap<>();
        for (User u:uow.store.getUsers().values())
            if (u.getRole()==Role.HANDLER) result.put(u.getId(),u.getUsername());
        if (includeHistory) for (Order o:dao.findAll())
            if (!o.handlerId.isEmpty()) result.put(o.handlerId,o.handler);
        return result;
    }
    public OrderPublicView detail(String id) {
        User u=uow.requireMember();
        return u.getRole()==Role.ADMIN ? adminDetail(id) : new OrderPublicView(get(id));
    }
    public OrderAdminView adminDetail(String id) {
        uow.requireAdmin();
        return new OrderAdminView(get(id));
    }
    public List<OrderPublicView> query(Range range, OrderStatus status, String keyword, OrderType type, String handlerId) {
        User me=uow.requireMember();
        String key=Objects.toString(keyword,"").strip().toLowerCase(Locale.ROOT);
        return dao.findAll().stream()
                .filter(o->range==null || range.includes(o.orderTime))
                .filter(o->status==null || o.status==status)
                .filter(o->type==null || o.type==type)
                .filter(o->handlerId==null || handlerId.equals(o.handlerId))
                .filter(o->o.customer.toLowerCase(Locale.ROOT).contains(key))
                .sorted(Comparator.comparing((Order o)->o.createdAt)
                        .thenComparingLong(o->Long.parseLong(o.id.substring(1))).reversed())
                .map(o->me.getRole()==Role.ADMIN ? new OrderAdminView(o) : new OrderPublicView(o))
                .collect(Collectors.toList());
    }
}
