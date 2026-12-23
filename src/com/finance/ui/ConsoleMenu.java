package com.finance.ui;

import com.finance.entity.*;
import com.finance.exception.BizException;
import com.finance.service.*;
import com.finance.ui.swing.Services;
import com.finance.util.OrderTime;
import com.finance.util.OrderTime.Range;
import java.io.*;
import java.time.*;
import java.util.*;

public final class ConsoleMenu {
    private final Services s;
    private final ConsoleIO io;
    private final PrintStream out;
    private Role role;

    public ConsoleMenu(Services services) { this(services,System.in,System.out); }
    public ConsoleMenu(Services services,InputStream in,PrintStream out) {
        s=services; io=new ConsoleIO(in,out); this.out=out;
    }
    private void safely(Runnable action) {
        try { action.run(); }
        catch (BizException ex) { out.println("[提示] "+ex.getMessage()); }
    }
    public void start() {
        out.println("============ 订单管理系统 ============");
        try {
            while (!s.userService.hasAdmin()) safely(()->{
                out.println("【首次启动】请创建管理员");
                s.userService.createFirstAdmin(io.readLine("用户名："),io.password("密码（至少 6 位）："));
            });
            while (io.readInt("\n1.登录   0.退出\n请选择：",0,1)!=0) safely(this::login);
        } catch (NoSuchElementException end) { out.println("输入已结束"); }
        finally { s.userService.logout(); }
    }
    private void login() {
        User me=s.userService.login(io.readLine("用户名："),io.password("密码："));
        role=me.getRole();
        try {
            if (s.userService.mustChange()) {
                out.println("请先修改初始密码");
                password();
            }
            out.println("欢迎 "+me.getUsername()+"（"+role.getLabel()+"）");
            boolean admin=role==Role.ADMIN;
            while (true) {
                out.println("\n1.查询订单   2.详情与流水   3.概览   4.修改密码");
                if (role!=Role.HANDLER) out.println("5.登记订单   6.接单   7.拒单   8.取消订单");
                if (role!=Role.CLERK) out.println("9.开始处理   10.添加处理记录"
                        +(admin?"   11.结单审核":"")+"   12.挂起   13.恢复");
                if (admin) out.println("14.订单金额管理   15.订单报表   16.导出 CSV   17.成员管理");
                int n=io.readInt("0.退出登录\n请选择：",0,17);
                if (n==0) return;
                if ((!admin && (n==11 || n>=14)) || (role==Role.HANDLER && n>=5 && n<=8)
                        || (role==Role.CLERK && n>=9)) { out.println("请选择菜单中的操作"); continue; }
                safely(()->run(n));
            }
        } finally { s.userService.logout(); }
    }
    private String id() { return io.readLine("订单号：").toUpperCase(Locale.ROOT); }
    private void run(int n) {
        switch (n) {
            case 1: query(); return;
            case 2: out.println(OrderText.detail(s.orders.detail(id()))); return;
            case 3:
                LocalDate now=LocalDate.now();
                Range month=new Range(now.withDayOfMonth(1),now);
                OrderStats c=s.reportService.counts(month);
                out.println("当前待接单 "+c.waiting+"   已接单 "+c.accepted+"   处理中（含挂起） "+c.processing);
                out.println("本月登记 "+c.total+"   其中已结单 "+c.closed+"   结单率 "+c.rate());
                if (role==Role.ADMIN) {
                    OrderReport r=s.reportService.previewReport(month);
                    out.println("本月登记订单约定金额合计 "+r.total+"   其中已结单约定金额合计 "+r.closed+"   "+r.missingText());
                }
                return;
            case 4: password(); return;
            case 5:
                String name=io.readLine("客户名称：");
                OrderType type=choose("订单类型",OrderType.values(),false);
                String extra=type==OrderType.OTHER?io.readLine("其他类型补充说明："):"";
                CreateOrder form=new CreateOrder(name,type,extra,OrderTime.parse(
                        io.readLine("下单时间（日期或 yyyy-MM-dd HH:mm:ss，留空为现在）：")),io.readLine("备注："));
                String created=role==Role.ADMIN?register(form):s.orders.create(form);
                out.println("[登记成功] "+OrderText.line(s.orders.detail(created)));
                return;
            case 6: operate(Action.ACCEPT); break;
            case 7: operate(Action.REJECT); break;
            case 8: operate(Action.CANCEL); break;
            case 9: operate(Action.START); break;
            case 10: operate(Action.NOTE); break;
            case 12: operate(Action.HOLD); break;
            case 13: operate(Action.RESUME); break;
            case 11:
                OrderAdminView review=s.orders.adminDetail(id());
                String blocker=review.closeBlocker();
                if (!blocker.isEmpty()) throw new BizException(blocker);
                out.println("【结单审核】 "+review.id+"    "+review.status);
                out.println(OrderText.review(review));
                if (!"确认".equals(io.readLine("已核对交付流程、约定总额与依据，结单后永久只读。输入“确认”继续，其他输入取消："))) {
                    out.println("已取消结单");
                    return;
                }
                s.orders.confirmClose(review,io.readLine("结单说明（公开，勿填金额或合同编号）："));
                break;
            case 14: manageAmount(id()); break;
            case 15: report(); return;
            case 16: out.println("已导出 "+s.reportService.exportCsv()); return;
            case 17: members(); return;
            default: throw new BizException("请选择菜单中的操作");
        }
        out.println("[完成] 操作成功");
    }
    private void operate(Action a) {
        String key=id();
        if (!s.orders.options(key).contains(a)) throw new BizException("当前状态或处理人不允许此操作");
        String input=a==Action.ACCEPT?handler(false):a.needsText()
                ?io.readLine(a==Action.NOTE?"处理记录：":a+"原因："):"";
        s.orders.act(key,a,input);
    }
    private String register(CreateOrder form) {
        var amount=io.amount(true);
        if (amount==null) return s.orders.create(form);
        return s.orders.createAdmin(form,amount,choose("金额依据",AmountSourceType.values(),false),
                io.readLine("合同或报价编号："));
    }
    private void manageAmount(String key) {
        OrderAdminView v=s.orders.adminDetail(key);
        if (v.status.terminal()) throw new BizException("订单已结束，约定金额只读");
        out.println(v.amount==null?"补录金额":"更正金额    原约定总额 "+v.amount+" 元    "+v.amountBasis());
        var amount=io.amount(false);
        AmountSourceType type=choose("金额依据",AmountSourceType.values(),false);
        String ref=io.readLine("合同或报价编号：");
        if (v.amount==null) s.orders.supplementAmount(key,amount,type,ref);
        else s.orders.correctAmount(key,amount,type,ref,io.readLine("更正原因："));
    }
    private void password() {
        s.userService.changePassword(io.password("原密码："),io.password("新密码（至少 6 位）："));
        out.println("[完成] 密码已修改");
    }
    private <T> T choose(String title,T[] items,boolean all) {
        if (all) out.print("0.全部  ");
        for (int i=0;i<items.length;i++) out.print((i+1)+"."+items[i]+"  ");
        int n=io.readInt("\n"+title+"：",all?0:1,items.length);
        return n==0?null:items[n-1];
    }
    private String handler(boolean all) {
        Map<String,String> names=s.orders.handlers(all);
        if (names.isEmpty()) {
            if (all) return null;
            throw new BizException("暂无处理员，请联系管理员");
        }
        String value=choose("处理人",names.values().toArray(new String[0]),all);
        for (Map.Entry<String,String> e:names.entrySet()) if (e.getValue().equals(value)) return e.getKey();
        return null;
    }
    private Range range() {
        LocalDate now=LocalDate.now();
        String a=io.readLine("下单起始日（yyyy-MM-dd 或 yyyy.M.d，默认月初）：");
        String b=io.readLine("下单截止日（默认今天）：");
        return new Range(a.isBlank()?now.withDayOfMonth(1):OrderTime.date(a),b.isBlank()?now:OrderTime.date(b));
    }
    private void query() {
        List<OrderPublicView> rows=s.orders.query(range(),choose("状态",OrderStatus.values(),true),
                io.readLine("客户关键字："),choose("类型",OrderType.values(),true),handler(true));
        rows.forEach(v->out.println(OrderText.line(v)));
        out.println("共 "+rows.size()+" 单");
    }
    private void report() {
        Range period=range();
        OrderReport r=s.reportService.previewReport(period);
        out.println(OrderReport.RULE);
        out.println("登记 "+r.stats.total+"   结单率 "+r.stats.rate()+"   各状态 "+r.stats.states);
        out.println("登记订单约定金额合计 "+r.total+"   其中已结单约定金额合计 "+r.closed+"   "+r.missingText());
        r.types.forEach((k,v)->out.println(k+"  "+r.stats.types.get(k)+" 单   "+v));
        r.stats.months.forEach((k,v)->out.println(k+"   新登记订单 "+v.total+"   其中已结单 "+v.closed));
        r.stats.handlers.forEach((k,v)->out.println(k+"   处理中（含挂起） "+v.processing+"   已结单 "+v.closed));
        out.println("大额订单排行");
        r.largest.forEach(v->out.println(OrderText.line(v)));
        int format=io.readInt("1.生成 HTML   2.生成 PNG 图片   0.返回：",0,2);
        if(format==1) out.println(s.reportService.generateReport(period));
        if(format==2) s.reportService.generateImages(period).forEach(out::println);
    }
    private void members() {
        int n=io.readInt("1.全部  2.新增  3.更改角色  4.删除  5.重置密码  6.检索：",1,6);
        if (n==1 || n==6) {
            boolean byId=n==6 && io.readInt("1.按 ID  2.按用户名：",1,2)==1;
            s.userService.searchUsers(n==1?"":io.readLine("关键词："),byId)
                    .forEach(u->out.println(u.getId()+"   "+u.getUsername()+"   "+u.getRole().getLabel()));
            return;
        }
        if (n==2) s.userService.createUserByAdmin(io.readLine("用户名："),io.password("密码："),role());
        else {
            String key=io.readLine("成员 ID：").toUpperCase(Locale.ROOT);
            if (n==3) s.userService.changeRole(key,role());
            if (n==4 && io.readInt("1.确认删除   0.返回：",0,1)==1) s.userService.deleteUser(key);
            if (n==5) { s.userService.resetPassword(key); out.println("已重置为 123456，下次登录须改密"); }
        }
        out.println("操作结束");
    }
    private Role role() {
        return Role.values()[io.readInt("1.管理员   2.接单员   3.处理员：",1,3)-1];
    }
}
