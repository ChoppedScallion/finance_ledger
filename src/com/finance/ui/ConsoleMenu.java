package com.finance.ui;

import com.finance.context.UserContext;
import com.finance.entity.Account;
import com.finance.entity.Bill;
import com.finance.entity.BillStatus;
import com.finance.entity.Category;
import com.finance.entity.Direction;
import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.BizException;
import com.finance.service.AccountService;
import com.finance.service.BillService;
import com.finance.service.CategoryService;
import com.finance.service.Permissions;
import com.finance.service.ReportService;
import com.finance.service.UserService;
import com.finance.util.CsvExporter;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 控制台菜单：把用户操作翻译成 Service 调用，并统一处理异常。 */
public class ConsoleMenu {

    private static final BigDecimal LOW_BALANCE = new BigDecimal("500");   // 余额预警阈值

    private final UserService userService;
    private final AccountService accountService;
    private final CategoryService categoryService;
    private final BillService billService;
    private final ReportService reportService;

    public ConsoleMenu(UserService userService, AccountService accountService,
                       CategoryService categoryService, BillService billService,
                       ReportService reportService) {
        this.userService = userService;
        this.accountService = accountService;
        this.categoryService = categoryService;
        this.billService = billService;
        this.reportService = reportService;
    }

    /** 入口：首次启动向导 + 登录 / 注册循环。 */
    public void start() {
        System.out.println("============ 财务收支记账系统 ============");
        safely(this::setupFirstAdmin);//异常处理 + 启动向导
        while (true) {
            System.out.println("\n1. 登录    2. 注册    0. 退出");
            int choice = ConsoleIO.readInt("请选择：", 0, 2);//这里讲io封装，压缩代码，提高复用性 0~2
            if (choice == 0) {
                System.out.println("再见！");
                return;
            }
            if (choice == 1) {
                safely(this::doLogin);
            } else {
                safely(this::doRegister);
            }
        }
    }

    /**
     * 首次启动向导：系统里还没有管理员时，引导设置第一位管理员。
     * 管理员账号不写在代码里，现场设置，避免人人皆知的初始口令。
     */
    private void setupFirstAdmin() {
        if (userService.hasAdmin()) {
            return;
        }
        System.out.println("\n【首次启动】系统还没有管理员，请先设置管理员账号。");
        while (true) {
            String username = ConsoleIO.readLine("设置管理员用户名：");
            String password = ConsoleIO.readLine("设置管理员密码（至少 6 位）：");
            try {
                User admin = userService.createFirstAdmin(username, password);
                System.out.println("[完成] 管理员 " + admin.getUsername() + " 已创建，请登录。");
                return;
            } catch (BizException e) {
                System.out.println("[提示] " + e.getMessage() + "，请重新设置");
            }
        }
    }

    /**
     * 统一异常兜底。
     * catch 顺序：先子类 BizException，再父类 RuntimeException。
     */
    private void safely(Runnable action) {
        try {
            action.run();
        } catch (BizException e) {
            System.out.println("[提示] " + e.getMessage());
        } catch (RuntimeException e) {
            System.out.println("[系统错误] 本次操作未完成，详细信息如下：");
            e.printStackTrace();
        }
    }

    private void doLogin() {
        User user = userService.login(ConsoleIO.readLine("用户名："), ConsoleIO.readLine("密码："));
        UserContext.login(user);//登录成功后，记录登录用户到静态变量currentUser
        System.out.println("登录成功，欢迎 " + user.getUsername() + "（" + user.getRole().getLabel() + "）");//user.getRole() 获取到枚举类的ADMIN或USER
        try {
            if (userService.isUsingDefaultPassword(user)) {
                System.out.println("您的密码还是初始密码，先改掉再进来。");
                changeMyPassword(user);
            }
            mainMenu();
        } finally {
            UserContext.logout();   // 无论正常退出还是异常，都清除登录状态
        }
    }

    private void doRegister() {
        userService.register(ConsoleIO.readLine("设置用户名："), ConsoleIO.readLine("设置密码（至少 6 位）："));
        System.out.println("注册成功，账号角色为「普通用户」，请登录。");
    }

    /**
     * 主菜单：按登录角色动态组装，没有权限的项直接不显示。
     * 序号保持固定（1-6 全员可见，7-10 仅管理员），隐藏的只是无权项。
     */
    //TODO 登录后的主菜单
    private void mainMenu() {
        User me = UserContext.getCurrentUser();
        boolean isAdmin = me.getRole() == Role.ADMIN;
        while (true) {
            List<String> labels = new ArrayList<>();
            List<Integer> codes = new ArrayList<>();
            addMenu(labels, codes, "录入收入", 1);
            addMenu(labels, codes, "录入支出", 2);
            addMenu(labels, codes, "作废单据", 3);
            addMenu(labels, codes, "查询单据", 4);
            addMenu(labels, codes, "账户余额", 5);
            addMenu(labels, codes, "修改密码", 6);
            if (isAdmin) {
                addMenu(labels, codes, "收支报表", 7);
                addMenu(labels, codes, "导出CSV", 8);
                addMenu(labels, codes, "用户管理", 9);
                addMenu(labels, codes, "新增账户", 10);
            }
            addMenu(labels, codes, "退出登录", 0);

            System.out.println("\n----------- 主菜单（" + me.getUsername() + "）-----------");
            printMenu(labels, codes);
            int choice = ConsoleIO.readInt("请选择：", 0, 10);
            if (!codes.contains(choice)) {
                System.out.println("[提示] 没有这个选项，请输入菜单中列出的序号");
                continue;
            }
            switch (choice) {
                case 1: safely(() -> addBill(me, Direction.INCOME)); break;
                case 2: safely(() -> addBill(me, Direction.EXPENSE)); break;
                case 3: safely(() -> voidBill(me)); break;
                case 4: safely(() -> queryBills(me)); break;
                case 5: safely(() -> showBalances(me)); break;
                case 6: safely(() -> changeMyPassword(me)); break;
                case 7: safely(() -> showReport(me)); break;
                case 8: safely(() -> exportCsv(me)); break;
                case 9: safely(() -> userManage(me)); break;
                case 10: safely(() -> createAccount(me)); break;
                case 0: return;
                default: break;
            }
        }
    }

    /** 追加一个菜单项（序号 + 名称）。 */
    private void addMenu(List<String> labels, List<Integer> codes, String label, int code) {
        labels.add(label);
        codes.add(code);
    }

    /** 打印菜单：每行最多 5 项，序号与功能名连写。 */
    private void printMenu(List<String> labels, List<Integer> codes) {
        for (int i = 0; i < labels.size(); i++) {
            if (i > 0) {
                System.out.print(i % 5 == 0 ? "\n" : "  ");
            }
            System.out.print(codes.get(i) + "." + labels.get(i));
        }
        System.out.println();
    }

    private void addBill(User me, Direction direction) {
        Account account = pickAccount();//选择使用的公司账户
        Category category = pickCategory(direction);//选择交易的分类
        BigDecimal amount = ConsoleIO.readMoney("金额：");
        String partner = ConsoleIO.readLine(direction == Direction.INCOME ? "付款方：" : "收款方：");
        String remark = ConsoleIO.readLine("备注（可留空）：");
        // 选「其他」时补一段自由文本，跟着单据走，方便之后细追
        if (category.getName().startsWith("其他")) {
            String custom = ConsoleIO.readLine("其他类型说明（自由填写）：");
            if (!custom.trim().isEmpty()) {
                remark = remark.trim().isEmpty() ? custom.trim() : remark.trim() + "；" + custom.trim();
            }
        }
        //创建并返回Bill
        Bill bill = billService.createBill(me, direction, account.getId(), category.getId(),
                amount, partner, remark);
        System.out.println("[成功] 单号 " + bill.getId() + " 已生效，「" + account.getName()
                + "」余额变为 " + bill.getBalanceAfter().toPlainString());
    }

    /** 选择账户（都是公司账户，全员可选）。 */
    private Account pickAccount() {
        List<Account> accounts = accountService.listAll();
        if (accounts.isEmpty()) {
            throw new BizException("没有可用的账户");
        }
        printAccounts(accounts);
        return accounts.get(ConsoleIO.readInt("选择账户：", 1, accounts.size()) - 1);
    }

    private void printAccounts(List<Account> accounts) {
        for (int i = 0; i < accounts.size(); i++) {
            Account a = accounts.get(i);
            System.out.printf("%d. %s（余额 %s）%n",
                    i + 1, a.getName(), a.getBalance().toPlainString());
        }
    }

    private Category pickCategory(Direction direction) {
        List<Category> categories = categoryService.listByDirection(direction);
        if (categories.isEmpty()) throw new BizException("没有可用的" + direction.getLabel() + "分类");
        if (categories.isEmpty()) {
            throw new BizException("没有可用的分类");
        }
        for (int i = 0; i < categories.size(); i++) {
            System.out.printf("%d. %s%n", i + 1, categories.get(i).getName());
        }
        return categories.get(ConsoleIO.readInt("选择分类：", 1, categories.size()) - 1);
    }

    private void voidBill(User me) {
        String id = ConsoleIO.readLine("请输入要作废的单号：");
        billService.voidBill(me, id);
        System.out.println("[成功] 单据 " + id + " 已作废，余额已冲销。");
    }

    /**
     * 查询单据：日期区间 + 三道可选筛选（状态 / 往来方 / 账户），条件留空即不过滤。
     * 往来方是「包含即命中」的宽匹配，界面上不做额外说明，让用户自己摸熟，保持简洁。
     */
    private void queryBills(User me) {
        LocalDate from = ConsoleIO.readDate("开始日期：");
        LocalDate to = ConsoleIO.readDate("结束日期：");

        int statusChoice = ConsoleIO.readInt("状态筛选  0.全部  1.只看已生效  2.只看未生效（已作废）：", 0, 2);
        BillStatus status = statusChoice == 1 ? BillStatus.EFFECTIVE
                : statusChoice == 2 ? BillStatus.VOIDED : null;

        String partner = ConsoleIO.readLine("往来方：");
        String partnerKw = partner.trim().isEmpty() ? null : partner.trim();

        String accountId = pickAccountForFilter(me);

        List<Bill> list = billService.query(me, from, to, null, status, partnerKw, accountId);
        if (list.isEmpty()) {
            System.out.println("（没有符合筛选条件的单据）");
            return;
        }
        list.forEach(Bill::print);
        System.out.println("[完成] 共 " + list.size() + " 条单据。");
    }

    /** 查询单据时，筛选账户：0 表示不限，其余选具体账户。 */
    private String pickAccountForFilter(User me) {
        List<Account> accounts = accountService.listAll();
        System.out.println("0. 不限账户");
        for (int i = 0; i < accounts.size(); i++) {
            System.out.printf("%d. %s%n", i + 1, accounts.get(i).getName());
        }
        int pick = ConsoleIO.readInt("查询账户：", 0, accounts.size());
        return pick == 0 ? null : accounts.get(pick - 1).getId();
    }

    private void showBalances(User me) {
        System.out.printf("%-14s %18s%n", "账户", "余额");
        accountService.listAll().forEach(a ->
                System.out.printf("%-14s %18s%n", a.getName(), a.getBalance().toPlainString()));
    }

    private void showReport(User me) {
        Permissions.requireAdmin(me);
        LocalDate from = ConsoleIO.readDate("统计起始日期：");
        LocalDate to = ConsoleIO.readDate("统计结束日期：");

        Map<Direction, BigDecimal> sum = reportService.summaryByDirection(from, to);
        BigDecimal income = sum.getOrDefault(Direction.INCOME, BigDecimal.ZERO);
        BigDecimal expense = sum.getOrDefault(Direction.EXPENSE, BigDecimal.ZERO);

        System.out.println("==================== 收支汇总 ====================");
        System.out.printf("%-10s %18s%n", "收入合计", income.toPlainString());
        System.out.printf("%-10s %18s%n", "支出合计", expense.toPlainString());
        System.out.printf("%-10s %18s%n", "净额", income.subtract(expense).toPlainString());

        System.out.println("---------------- 支出分类 ----------------");
        reportService.expenseByCategory(from, to).forEach((name, amount) ->
                System.out.printf("%-10s %18s%n", name, amount.toPlainString()));

        System.out.println("---------------- 区间支出 TOP 3 --------------");
        reportService.top(from, to, Direction.EXPENSE, 3).forEach(Bill::print);

        System.out.println("---------------- 区间每月支出 ----------------");
        reportService.monthly(from, to, Direction.EXPENSE).forEach((month, amount) ->
                System.out.printf("%s %18s%n", month, amount.toPlainString()));

        System.out.println("---------------- 余额预警 ----------------");
        List<String> low = reportService.lowBalanceAccounts(LOW_BALANCE);
        if (low.isEmpty()) {
            System.out.println("（无）");
        } else {
            low.forEach(name -> System.out.println("! 余额低于 " + LOW_BALANCE.toPlainString() + "：" + name));
        }
    }

    private void exportCsv(User me) {
        Permissions.requireAdmin(me);
        Path file = Paths.get("export", "bills-" + LocalDate.now() + ".csv");
        try {
            CsvExporter.export(file, billService.query(me, LocalDate.MIN, LocalDate.MAX, null));
        } catch (IOException e) {
            throw new BizException("导出失败：" + e.getMessage(), e);
        }
        System.out.println("[成功] 已导出：" + file.toAbsolutePath());
    }

    /** 用户管理：菜单对普通用户不显示，这里仍二次校验。 */
    private void userManage(User me) {
        Permissions.requireAdmin(me);
        int choice = ConsoleIO.readInt("1.查看用户  2.新增用户  3.修改角色  4.删除用户  5.重置密码  6.检索用户：", 1, 6);
        switch (choice) {
            case 1:
                printUsers(userService.listUsers(me));
                break;
            case 2:
                userService.createUserByAdmin(me, ConsoleIO.readLine("用户名："),
                        ConsoleIO.readLine("密码（至少 6 位）："), Role.USER);
                System.out.println("[成功] 用户已创建");
                break;
            case 3:
                changeUserRole(me);
                break;
            case 4:
                String userId = ConsoleIO.readLine("请输入用户 ID：");
                userService.deleteUser(me, userId);
                System.out.println("[成功] 用户已删除");
                break;
            case 5:
                resetUserPassword(me);
                break;
            case 6:
                searchUser(me);
                break;
            default:
                break;
        }
    }

    private void printUsers(List<User> users) {
        if (users.isEmpty()) {
            System.out.println("（没有匹配的用户）");
            return;
        }
        users.forEach(u ->
                System.out.printf("%-14s %-12s %s%n", u.getId(), u.getUsername(), u.getRole().getLabel()));
    }

    /** 重置普通用户密码为初始密码 123456。 */
    private void resetUserPassword(User me) {
        String userId = ConsoleIO.readLine("请输入用户 ID：");
        userService.resetPassword(me, userId);
        System.out.println("[成功] 用户 " + userId + " 的密码已重置为 " + UserService.DEFAULT_PASSWORD);
    }

    /** 检索用户：可选按 ID 或按用户名。 */
    private void searchUser(User me) {
        int mode = ConsoleIO.readInt("检索方式  1.按 ID  2.按用户名：", 1, 2);
        String keyword = ConsoleIO.readLine(mode == 1 ? "用户 ID：" : "用户名：");
        printUsers(userService.searchUsers(me, keyword, mode == 1));
    }

    private void changeMyPassword(User me) {
        userService.changePassword(me,
                ConsoleIO.readLine("原密码："),
                ConsoleIO.readLine("新密码（至少 6 位）："));
        System.out.println("[成功] 密码已修改");
    }

    private void changeUserRole(User me) {
        String userId = ConsoleIO.readLine("请输入用户 ID：");
        int roleChoice = ConsoleIO.readInt("1.管理员  2.普通用户：", 1, 2);
        userService.changeRole(me, userId, roleChoice == 1 ? Role.ADMIN : Role.USER);
        System.out.println("[成功] 用户角色已修改");
    }

    private void createAccount(User me) {
        Permissions.requireAdmin(me);
        Account account = accountService.createAccount(me, ConsoleIO.readLine("账户名称："),
                ConsoleIO.readMoney("期初余额：", true));
        System.out.println("[成功] 公司账户已创建：" + account.getName());
    }
}
