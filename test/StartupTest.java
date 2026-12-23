import com.finance.advanced.BackupScheduler;
import com.finance.dao.*;
import com.finance.entity.*;
import com.finance.exception.*;
import com.finance.service.*;
import com.finance.ui.*;
import com.finance.ui.swing.*;
import com.finance.util.*;
import com.finance.util.OrderTime.Range;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import static com.finance.entity.Action.*;
import static com.finance.entity.AmountSourceType.*;
import static com.finance.entity.OrderStatus.*;
import static com.finance.entity.OrderType.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** IDEA 右键运行 main。所有写入均在本次新建的临时目录。 */
public final class StartupTest {
    private static int passed, failed;
    private static final List<String> results=new ArrayList<>();
    private static final String SENTINEL="987654.32", PASS="secret321";
    private static final LocalDate NOV=LocalDate.of(2025,11,1);
    private static final Range MONTH=new Range(NOV,NOV.plusDays(29));
    private static final LocalDateTime NOW=LocalDateTime.of(2025,12,2,10,20,30);
    private static Path root, data;
    private static UserService users;
    private static OrderService orders;
    private static ReportService reports;
    private static User boss,clerk,h1,h2;
    private static String id;

    private static void check(String name,boolean ok) {
        if (ok) passed++; else failed++;
        String line=(ok?"[PASS] ":"[FAIL] ")+name;
        System.out.println(line);
        results.add(line);
    }
    private static boolean rejects(Runnable run, Class<? extends BizException> expected) {
        try { run.run(); return false; }
        catch (BizException e) { return expected.isInstance(e); }
    }
    private static void denied(String name,Runnable run) { check(name,rejects(run,AuthException.class)); }
    private static void invalid(String name,Runnable run) { check(name,rejects(run,BizException.class)); }
    private static BigDecimal num(String s) { return new BigDecimal(s); }
    private static void login(String name) { users.login(name,PASS); }
    private static CreateOrder form(String customer,LocalDateTime time) {
        return new CreateOrder(customer,NORMAL,"应该清空",time,"");
    }
    private static void open() throws Exception {
        DataFileStorage storage=new DataFileStorage(data);
        DataStore store=storage.load();
        if (store==null) {
            store=DataInit.createDemoData();
            storage.save(store,"初始化\n");
        }
        UnitOfWork unit=new UnitOfWork(store,storage);
        users=new UserService(new MemoryUserDao(store),unit);
        OrderDao dao=new MemoryOrderDao(store);
        orders=new OrderService(unit,dao,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        reports=new ReportService(unit,dao,root.resolve("export"));
    }
    private static void security() throws Exception {
        String hash=PasswordUtil.hash(PASS);
        check("PBKDF2 加盐",hash.startsWith("pbkdf2$600000$") && !hash.equals(PasswordUtil.hash(PASS)));
        check("口令校验",PasswordUtil.matches(PASS,hash) && !PasswordUtil.matches("wrong",hash));
        LoginGuard guard=new LoginGuard();
        for (int i=0;i<5;i++) guard.recordFailure("user");
        check("第 5 次失败锁定",guard.lockedSecondsLeft("user")>0);
        guard.recordSuccess("user");
        check("成功清零",guard.lockedSecondsLeft("user")==0);
        check("首启无管理员",!users.hasAdmin());
        denied("向导前禁止登录",()->users.login("clerk01","123456"));
        users.createFirstAdmin("boss",PASS);
        invalid("禁止重复首启",()->users.createFirstAdmin("repeat",PASS));
        boss=users.login("boss",PASS);
        check("ID 精确检索",users.searchUsers(boss.getId(),true).size()==1);
        check("用户名宽匹配",users.searchUsers("HAND",false).size()==2);
        invalid("最后管理员不能删除",()->users.deleteUser(boss.getId()));
        invalid("最后管理员不能降级",()->users.changeRole(boss.getId(),Role.CLERK));
        User temp=users.createUserByAdmin("temp",PASS,Role.ADMIN);
        invalid("还有管理员时也不能删自己",()->users.deleteUser(boss.getId()));
        invalid("还有管理员时也不能改自己角色",()->users.changeRole(boss.getId(),Role.HANDLER));
        users.changeRole(temp.getId(),Role.CLERK);
        users.resetPassword(temp.getId());
        users.login("temp","123456");
        check("重置密码后强制修改",users.mustChange());
        denied("改密前禁止查单",()->orders.query(null,null,null,null,null));
        invalid("新密码不能沿用初始值",()->users.changePassword("123456","123456"));
        users.changePassword("123456",PASS);
        denied("改密后旧密码失效",()->users.login("temp","123456"));
        for (int i=0;i<4;i++) rejects(()->users.login("temp","oops"),AuthException.class);
        denied("锁定期间正确密码也被拒",()->login("temp"));
        login("boss"); users.deleteUser(temp.getId());
        for (String name:List.of("clerk01","handler01","handler02")) {
            users.login(name,"123456");
            check(name+" 强制改密",users.mustChange());
            users.changePassword("123456",PASS);
        }
        clerk=users.login("clerk01",PASS);
        h1=users.login("handler01",PASS);
        h2=users.login("handler02",PASS);
        login("boss");
        try (LedgerLock lock=LedgerLock.acquire(data.resolve("data.lock"))) {
            boolean blocked=false;
            try { LedgerLock.acquire(data.resolve("data.lock")).close(); }
            catch (IllegalStateException | IOException e) { blocked=true; }
            check("文件锁防多开",blocked);
        }
    }
    private static void boundaries() {
        invalid("无金额不得孤立存依据",()->orders.createAdmin(form("甲",null),null,CONTRACT,"HT"));
        invalid("首次金额必须选依据",()->orders.createAdmin(form("甲",null),num("1"),null,"HT"));
        invalid("首次编号必填",()->orders.createAdmin(form("甲",null),num("1"),CONTRACT,"  "));
        for (String raw:List.of("0","-1","0.004","99999999999.995"))
            invalid("拒绝 "+raw,()->orders.createAdmin(form("甲",null),num(raw),CONTRACT,"HT-PRIVATE"));
        for (String[] pair:new String[][]{{"123.456","123.46"},{"123.454","123.45"},{"0.005","0.01"},
                {"99999999999.994","99999999999.99"}})
            check("舍入 "+pair[0],Money.normalize(num(pair[0])).equals(num(pair[1])));
        invalid("客户必填",()->orders.create(form("  ",null)));
        invalid("补充说明必填",()->orders.create(new CreateOrder("甲",OTHER,"",null,"备注")));
        invalid("未来时间",()->orders.create(form("甲",NOW.plusNanos(1))));
        invalid("区间倒置",()->new Range(NOV.plusDays(1),NOV));
        invalid("无效日期",()->OrderTime.date("2025.2.29"));
        check("日期默认零点",OrderTime.parse("2025.11.1").equals(NOV.atStartOfDay()));
        check("秒级时间",NOW.equals(OrderTime.parse("2025-12-02 10:20:30")));
        check("登记命令无登记时间和金额",Arrays.stream(CreateOrder.class.getDeclaredFields())
                .noneMatch(f->f.getName().equals("createdAt") || f.getType()==BigDecimal.class));
    }
    private static void noChange(String key,Action action,String value) throws IOException {
        Path file=data.resolve("orders/"+key+".txt");
        String old=Files.readString(file),log=Files.readString(data.resolve("operation.log"));
        OrderPublicView before=orders.detail(key);
        boolean refused=rejects(()->orders.act(key,action,value),BizException.class);
        OrderPublicView after=orders.detail(key);
        check(before.status+" 拒绝 "+action+"，状态与流水不变",refused && before.status==after.status
                && before.lines().equals(after.lines()) && old.equals(Files.readString(file))
                && log.equals(Files.readString(data.resolve("operation.log"))));
    }
    private static void isolation(String name) {
        login(name);
        denied(name+" 禁止金额登记",()->orders.createAdmin(form("伪造",null),num(SENTINEL),CONTRACT,"HT-PRIVATE"));
        denied(name+" 禁止金额详情",()->orders.adminDetail(id));
        denied(name+" 禁止补录",()->orders.supplementAmount(id,num("2"),CONTRACT,"HT"));
        denied(name+" 禁止更正",()->orders.correctAmount(id,num("2"),CONTRACT,"HT","更正"));
        denied(name+" 禁止金额操作绕过",()->orders.act(id,PRICE,"2"));
        denied(name+" 禁止成员检索",()->users.searchUsers(""));
        denied(name+" 禁止新增成员",()->users.createUserByAdmin("x",PASS,Role.ADMIN));
        denied(name+" 禁止重置",()->users.resetPassword(boss.getId()));
        denied(name+" 禁止改角色",()->users.changeRole(h2.getId(),Role.ADMIN));
        denied(name+" 禁止删除",()->users.deleteUser(h2.getId()));
        denied(name+" 禁止报表及金额统计",()->reports.previewReport(MONTH));
        denied(name+" 禁止 PNG",()->reports.generateImages(MONTH));
        denied(name+" 禁止 HTML",()->reports.generateReport(MONTH));
        denied(name+" 禁止 CSV",()->reports.exportCsv());
        OrderPublicView v=orders.detail(id);
        check(name+" 公共详情无金额字段",v.getClass()==OrderPublicView.class &&
                Arrays.stream(v.getClass().getDeclaredFields()).noneMatch(f->f.getType()==BigDecimal.class));
        check(name+" 查询仅公共类型",orders.query(null,null,null,null,null).stream().allMatch(o->o.getClass()==OrderPublicView.class));
        String text=OrderText.detail(v)+OrderText.line(v);
        check(name+" 金额哨兵、金额流水均不可见",!text.contains(SENTINEL) && !text.contains("金额")
                && !text.contains("PRIVATE") && !orders.options(id).contains(PRICE)
                && v.history.stream().noneMatch(e->e.action==PRICE));
        check(name+" 数量概览可用",reports.counts(MONTH).total>0);
    }
    private static void protect() {
        login("boss");
        String state=orders.detail(id).status.toString();
        invalid(state+" 禁止删除处理员",()->users.deleteUser(h1.getId()));
        invalid(state+" 禁止改为管理员",()->users.changeRole(h1.getId(),Role.ADMIN));
        invalid(state+" 禁止改为接单员",()->users.changeRole(h1.getId(),Role.CLERK));
    }
    private static void flow() throws Exception {
        login("clerk01");
        id=orders.create(new CreateOrder("=客户,\"甲\"<script>",OTHER,"加印|蓝\\色",NOV.atStartOfDay(),"@备注\n第二行"));
        OrderPublicView v=orders.detail(id);
        check("首单编号及创建人",id.equals("O000001") && v.creator.equals("clerk01"));
        check("双时间分离",v.createdAt.equals(NOW) && v.orderTime.equals(NOV.atStartOfDay()));
        check("初始流水",v.history.size()==1 && v.history.get(0).from==null && v.history.get(0).to==NEW
                && v.history.get(0).actorId.equals(clerk.getId()) && v.history.get(0).time.equals(NOW));
        login("handler02");
        denied("处理员禁止登记",()->orders.create(form("甲",null)));
        for (Action a:List.of(ACCEPT,REJECT,CANCEL)) denied("处理员禁止"+a,()->orders.act(id,a,h1.getId()));
        login("boss");
        noChange(id,START,""); noChange(id,CLOSE,"说明"); noChange(id,REJECT,""); noChange(id,CANCEL,"");
        for (String target:List.of("",boss.getId(),clerk.getId(),"无效")) noChange(id,ACCEPT,target);
        invalid("未登记金额不能更正",()->orders.correctAmount(id,num("1"),CONTRACT,"HT","笔误"));
        invalid("补录必须选择依据",()->orders.supplementAmount(id,num("2"),null,"HT"));
        invalid("补录必须填写编号",()->orders.supplementAmount(id,num("2"),CONTRACT," "));
        orders.supplementAmount(id,num("123.456"),CONTRACT," HT-PRIVATE|1 ");
        invalid("不能重复补录",()->orders.supplementAmount(id,num("9"),CONTRACT,"HT"));
        invalid("更正必须有原因",()->orders.correctAmount(id,num("9"),CONTRACT,"HT"," "));
        invalid("更正必须有依据",()->orders.correctAmount(id,num("9"),null,"HT","笔误"));
        invalid("更正必须有编号",()->orders.correctAmount(id,num("9"),CONTRACT,"","笔误"));
        check("补录不改变状态，失败不追加记录",orders.adminDetail(id).status==NEW
                && orders.adminDetail(id).lines().size()==2 && orders.adminDetail(id).amountSourceReference.equals("HT-PRIVATE|1"));
        check("待接单补录并舍入",orders.adminDetail(id).amount.equals(num("123.46")));
        login("clerk01"); orders.act(id,ACCEPT,h1.getId());
        denied("接单员禁止取消已接单",()->orders.act(id,CANCEL,"原因"));
        denied("接单员禁止开始处理",()->orders.act(id,START,""));
        protect();
        noChange(id,ACCEPT,h2.getId()); noChange(id,CLOSE,"说明");
        orders.correctAmount(id,num("200"),CONFIRMED_QUOTATION,"Q-PRIVATE","笔误-PRIVATE");
        check("更正前后依据可追溯",OrderText.detail(orders.adminDetail(id)).contains("客户合同 HT-PRIVATE|1 → 已确认报价 Q-PRIVATE"));
        check("已接单金额流水",orders.adminDetail(id).lines().toString().contains("123.46 → 200.00"));
        login("handler02"); denied("非本人不可开始",()->orders.act(id,START,""));
        login("handler01"); orders.act(id,START,""); noChange(id,NOTE," "); noChange(id,HOLD,""); noChange(id,CLOSE,"");
        login("boss");
        invalid("缺少处理记录禁止结单",()->orders.confirmClose(orders.adminDetail(id),"完成"));
        check("无处理记录不提供结单",!orders.options(id).contains(CLOSE));
        login("handler01");
        orders.act(id,NOTE,"<记录>&\n完成第一步");
        login("clerk01");
        for (Action a:List.of(NOTE,CLOSE,HOLD,CANCEL)) denied("接单员禁止"+a,()->orders.act(id,a,"理由"));
        login("handler02");
        for (Action a:List.of(NOTE,CLOSE,HOLD)) denied("非本人禁止"+a,()->orders.act(id,a,"理由"));
        protect(); orders.correctAmount(id,num("300"),CONTRACT,"HT-PRIVATE2","补充合同");
        check("处理中金额维护",orders.adminDetail(id).amount.equals(num("300.00")));
        login("handler01"); orders.act(id,HOLD,"等待确认");
        noChange(id,CLOSE,"说明"); protect(); orders.correctAmount(id,num(SENTINEL),CONFIRMED_QUOTATION,"=<Q-PRIVATE>","修订-PRIVATE");
        check("挂起维护及处理中统计",orders.adminDetail(id).amount.equals(num(SENTINEL))
                && reports.counts(MONTH).processing==1 && reports.counts(MONTH).handlers.get("handler01").processing==1);
        invalid("管理员不能结清挂起订单",()->orders.confirmClose(orders.adminDetail(id),"完成"));
        isolation("clerk01"); isolation("handler02");
        denied("非本人禁止恢复",()->orders.act(id,RESUME,""));
        login("handler01"); orders.act(id,RESUME,""); orders.act(id,NOTE,"继续处理");
        check("被指派人看不到结单",!orders.options(id).contains(CLOSE));
        denied("被指派人不能直接结单",()->orders.act(id,CLOSE,"已交付"));
        login("boss");
        check("管理员可以审核已交付订单",orders.options(id).contains(CLOSE));
        OrderAdminView review=orders.adminDetail(id);
        noChange(id,CLOSE,"绕过审核");
        invalid("结单必须填写说明",()->orders.confirmClose(review,"  "));
        login("handler01");
        denied("已有管理员快照也不能越权",()->orders.confirmClose(review,"已交付"));
        login("boss");
        orders.confirmClose(review,"验收完成");
        invalid("不得重复提交审核",()->orders.confirmClose(review,"重复"));
        login("handler01");
        v=orders.detail(id);
        check("接单人和时间",v.accepted.actor.equals("clerk01") && v.accepted.time.equals(NOW));
        check("开始处理人与时间",v.started.actor.equals("handler01") && v.started.time.equals(NOW));
        check("记录追加与快照",v.records.size()==2 && v.records.get(1).actorId.equals(h1.getId())
                && v.records.get(1).time.equals(NOW) && v.records.get(1).text.equals("继续处理"));
        check("结单人和说明",v.closed.actor.equals("boss") && v.closed.text.equals("验收完成") && v.closed.time.equals(NOW));
        check("主流程历史完整",v.history.size()==8 && v.closed.from==PROCESSING && v.closed.to==CLOSED);
        login("boss");
        check("含四次维护的完整流水",orders.adminDetail(id).lines().size()==12);
        for (Action a:List.of(ACCEPT,START,CLOSE,CANCEL,NOTE,REJECT,HOLD,RESUME)) noChange(id,a,h2.getId());
        invalid("已结单禁止更正金额",()->orders.correctAmount(id,num("1"),CONTRACT,"HT","笔误"));
    }
    private static void branches() throws Exception {
        String reject=orders.createAdmin(new CreateOrder("+拒单",OTHER,"第二种",NOV.atTime(10,0),"备注"),num("123.456"),CONTRACT,"HT-PRIVATE");
        check("首次录入依据与操作人",orders.adminDetail(reject).amountSourceType==CONTRACT
                && orders.adminDetail(reject).amountRecordedBy.equals("boss") && orders.adminDetail(reject).amountRecordedAt.equals(NOW));
        check("管理员登记舍入",orders.adminDetail(reject).amount.equals(num("123.46")));
        orders.act(reject,REJECT,"无法受理");
        check("拒单留痕",orders.detail(reject).stopped.text.equals("无法受理"));
        noChange(reject,ACCEPT,h1.getId()); noChange(reject,REJECT,"再拒单");
        invalid("已拒单禁止更正金额",()->orders.correctAmount(reject,num("1"),CONTRACT,"HT","笔误"));
        String cancel=orders.createAdmin(form("-取消",NOV.plusDays(29).atTime(23,59,59)),num("100"),CONTRACT,"HT-PRIVATE");
        login("clerk01"); orders.act(cancel,CANCEL,"客户取消");
        login("boss"); noChange(cancel,CANCEL,"重复"); noChange(cancel,ACCEPT,h1.getId());
        invalid("已取消禁止更正金额",()->orders.correctAmount(cancel,num("1"),CONTRACT,"HT","笔误"));
        String blank=orders.createAdmin(form("未填",NOV.plusDays(12).atTime(12,0)),null,null,"");
        check("无金额也能登记",orders.adminDetail(blank).amountRecordedAt==null);
        login("clerk01");
        check("首次录入依据不泄露",!OrderText.detail(orders.detail(reject)).contains("PRIVATE"));
        login("boss");
        check("非其他类型清空补充说明",orders.detail(blank).otherTypeDescription.isEmpty());
        for (OrderStatus target:List.of(ACCEPTED,PROCESSING,ON_HOLD)) {
            String key=orders.create(form("旁路",null));
            orders.act(key,ACCEPT,h2.getId());
            if (target!=ACCEPTED) orders.act(key,START,"");
            if (target==ON_HOLD) orders.act(key,HOLD,"阻塞");
            orders.act(key,CANCEL,"取消原因");
            OrderPublicView v=orders.detail(key);
            check("管理员取消"+target,v.status==CANCELLED && v.stopped.from==target && v.stopped.actor.equals("boss"));
        }
        String key=orders.create(form("管理代办",null));
        orders.act(key,ACCEPT,h2.getId()); orders.act(key,START,"");
        OrderAdminView prior=orders.adminDetail(key);
        orders.act(key,NOTE,"管理员记录");
        invalid("已记录但无金额不能结单",()->orders.confirmClose(orders.adminDetail(key),"完成"));
        check("缺金额无结单选项",!orders.options(key).contains(CLOSE));
        orders.supplementAmount(key,num("9"),CONTRACT,"HT");
        OrderAdminView priced=orders.adminDetail(key);
        orders.correctAmount(key,num("9"),CONTRACT,"HT2","更正编号");
        invalid("依据变化必须重新审核",()->orders.confirmClose(priced,"完成"));
        invalid("不可使用早期记录",()->orders.confirmClose(prior,"完成"));
        OrderAdminView beforeNote=orders.adminDetail(key);
        orders.act(key,NOTE,"交付完成");
        invalid("新增记录后必须重新审核",()->orders.confirmClose(beforeNote,"完成"));
        orders.confirmClose(orders.adminDetail(key),"兜底");
        OrderPublicView v=orders.detail(key);
        check("代办不改归属",v.handler.equals("handler02") && v.closed.actor.equals("boss")
                && v.records.get(0).actor.equals("boss") && v.started.actor.equals("boss"));
        invalid("结单后不得补录",()->orders.supplementAmount(key,num("9"),CONTRACT,"HT"));
        users.deleteUser(h2.getId());
        check("删除后保留处理人",orders.detail(key).handler.equals("handler02"));
        invalid("历史用户名不复用",()->users.createUserByAdmin("handler02",PASS,Role.CLERK));
        String late=orders.create(form("最后补录",NOV.minusDays(1).atTime(23,59,59)));
        check("最近按登记时间排序，同秒按单号倒序",orders.query(null,null,null,null,null).get(0).id.equals(late));
        check("任意组合筛选",orders.query(MONTH,CLOSED,"客户",OTHER,h1.getId()).size()==1);
        OrderReport r=reports.previewReport(MONTH);
        check("首日零点与末日最后一秒",r.stats.total==4 && r.rows.stream().anyMatch(x->x.id.equals(cancel)));
        check("11 月下单 12 月结单归 11 月",r.stats.closed==1 && r.rows.stream().anyMatch(x->x.id.equals(id))
                && reports.previewReport(new Range(NOV.plusMonths(1),NOW.toLocalDate())).rows.stream().noneMatch(x->x.id.equals(id)));
        check("状态计数与结单率",r.stats.states.values().stream().mapToInt(x->x).sum()==4 && r.stats.rate().equals("25.0%")
                && r.stats.states.get(REJECTED)==1 && r.stats.states.get(CANCELLED)==1);
        check("拒单和取消只计总额",r.total.equals(num("987877.78")) && r.closed.equals(num(SENTINEL)));
        check("未填笔数",r.missing==1);
        check("其他说明不拆组",r.stats.types.get(OTHER)==2 && r.types.get(OTHER).equals(num("987777.78")));
        check("按处理人汇总",r.stats.handlers.get("handler01").closed==1);
        check("按月汇总",r.stats.months.get(YearMonth.from(NOV)).total==4 && r.stats.months.get(YearMonth.from(NOV)).closed==1);
        check("大额排行",r.largest.size()==3 && r.largest.get(0).id.equals(id));
        OrderStats empty=reports.counts(new Range(NOV.minusYears(2),NOV.minusYears(2)));
        check("空区间和实时快照",empty.total==0 && empty.rate().equals("—") && empty.waiting==2 && r.stats.waiting==2);
        Path html=reports.generateReport(MONTH),csv=reports.exportCsv();
        var pictures=reports.generateImages(MONTH);
        var firstPage=javax.imageio.ImageIO.read(pictures.get(0).toFile());
        check("PNG 报表可解码且为 A4 比例",firstPage.getWidth()==1600 && firstPage.getHeight()==2264);
        check("空区间亦可生成图片",reports.generateImages(new Range(NOV.minusYears(2),NOV.minusYears(2))).size()==1);
        check("重复导出保留旧图",!pictures.equals(reports.generateImages(MONTH)) && Files.exists(pictures.get(0)));
        String web=Files.readString(html), sheet=Files.readString(csv);
        check("HTML 生成且含金额与补充说明",web.contains(SENTINEL) && web.contains("加印|蓝\\色") && web.contains(OrderReport.RULE));
        check("HTML 依据转义",web.contains("已确认报价 =&lt;Q-PRIVATE&gt;") && !web.contains("<Q-PRIVATE>"));
        check("CSV 依据列和公式防护",sheet.contains("合同或报价编号") && sheet.contains("'=<Q-PRIVATE>"));
        check("HTML 转义",!web.contains("<script>") && web.contains("&lt;script&gt;") && web.contains("&lt;记录&gt;&amp;"));
        check("报表不覆盖",!html.equals(reports.generateReport(MONTH)) && Files.exists(html));
        check("CSV 含 BOM、双时间和金额",sheet.startsWith("\uFEFF订单号") && sheet.contains(SENTINEL)
                && sheet.contains("2025-11-01 00:00:00") && sheet.contains("2025-12-02 10:20:30"));
        check("CSV 逗号、引号、换行和公式防护",sheet.contains("\"'=客户,\"\"甲\"\"<script>\"")
                && sheet.contains("\"'+拒单\"") && sheet.contains("\"'-取消\"") && sheet.contains("\"'@备注\n第二行\""));
        System.out.println("HTML "+html+"\nCSV "+csv);
    }
    private static boolean damaged(Path folder) {
        try { new DataFileStorage(folder).load(); return false; }
        catch (IOException ex) { return true; }
    }
    private static void persistence() throws Exception {
        List<String> history=orders.adminDetail(id).lines();
        int count=orders.query(null,null,null,null,null).size();
        open(); login("boss");
        OrderAdminView v=orders.adminDetail(id);
        check("重启状态和处理记录",v.status==CLOSED && v.records.size()==2 && v.records.get(0).text.contains("\n"));
        check("重启金额与流水",history.equals(v.lines()) && v.amount.equals(num(SENTINEL)));
        check("重启保留依据、操作者及原因",v.amountSourceType==CONFIRMED_QUOTATION
                && v.amountSourceReference.equals("=<Q-PRIVATE>") && v.amountRecordedBy.equals("boss")
                && v.amountRecordedAt.equals(NOW) && v.lines().toString().contains("修订-PRIVATE"));
        check("重启双时间与特殊字符",v.orderTime.equals(NOV.atStartOfDay()) && v.createdAt.equals(NOW)
                && v.otherTypeDescription.equals("加印|蓝\\色"));
        Path log=data.resolve("operation.log"), seq=data.resolve("sequence.txt");
        String original=Files.readString(log), serial=Files.readString(seq);
        check("操作日志有操作人且无数值",original.contains("boss | 结单 "+id) && !original.contains(SENTINEL) && !original.contains("PRIVATE"));
        Files.writeString(log,"模拟并发变动");
        invalid("写入冲突拒绝提交",()->orders.create(form("回滚",null)));
        check("内存与序号回滚",orders.query(null,null,null,null,null).size()==count && serial.equals(Files.readString(seq)));
        Files.writeString(log,original);
        check("断点续编不重号",orders.create(form("续编",null)).equals(DataStore.id(count+1)));
        Path pending=Files.createDirectory(data.resolve(".pending"));
        Files.copy(seq,pending.resolve("0"));
        Files.writeString(pending.resolve("index"),"1sequence.txt\n0orders/O999999.txt\n");
        Files.writeString(seq,"中途断电");
        Files.writeString(data.resolve("orders/O999999.txt"),"未提交");
        open(); login("boss");
        check("模拟中断后恢复文件并撤销新增",!Files.exists(pending) && !Files.exists(data.resolve("orders/O999999.txt"))
                && orders.query(null,null,null,null,null).size()==count+1);
        Path backups=Files.createDirectories(root.resolve("backup"));
        Path legacy=Files.createDirectory(backups.resolve("legacy-ledger-20240101"));
        for (int i=0;i<50;i++) Files.createDirectory(backups.resolve(String.format(Locale.ROOT,"orders-20000101-%06d",i)));
        BackupScheduler scheduler=new BackupScheduler(data,backups);
        scheduler.backupOnce(); scheduler.backupOnce(); scheduler.stop();
        BackupScheduler restarted=new BackupScheduler(data,backups);
        restarted.backupOnce(); restarted.stop();
        check("重启去重，数据不变不重复备份",Files.exists(backups.resolve("orders-20000101-000001")));
        check("写入部分文件后发生故障，恢复原文件并撤销新增",TransactionSmoke.verify(root.resolve("interrupt")));
        try (Stream<Path> files=Files.list(backups)) {
            check("自动备份轮转且保护历史目录",files.count()==51 && Files.exists(legacy)
                    && !Files.exists(backups.resolve("orders-20000101-000000")) && Files.exists(backups.resolve("orders-20000101-000001")));
        }
        try (Stream<Path> files=Files.list(backups)) {
            Path copy=files.filter(p->Files.exists(p.resolve("users.txt"))).findFirst().orElseThrow();
            DataStore restored=new DataFileStorage(copy).load();
            check("从自动备份重新加载",restored.getOrders().get(id).events.size()==12 && restored.getOrders().size()==count+1);
        }
        Path legacyTest=Files.createDirectory(root.resolve("legacy-test"));
        Files.createDirectory(legacyTest.resolve("bills/"));
        check("检测旧目录",damaged(legacyTest));
        Path other=Files.createDirectory(root.resolve("legacy-test2"));
        Path marker=Files.writeString(other.resolve("accounts.txt"),"原样保留");
        check("检测旧文件且不改写",damaged(other) && Files.readString(marker).equals("原样保留"));
        Path target=data.resolve("orders/"+id+".txt");
        String raw=Files.readString(target);
        check("旧版无金额结单保留原处理员及结单状态",AmountCodecSmoke.legacyClosed());
        check("旧单更正可读，拒绝无原因、无编号、未确认报价等错误格式",AmountCodecSmoke.verify());
        Files.writeString(target,"残缺");
        check("识别损坏且保留现场",damaged(data) && Files.readString(target).equals("残缺"));
        Files.writeString(target,raw);
        check("恢复后可读",!damaged(data));
    }
    private static void interfaces() throws Exception {
        try (Services s=Services.boot(root)) {
            s.userService.login("boss",PASS);
            String current=s.orders.createAdmin(form("星河设计",null),num(SENTINEL),CONTRACT,"HT-PRIVATE");
            s.orders.act(current,ACCEPT,h1.getId());
            s.orders.act(current,START,"");
            s.orders.act(current,NOTE,"样稿已确认");
            String pending=s.orders.createAdmin(new CreateOrder("云杉工坊",URGENT,"",null,"优先安排"),num("5280"),CONTRACT,"HT-PRIVATE");
            s.userService.logout();
            for (String name:List.of("clerk01","handler01","boss")) {
                String input="1\n"+name+"\n"+PASS+"\n2\n"+id+"\n3\n1\n2025.11.1\n2025-11-30\n0\n\n0\n0\n0\n0\n";
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                new ConsoleMenu(s,new ByteArrayInputStream(input.getBytes(UTF_8)),new PrintStream(buffer,true,"UTF-8")).start();
                String text=buffer.toString("UTF-8");
                boolean admin=name.equals("boss");
                check("控制台菜单、查询、详情与概览 "+name,text.contains("操作流水") && text.contains("共 4 单")
                        && text.contains(SENTINEL)==admin && text.contains("金额")==admin && text.contains("PRIVATE")==admin && text.contains("导出")==admin);
                User me=s.userService.login(name,PASS);
                check("Swing 页面与权限 "+name,SwingSmoke.verify(s,me,SENTINEL,root));
                s.userService.logout();
            }
            String changes="1\nboss\n"+PASS+"\n14\n"+pending+"\n5999.5\n2\nQ-TEST\n修订\n0\n0\n";
            new ConsoleMenu(s,new ByteArrayInputStream(changes.getBytes(UTF_8)),new PrintStream(new ByteArrayOutputStream())).start();
            s.userService.login("boss",PASS);
            check("控制台更正约定金额及依据",s.orders.adminDetail(pending).amount.equals(num("5999.50"))
                    && s.orders.adminDetail(pending).amountSourceReference.equals("Q-TEST"));
            s.userService.logout();
            String script="1\nclerk01\n"+PASS+"\n6\n"+pending+"\n1\n0\n1\nhandler01\n"+PASS
                    +"\n9\n"+pending+"\n10\n"+pending+"\n已复核\n11\n0\n0\n";
            ByteArrayOutputStream output=new ByteArrayOutputStream();
            new ConsoleMenu(s,new ByteArrayInputStream(script.getBytes(UTF_8)),new PrintStream(output,true,"UTF-8")).start();
            s.userService.login("boss",PASS);
            String handlerOutput=output.toString("UTF-8");
            check("控制台处理员不能输入隐藏菜单结单",s.orders.detail(pending).status==PROCESSING
                    && !handlerOutput.contains("11.结单") && !handlerOutput.contains("金额")
                    && handlerOutput.contains("请选择菜单中的操作"));
            s.userService.logout();
            String close="1\nboss\n"+PASS+"\n11\n"+pending+"\n取消\n11\n"+pending+"\n确认\n已完成\n0\n0\n";
            output.reset();
            new ConsoleMenu(s,new ByteArrayInputStream(close.getBytes(UTF_8)),new PrintStream(output,true,"UTF-8")).start();
            String adminOutput=output.toString("UTF-8");
            check("控制台可核对记录、金额依据并取消",adminOutput.contains("已取消结单")
                    && adminOutput.contains("已复核") && adminOutput.contains("5999.50") && adminOutput.contains("Q-TEST"));
            s.userService.login("boss",PASS);
            OrderAdminView done=s.orders.adminDetail(pending);
            check("控制台跨角色接单到结单",done.status==CLOSED && done.records.size()==1
                    && done.closed.actor.equals("boss") && done.closed.text.equals("已完成"));
            check("当月在办订单仍可查看",s.orders.adminDetail(current).amount.equals(num(SENTINEL)));
        }
    }
    public static void main(String[] args) throws Exception {
        root=Files.createTempDirectory("order-check-");
        data=root.resolve("data");
        System.out.println("订单管理系统启动测试 "+root);
        open(); security(); boundaries(); flow(); branches(); persistence(); interfaces();
        String summary="==== 结果："+passed+" 通过 / "+failed+" 失败 ====";
        results.add(summary);
        Files.write(root.resolve("checks.txt"),results,UTF_8);
        System.out.println(summary);
        if (failed>0) System.exit(1);
    }
}

