package com.finance.ui.swing;

import com.finance.entity.*;
import com.finance.entity.Action;
import com.finance.exception.BizException;
import com.finance.service.*;
import com.finance.ui.OrderText;
import com.finance.util.OrderTime;
import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import static com.finance.ui.swing.Theme.*;

final class OrdersPanel extends MainFrame.Page {
    private final Services services;
    private final Role role;
    private final LedgerTable<String> table;
    private final JPanel actions=panel(new BorderLayout()), filters=panel(new GridLayout(0,6,10,8));
    private final JTextField from=field(""), to=field(""), keyword=field("");
    private final JComboBox<String> states=choices("全部状态"), types=choices("全部类型"), who=choices("全部处理人");
    private final JLabel count=sub("");
    private final List<String> ids=new ArrayList<>();
    private OrderTime.Range range;
    private OrderStatus status;
    private OrderType type;
    private String search, handlerId;

    OrdersPanel(Services s,User me) {
        services=s; role=me.getRole();
        table=orderTable(role);
        table.onSelect(this::buttons);
        table.onOpen(this::details);
        for (OrderStatus st:OrderStatus.values()) states.addItem(st.toString());
        for (OrderType t:OrderType.values()) types.addItem(t.toString());
        add(across(title("订单管理"),role==Role.HANDLER ? sub("选择本人订单进行处理") :
                button("＋ 登记订单",ACCENT,this::create)),BorderLayout.NORTH);
        JPanel card=surface();
        filters.add(block("下单起始日",from)); filters.add(block("下单截止日",to));
        filters.add(block("状态",states)); filters.add(block("客户关键字",keyword));
        filters.add(block("订单类型",types)); filters.add(block("处理人",who));
        for (JTextField f:new JTextField[]{from,to,keyword}) f.addActionListener(e->attempt(this,this::query));
        card.add(stack(12,filters,across(count,inline(button("重置",null,this::reset),
                button("查询",ACCENT,this::query)))),BorderLayout.NORTH);
        card.add(table);
        actions.setPreferredSize(new Dimension(300,42));
        card.add(actions,BorderLayout.SOUTH);
        add(card);
        reset();
    }
    @Override public void setBounds(int x,int y,int w,int h) {
        super.setBounds(x,y,w,h);
        int n=w<1000?3:6;
        if (filters!=null && ((GridLayout)filters.getLayout()).getColumns()!=n) {
            filters.setLayout(new GridLayout(0,n,10,8)); revalidate();
        }
    }
    private void reset() {
        LocalDate today=LocalDate.now();
        from.setText(today.withDayOfMonth(1).toString()); to.setText(today.toString());
        keyword.setText(""); states.setSelectedIndex(0); types.setSelectedIndex(0); who.setSelectedIndex(0);
        query();
    }
    private void query() {
        range=new OrderTime.Range(date(from),date(to));
        search=keyword.getText();
        status=states.getSelectedIndex()==0?null:OrderStatus.values()[states.getSelectedIndex()-1];
        type=types.getSelectedIndex()==0?null:OrderType.values()[types.getSelectedIndex()-1];
        handlerId=who.getSelectedIndex()<=0?null:ids.get(who.getSelectedIndex()-1);
        refresh();
    }
    @Override void refresh() {
        who.removeAllItems(); who.addItem("全部处理人"); ids.clear();
        services.orders.handlers(true).forEach((key,name)->{ids.add(key);who.addItem(name);});
        if (!ids.contains(handlerId)) handlerId=null;
        who.setSelectedIndex(ids.indexOf(handlerId)+1);
        List<OrderPublicView> rows=services.orders.query(range,status,search,type,handlerId);
        showRows(table,rows,rows.size());
        count.setText("共 "+rows.size()+" 单    ·    双击查看详情与流水");
        buttons();
    }
    static LedgerTable<String> orderTable(Role role) {
        LedgerTable<String> list=role==Role.ADMIN
                ? new LedgerTable<>("订单号","下单时间","客户","订单类型","处理人","状态","订单金额")
                : new LedgerTable<>("订单号","下单时间","客户","订单类型","处理人","状态");
        list.widths(96,185,155,100,115,85);
        if (role==Role.ADMIN) list.widths(88,185,120,87,105,80,136);
        return list;
    }
    static void showRows(LedgerTable<String> list,List<OrderPublicView> rows,int limit) {
        list.clear();
        for (OrderPublicView v:rows.subList(0,Math.min(limit,rows.size()))) {
            List<Object> values=new ArrayList<>(List.of(v.id,TIME.format(v.orderTime),v.customer,
                    v.type.toString(),v.handler.isEmpty()?"—":v.handler,v.status.toString()));
            if (v instanceof OrderAdminView) values.add(((OrderAdminView)v).amount);
            list.addRow(v.id,values.toArray());
        }
    }
    private void buttons() {
        actions.removeAll();
        List<Component> ops=new ArrayList<>();
        if (!table.hasSelection()) ops.add(sub("选择一条订单后可查看可用操作"));
        else {
            String id=table.selected();
            ops.add(button("查看详情",null,this::details));
            for (Action a:services.orders.options(id))
                ops.add(button(a.toString(),a==Action.START || a==Action.ACCEPT || a==Action.CLOSE ? ACCENT:null,
                        ()->operate(id,a)));
        }
        actions.add(inline(ops.toArray(new Component[0])));
        actions.revalidate(); actions.repaint();
    }
    private void details() {
        String id=table.selected();
        showDetail(this,services,id,()->{refresh();table.select(id);});
    }
    static void showDetail(Component owner,Services s,String id,Runnable changed) {
        OrderPublicView v=s.orders.detail(id);
        JTextArea body=new JTextArea(OrderText.detail(v),22,50);
        body.setEditable(false); body.setLineWrap(true); body.setCaretPosition(0);
        body.setForeground(INK); body.setMargin(new Insets(12,16,12,16));
        JScrollPane scroll=new JScrollPane(body);
        if (v instanceof OrderAdminView && !v.status.terminal()) {
            Object[] choices={"维护金额","关闭"};
            if (JOptionPane.showOptionDialog(owner,scroll,"订单详情  "+id,JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE,null,choices,choices[1])==0) price(owner,s,id,changed);
        } else JOptionPane.showMessageDialog(owner,scroll,"订单详情  "+id,JOptionPane.PLAIN_MESSAGE);
    }
    private void create() {
        JTextField name=field(""),extra=field(""),time=field(""),remark=field("");
        JComboBox<OrderType> kind=combo(OrderType::toString);
        for (OrderType t:OrderType.values()) kind.addItem(t);
        extra.setEnabled(false);
        kind.addActionListener(e->extra.setEnabled(kind.getSelectedItem()==OrderType.OTHER));
        JPanel basic=stack(9,block("客户名称",name),block("订单类型",kind),block("其他类型补充说明",extra),
                block("下单时间（留空为现在，或填 yyyy-MM-dd HH:mm:ss）",time),block("备注",remark));
        JTextField amount=role==Role.ADMIN?field(""):null;
        dialog(this,"登记订单",amount==null ? basic : stack(9,basic,block("订单金额（元，可留空）",amount)),
                "确认登记",()->{
            CreateOrder form=new CreateOrder(name.getText(),(OrderType)kind.getSelectedItem(),
                    extra.getText(),OrderTime.parse(time.getText()),remark.getText());
            String id=amount==null?services.orders.create(form)
                    :services.orders.createAdmin(form,amount.getText().isBlank()?null:number(amount));
            refresh(); table.select(id);
            info(this,"登记成功   "+id+(table.hasSelection()?"":"\n订单不在当前筛选范围内"));
        });
    }
    private static void price(Component owner,Services s,String id,Runnable changed) {
        OrderAdminView v=s.orders.adminDetail(id);
        JTextField value=field(v.amount==null?"":v.amount.toPlainString());
        dialog(owner,"维护金额   "+id,block("订单金额（元）",value),"保存",()->{
            s.orders.price(id,number(value)); changed.run();
        });
    }
    private void operate(String id,Action a) {
        Runnable changed=()->{refresh();table.select(id);};
        if (a==Action.PRICE) { price(this,services,id,changed); return; }
        JTextField text=field("");
        JComboBox<String> people=combo(x->x);
        List<String> keys=new ArrayList<>();
        JPanel body;
        if (a==Action.ACCEPT) {
            services.orders.handlers(false).forEach((key,name)->{keys.add(key);people.addItem(name);});
            if (keys.isEmpty()) throw new BizException("请管理员先添加处理员");
            people.setSelectedIndex(-1);
            body=block("请选择处理人，接单后不可更改",people);
        } else if (a.needsText()) body=block(a==Action.CLOSE?"结单说明":a==Action.NOTE?"处理记录":a+"原因",text);
        else body=stack(8,sub("确认"+a+"这条订单？"));
        dialog(this,a+"   "+id,body,"确认"+a,()->{
            services.orders.act(id,a,people.getSelectedIndex()<0?text.getText():keys.get(people.getSelectedIndex()));
            changed.run();
        });
    }
}
