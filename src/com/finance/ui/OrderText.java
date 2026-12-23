package com.finance.ui;

import com.finance.service.*;
import static com.finance.util.OrderTime.show;

public final class OrderText {
    private OrderText() {}
    public static String price(OrderAdminView view) {
        return view.amount==null ? "未填" : view.amount.toPlainString();
    }
    public static String line(OrderPublicView v) {
        return v.id+"   "+show(v.orderTime)+"   "+v.customer+"   "+v.type+"   "+v.status+"   "+v.handler
                +(v instanceof OrderAdminView ? "   约定金额 "+price((OrderAdminView)v) : "");
    }
    private static String commercial(OrderAdminView v) {
        if (v.amount==null) return "\n订单约定金额    未登记";
        return "\n订单约定金额    "+price(v)+" 元\n金额依据    "+v.amountBasis()
                +"\n最后录入    "+v.amountRecordedBy+"    "+show(v.amountRecordedAt);
    }
    public static String[] sections(OrderPublicView v) {
        String progress=v.id+"     "+v.status
                +"\n接单人    "+(v.accepted==null?"—":v.accepted.actor+"    接单时间  "+show(v.accepted.time))
                +"\n处理人    "+(v.handler.isEmpty()?"—":v.handler)
                +"\n开始处理时间    "+(v.started==null?"—":show(v.started.time))
                +"\n结单人    "+(v.closed==null?"—":v.closed.actor+"    结单时间  "+show(v.closed.time))
                +"\n结单说明    "+(v.closed==null?"—":v.closed.text)
                +"\n拒单或取消原因    "+(v.stopped==null?"—":v.stopped.text+"    "+v.stopped.actor+"   "+show(v.stopped.time));
        String basic="客户    "+v.customer+"    类型    "+v.type
                +(v.otherTypeDescription.isEmpty()?"":"\n补充说明    "+v.otherTypeDescription)
                +"\n下单时间    "+show(v.orderTime)+"    登记时间    "+show(v.createdAt)
                +"\n创建人    "+v.creator+"\n备注    "+v.remark
                +(v instanceof OrderAdminView ? commercial((OrderAdminView)v) : "");
        StringBuilder records=new StringBuilder();
        for (OrderPublicView.Entry e:v.records)
            records.append(show(e.time)).append("    ").append(e.actor).append("    ").append(e.text).append('\n');
        return new String[]{progress,basic,records.length()==0?"暂无处理记录":records.toString(),String.join("\n",v.lines())};
    }
    public static String review(OrderAdminView v) {
        return "客户    "+v.customer+"    处理人    "+v.handler
                +"\n订单类型    "+v.type+(v.otherTypeDescription.isEmpty()?"":"    "+v.otherTypeDescription)
                +"\n下单时间    "+show(v.orderTime)+"    备注    "+v.remark
                +commercial(v)+"\n\n【完整操作流水】\n"+String.join("\n",v.lines());
    }
    public static String detail(OrderPublicView v) {
        String[] parts=sections(v);
        return "【订单进度】\n"+parts[0]+"\n【基本信息】\n"+parts[1]+"\n【处理记录】\n"+parts[2]+"\n【操作流水】\n"+parts[3];
    }
}
