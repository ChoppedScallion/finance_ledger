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
    private int rowCount;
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
        rowCount=rows.size();
        showRows(table,rows,rowCount);
        buttons();
    }
    static LedgerTable<String> orderTable(Role role) {
        LedgerTable<String> list=role==Role.ADMIN
                ? new LedgerTable<>("订单号","下单时间","客户","订单类型","处理人","状态","约定金额")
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
        String hint="双击查看详情与流水";
        List<Component> ops=new ArrayList<>();
        if (!table.hasSelection()) ops.add(sub("选择一条订单后可查看可用操作"));
        else {
            String id=table.selected();
            ops.add(button("查看详情",null,this::details));
            List<Action> available=services.orders.options(id);
            if (available.contains(Action.NOTE)) {
                if (role==Role.HANDLER) hint="交付后请添加处理记录，由管理员审核结单";
                if (role==Role.ADMIN && !available.contains(Action.CLOSE))
                    hint="结单前："+services.orders.adminDetail(id).closeBlocker();
            }
            for (Action a:available)
                ops.add(button(a==Action.CLOSE?"结单审核":a.toString(),a==Action.START || a==Action.ACCEPT || a==Action.CLOSE ? ACCENT:null,
                        ()->operate(id,a)));
        }
        count.setText("共 "+rowCount+" 单    ·    "+hint);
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
            Object[] choices={Action.PRICE.toString(),"关闭"};
            if (JOptionPane.showOptionDialog(owner,scroll,"订单详情  "+id,JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE,null,choices,choices[1])==0) price(owner,s,id,changed);
        } else JOptionPane.showMessageDialog(owner,scroll,"订单详情  "+id,JOptionPane.PLAIN_MESSAGE);
    }
    private static final class AmountFields {
        final JTextField amount=field(""),reference=field("");
        final JComboBox<AmountSourceType> source=combo(AmountSourceType::toString);
        final JPanel panel;
        AmountFields(boolean optional) {
            for (AmountSourceType t:AmountSourceType.values()) source.addItem(t);
            source.setSelectedIndex(-1);
            panel=stack(8,row(block("订单约定总额（元）",amount),block("金额依据",source)),
                    block("合同或报价编号",reference),
                    sub(optional?"未确认时请将以上三项留空。确认后可在订单结束前补录。":"请核对客户合同或已确认报价，填写总额及对应编号。"));
        }
        AmountSourceType type() { return (AmountSourceType)source.getSelectedItem(); }
    }
    private void create() {
        JTextField name=field(""),extra=field(""),time=field(""),remark=field("");
        JComboBox<OrderType> kind=combo(OrderType::toString);
        for (OrderType t:OrderType.values()) kind.addItem(t);
        extra.setEnabled(false);
        kind.addActionListener(e->extra.setEnabled(kind.getSelectedItem()==OrderType.OTHER));
        JPanel basic=stack(8,row(block("客户名称",name),block("订单类型",kind)),
                row(block("其他类型补充说明",extra),block("备注",remark)),
                block("下单时间（留空为现在，或填 yyyy-MM-dd HH:mm:ss）",time));
        AmountFields fields=role==Role.ADMIN?new AmountFields(true):null;
        dialog(this,"登记订单",fields==null ? basic : stack(10,basic,new JSeparator(),fields.panel),
                "确认登记",()->{
            CreateOrder form=new CreateOrder(name.getText(),(OrderType)kind.getSelectedItem(),
                    extra.getText(),OrderTime.parse(time.getText()),remark.getText());
            String id=fields==null?services.orders.create(form)
                    :services.orders.createAdmin(form,fields.amount.getText().isBlank()?null:number(fields.amount),
                            fields.type(),fields.reference.getText());
            refresh(); table.select(id);
            info(this,"登记成功   "+id+(table.hasSelection()?"":"\n订单不在当前筛选范围内"));
        });
    }
    private static void price(Component owner,Services s,String id,Runnable changed) {
        OrderAdminView v=s.orders.adminDetail(id);
        boolean correction=v.amount!=null;
        AmountFields fields=new AmountFields(false);
        String operation=correction?"更正金额":"补录金额";
        JPanel body=fields.panel;
        JTextField reason=field("");
        if (correction) {
            JTextField current=field(OrderText.price(v)+" 元    "+v.amountBasis());
            current.setEditable(false);
            current.setCaretPosition(0);
            body=stack(10,block("当前约定总额与依据",current),fields.panel,block("更正原因（必填）",reason));
        }
        dialog(owner,"订单金额管理   ·   "+id,stack(10,sub(operation+"仅记录已约定的订单总额，不代表实际收款。"),body),"确认"+operation,()->{
            if (correction) s.orders.correctAmount(id,number(fields.amount),fields.type(),
                    fields.reference.getText(),reason.getText());
            else s.orders.supplementAmount(id,number(fields.amount),fields.type(),fields.reference.getText());
            changed.run();
        });
    }
    private void reviewClose(String id,Runnable changed) {
        OrderAdminView review=services.orders.adminDetail(id);
        String blocker=review.closeBlocker();
        if (!blocker.isEmpty()) throw new BizException(blocker);
        JTextArea history=new JTextArea(OrderText.review(review));
        history.setEditable(false);
        history.setLineWrap(true);
        history.setCaretPosition(0);
        history.setForeground(INK);
        history.setMargin(new Insets(10,12,10,12));
        JScrollPane flow=new JScrollPane(history);
        flow.setPreferredSize(new Dimension(570,210));
        flow.setBorder(BorderFactory.createLineBorder(LINE));
        JCheckBox verified=new JCheckBox("我已核对处理过程和交付结果，确认约定总额与合同或报价一致");
        verified.setOpaque(false);
        verified.setForeground(INK);
        verified.setFont(font(14,false));
        JTextField explanation=field("");
        JPanel body=stack(10,across(label("约定总额    ¥ "+money(review.amount),18,ACCENT,true),
                        sub("结单后永久只读")),flow,verified,
                block("结单说明（所有成员可见，请勿填写金额或合同编号）",explanation));
        dialog(this,"结单审核   ·   "+id,body,"确认结单",()->{
            if (!verified.isSelected()) throw new BizException("请先核对处理过程、交付结果及金额依据，再勾选确认");
            services.orders.confirmClose(review,explanation.getText());
            changed.run();
        });
    }
    private void operate(String id,Action a) {
        Runnable changed=()->{refresh();table.select(id);};
        if (a==Action.CLOSE) { reviewClose(id,changed); return; }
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
        } else if (a.needsText()) body=block(a==Action.NOTE?"处理记录":a+"原因",text);
        else body=stack(8,sub("确认"+a+"这条订单？"));
        dialog(this,a+"   "+id,body,"确认"+a,()->{
            services.orders.act(id,a,people.getSelectedIndex()<0?text.getText():keys.get(people.getSelectedIndex()));
            changed.run();
        });
    }
}
