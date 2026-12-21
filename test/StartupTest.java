import com.finance.dao.DataStore;
import com.finance.entity.Bill;
import com.finance.entity.BillStatus;
import com.finance.entity.Direction;
import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.BizException;
import com.finance.service.AccountService;
import com.finance.service.BillService;
import com.finance.service.CategoryService;
import com.finance.service.LoginGuard;
import com.finance.service.UserService;
import com.finance.advanced.BackupScheduler;
import com.finance.advanced.OperationLogger;
import com.finance.util.DataFileStorage;
import com.finance.util.DataInit;
import com.finance.util.LedgerLock;
import com.finance.util.Money;
import com.finance.util.PasswordUtil;
import com.finance.service.UnitOfWork;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.LocalDate;

/**
 * 启动测试类：在 IDEA 里直接运行 main 方法即可（右键 → Run 'StartupTest.main()'）。
 * 不依赖任何测试框架，用临时目录跑完整业务链路，全部通过输出 PASS、有失败输出 FAIL 并以非 0 退出。
 * 覆盖：口令加密、金额边界、首启向导、登录限速、改密规则、记账流程、查询筛选、用户管理、文件锁、备份、操作日志、持久化。
 */
public final class StartupTest {

    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("[PASS] " + name);
        } else {
            failed++;
            System.out.println("[FAIL] " + name);
        }
    }

    /** 断言会抛 BizException（AuthException 也算）。 */
    private static boolean throwsBiz(Runnable r) {
        try {
            r.run();
            return false;
        } catch (BizException e) {
            return true;
        }
    }

    /** 取 BizException 的报错文案，没抛则返回空串。 */
    private static String msg(Runnable r) {
        try {
            r.run();
            return "";
        } catch (BizException e) {
            return e.getMessage() == null ? "" : e.getMessage();
        }
    }

    // ===== 测试环境 =====

    private static final class Bundle {
        final Path dataDir;
        final DataStore store;
        final DataFileStorage storage;
        final UnitOfWork uow;
        final UserService userService;
        final AccountService accountService;
        final CategoryService categoryService;
        final BillService billService;

        Bundle(Path dataDir, DataStore store, DataFileStorage storage) {
            this.dataDir = dataDir;
            this.store = store;
            this.storage = storage;
            this.uow = new UnitOfWork(store, storage);
            this.userService = new UserService(new com.finance.dao.MemoryUserDao(store), uow);
            this.accountService = new AccountService(new com.finance.dao.MemoryAccountDao(store), uow);
            this.categoryService = new CategoryService(new com.finance.dao.MemoryCategoryDao(store));
            this.billService = new BillService(uow, new com.finance.dao.MemoryAccountDao(store),
                    new com.finance.dao.MemoryCategoryDao(store), new com.finance.dao.MemoryBillDao(store));
        }
    }

    /** 全新数据目录 + 演示数据（含演示用户 tom/123456）。 */
    private static Bundle newBundle(String tag) throws IOException {
        Path dir = Files.createTempDirectory("ledger-v4-" + tag + "-");
        DataFileStorage storage = new DataFileStorage(dir);
        DataStore store = DataInit.createDemoData();
        storage.save(store);
        return new Bundle(dir, store, storage);
    }

    /** 从磁盘重新加载同一目录（模拟关了重开）。 */
    private static Bundle reopen(Bundle b) throws IOException {
        DataFileStorage storage = new DataFileStorage(b.dataDir);
        DataStore store = storage.load();
        return new Bundle(b.dataDir, store, storage);
    }

    // ===== 各组自检 =====

    private static void testPasswordUtil() {
        String hash = PasswordUtil.hash("my-secret");
        check("口令哈希带 pbkdf2 前缀", hash.startsWith("pbkdf2$"));
        check("同一口令两次哈希不同（随机盐）", !hash.equals(PasswordUtil.hash("my-secret")));
        check("口令校验通过", PasswordUtil.matches("my-secret", hash));
        check("错误口令被拒", !PasswordUtil.matches("other", hash));
        check("旧格式判定", PasswordUtil.isLegacy("0".repeat(64)));
        check("旧格式口令兼容校验", PasswordUtil.matches("legacyPwd", legacySha256("legacyPwd")));
    }

    private static String legacySha256(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bs = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bs) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void testMoney() {
        check("金额四舍五入到分", Money.normalize(new BigDecimal("10.5")).compareTo(new BigDecimal("10.50")) == 0);
        check("金额下限校验", throwsIllegal(() -> Money.normalize(BigDecimal.ZERO)));
        check("金额上限校验", throwsIllegal(() -> Money.normalize(new BigDecimal("100000000000"))));
    }

    private static boolean throwsIllegal(Runnable r) {
        try {
            r.run();
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private static void testFirstAdmin(Bundle b) throws Exception {
        check("新库还没有管理员", !b.userService.hasAdmin());
        User admin = b.userService.createFirstAdmin("boss", "boss666666");
        check("首启向导创建管理员成功", admin.getRole() == Role.ADMIN);
        check("现在有管理员了", b.userService.hasAdmin());
        check("重复初始化被拒", throwsBiz(() -> b.userService.createFirstAdmin("x", "yyyyyy")));
    }

    private static void testLoginGuard() throws Exception {
        LoginGuard guard = new LoginGuard();
        check("5 次失败前不锁定", !guard.recordFailure("u"));
        boolean locked = false;
        for (int i = 0; i < 4; i++) {
            locked = guard.recordFailure("u");
        }
        check("第 5 次失败触发锁定", locked);
        check("锁定期内秒数大于 0", guard.lockedSecondsLeft("u") > 0);
        guard.recordSuccess("u");
        check("登录成功后清零", guard.lockedSecondsLeft("u") == 0);

        Bundle b = newBundle("guard");
        b.userService.register("tester1", "tester12345");
        for (int i = 0; i < 4; i++) {
            msg(() -> b.userService.login("tester1", "wrong"));
        }
        String last = msg(() -> b.userService.login("tester1", "wrong"));
        check("连续 5 次失败提示锁定", last.contains("锁定"));
        check("成功登录不受影响", b.userService.login("tom", "123456") != null);
    }

    private static void testChangePasswordRules(Bundle b) {
        User admin = b.userService.createFirstAdmin("boss", "boss666666");
        User worker = b.userService.createUserByAdmin(admin, "worker", "worker23456", Role.USER);
        check("新设密码不算初始密码", !b.userService.isUsingDefaultPassword(worker));

        b.userService.resetPassword(admin, worker.getId());
        User fresh = b.userService.searchUsers(admin, "worker").get(0);
        check("重置后是初始密码 123456", b.userService.isUsingDefaultPassword(fresh));
        check("重置后可以用 123456 登录", b.userService.login("worker", "123456") != null);

        String m = msg(() -> b.userService.changePassword(fresh, "123456", "123456"));
        check("新密码不能还是初始密码", m.contains("初始密码"));

        b.userService.changePassword(fresh, "123456", "worker777777");
        check("改密后旧密码失效", throwsBiz(() -> b.userService.login("worker", "123456")));
        check("改密后新密码可用", b.userService.login("worker", "worker777777") != null);
    }

    private static void testBillFlow() throws Exception {
        Bundle b = newBundle("flow");
        User admin = b.userService.createFirstAdmin("boss", "boss666666");
        String accId = b.accountService.listAll().get(0).getId();
        String catId = b.categoryService.listAll().get(0).getId();

        Bill income = b.billService.createBill(admin, Direction.INCOME, accId, catId,
                new BigDecimal("5000"), "客户甲", "首笔收入");
        check("收入单创建成功", income != null);
        check("收入后余额 55000", b.accountService.listAll().get(0).getBalance()
                .compareTo(new BigDecimal("55000")) == 0);

        String expenseId = b.categoryService.listByDirection(Direction.EXPENSE).get(0).getId();
        Bill expense = b.billService.createBill(admin, Direction.EXPENSE, accId, expenseId,
                new BigDecimal("300"), "供应商乙", "买耗材");
        check("支出后余额 54700", b.accountService.listAll().get(0).getBalance()
                .compareTo(new BigDecimal("54700")) == 0);
        check("单据留存快照余额", expense.getBalanceAfter().compareTo(new BigDecimal("54700")) == 0);
        check("负金额被拒", throwsBiz(() -> b.billService.createBill(admin, Direction.EXPENSE, accId, expenseId,
                new BigDecimal("-5"), "x", "x")));

        b.billService.voidBill(admin, expense.getId());
        check("作废后状态翻转", b.billService.query(admin, LocalDate.now().minusDays(1), LocalDate.now().plusDays(1),
                Direction.EXPENSE, BillStatus.VOIDED, null, null).size() == 1);
        check("作废后余额回退到 55000", b.accountService.listAll().get(0).getBalance()
                .compareTo(new BigDecimal("55000")) == 0);
        check("重复作废被拒", throwsBiz(() -> b.billService.voidBill(admin, expense.getId())));
    }

    private static void testQueryFilters() throws Exception {
        Bundle b = newBundle("query");
        User admin = b.userService.createFirstAdmin("boss", "boss666666");
        String acc1 = b.accountService.listAll().get(0).getId();
        String acc2 = b.accountService.createAccount(admin, "测试专户", new BigDecimal("1000")).getId();
        String catId = b.categoryService.listAll().get(0).getId();
        LocalDate today = LocalDate.now();

        b.billService.createBill(admin, Direction.INCOME, acc1, catId,
                new BigDecimal("100"), "北京某某科技", "一");
        Bill target = b.billService.createBill(admin, Direction.INCOME, acc2, catId,
                new BigDecimal("200"), "上海某某商贸", "二");
        b.billService.voidBill(admin, target.getId());

        check("全量 2 条", b.billService.query(admin, today.minusDays(1), today.plusDays(1),
                null, null, null, null).size() == 2);
        check("只看已生效 1 条", b.billService.query(admin, today.minusDays(1), today.plusDays(1),
                null, BillStatus.EFFECTIVE, null, null).size() == 1);
        check("只看已作废 1 条", b.billService.query(admin, today.minusDays(1), today.plusDays(1),
                null, BillStatus.VOIDED, null, null).size() == 1);
        check("往来方宽匹配 2 条", b.billService.query(admin, today.minusDays(1), today.plusDays(1),
                null, null, "某某", null).size() == 2);
        check("往来方收窄到北京 1 条", b.billService.query(admin, today.minusDays(1), today.plusDays(1),
                null, null, "北京", null).size() == 1);
        check("单账户过滤命中 1 条", b.billService.query(admin, today.minusDays(1), today.plusDays(1),
                null, null, null, acc2).size() == 1);
        check("日期区间外为空", b.billService.query(admin, today.plusDays(10), today.plusDays(20),
                null, null, null, null).isEmpty());
    }

    private static void testUserManagement() throws Exception {
        Bundle b = newBundle("users");
        User admin = b.userService.createFirstAdmin("boss", "boss666666");
        User worker = b.userService.register("worker", "worker23456");

        check("按 ID 精确检索命中", b.userService.searchUsers(admin, "U0002").size() == 1);
        check("按用户名宽匹配命中", b.userService.searchUsers(admin, "WO").size() == 1);
        check("空关键词返回全部", b.userService.searchUsers(admin, "").size() >= 2);

        b.userService.changeRole(admin, worker.getId(), Role.USER);
        check("改角色成功", b.userService.searchUsers(admin, "worker").get(0).getRole() == Role.USER);

        String m1 = msg(() -> b.userService.changeRole(admin, admin.getId(), Role.USER));
        check("最后一个管理员不能降级", m1.contains("管理员"));
        String m2 = msg(() -> b.userService.deleteUser(admin, admin.getId()));
        check("不能删除自己", m2.contains("不能"));

        b.userService.resetPassword(admin, worker.getId());
        check("重置后可以 123456 登录", b.userService.login("worker", "123456") != null);
        String m3 = msg(() -> b.userService.resetPassword(admin, admin.getId()));
        check("管理员不能被重置", m3.contains("密码"));
    }

    private static void testBackupAndLog() throws Exception {
        Bundle b = newBundle("backup");
        Path bak = b.dataDir.resolve("backup");
        Files.createDirectories(bak);
        BackupScheduler backup = new BackupScheduler(b.dataDir, bak);
        backup.backupOnce();
        check("备份生成了文件", Files.list(bak).count() > 0);

        Path log = b.dataDir.resolve("operation.log");
        OperationLogger logger = new OperationLogger(log);
        logger.log("tester", "启动测试写日志");
        logger.flushAndStop();
        check("操作日志写到磁盘", Files.exists(log) && Files.size(log) > 0);
    }

    private static void testLockAndPersistence() throws Exception {
        Bundle b = newBundle("persist");
        Path lockFile = b.dataDir.resolve("data.lock");

        boolean secondBlocked;
        try (LedgerLock first = LedgerLock.acquire(lockFile)) {
            try {
                LedgerLock.acquire(lockFile).close();
                secondBlocked = false;
            } catch (IllegalStateException | IOException e) {
                secondBlocked = true;
            }
            check("同一账本开不了第二把锁", secondBlocked);
        }

        User admin = b.userService.createFirstAdmin("boss", "boss666666");
        String accId = b.accountService.listAll().get(0).getId();
        String catId = b.categoryService.listAll().get(0).getId();
        b.billService.createBill(admin, Direction.INCOME, accId, catId,
                new BigDecimal("88"), "持久化", "第一笔");

        Bundle again = reopen(b);
        check("重开后单据还在", again.billService.query(again.userService.login("boss", "boss666666"),
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), null, null, "持久化", null).size() == 1);

        User admin2 = again.userService.login("boss", "boss666666");
        Bill second = again.billService.createBill(admin2, Direction.INCOME, accId, catId,
                new BigDecimal("66"), "持久化", "第二笔");
        check("单号从断点续编 B000002", "B000002".equals(second.getId()));
    }

    private static void testLedgerRules() throws Exception {
        Bundle b = newBundle("rules");
        User admin = b.userService.createFirstAdmin("owner", "project-admin");
        User worker = b.userService.register("alex", "project-user");
        String acc = b.accountService.createAccount(admin, "专项", BigDecimal.ZERO).getId();
        check("支出不可选择收入类", throwsBiz(() -> b.billService.createBill(admin, Direction.EXPENSE,
                "A0001", "C0001", BigDecimal.ONE, "甲", "")));
        check("超额被服务拒绝", throwsBiz(() -> b.billService.createBill(admin, Direction.INCOME,
                acc, "C0001", Money.MAX.add(BigDecimal.ONE), "甲", "")));
        check("账户名拒绝分隔符", throwsBiz(() -> b.accountService.createAccount(admin, "a|b", BigDecimal.ZERO)));
        LocalDate start = LocalDate.of(2025, 12, 31), end = start.plusDays(1);
        check("反向日期区间被拒", throwsBiz(() -> b.billService.query(admin, end, start, null)));
        Bill first = b.billService.createBill(worker, Direction.INCOME, acc, "C0001",
                new BigDecimal("10.125"), "甲", "", start.atStartOfDay());
        check("入账与余额均精确到分", first.getAmount().equals(new BigDecimal("10.13"))
                && first.getBalanceAfter().equals(first.getAmount()));
        Bill second = b.billService.createBill(admin, Direction.INCOME, acc, "C0001",
                BigDecimal.valueOf(21), "乙", "", end.atStartOfDay());
        b.billService.createBill(admin, Direction.INCOME, acc, "C0001",
                BigDecimal.valueOf(40), "丙", "", end.plusDays(1).atStartOfDay());
        check("普通成员不可冲销他人单据", throwsBiz(() -> b.billService.voidBill(worker, second.getId())));
        com.finance.service.ReportService report = new com.finance.service.ReportService(
                new com.finance.dao.MemoryBillDao(b.store), new com.finance.dao.MemoryAccountDao(b.store));
        check("跨年统计含两端且排除区间外记录", report.monthly(start, end, Direction.INCOME).size() == 2
                && report.top(start, end, Direction.INCOME, 1).get(0).equals(second));
        b.billService.voidBill(admin, second.getId());
        check("区间排行排除作废单据", report.top(start, end, Direction.INCOME, 3).equals(java.util.List.of(first)));
        b.userService.deleteUser(admin, worker.getId());
        check("删除后旧引用失效", throwsBiz(() -> b.billService.voidBill(worker, first.getId())));
        check("不能重注册旧单据的录入人", throwsBiz(() -> b.userService.register("alex", "new-password")));

        Path categoryFile = b.dataDir.resolve("categories.txt");
        Files.writeString(categoryFile, "C0001|合同收入\nC0007|其他|\n");
        Bundle migrated = reopen(b);
        check("旧其他按方向拆分", migrated.categoryService.listByDirection(Direction.EXPENSE).get(0)
                .getName().equals("其他支出") && migrated.categoryService.listByDirection(Direction.INCOME).size() == 2);
        Path invalid = b.dataDir.resolve("bills/B999999.txt");
        Files.writeString(invalid, "单号=B999999\n");
        try {
            reopen(b);
            check("拒绝残缺单据", false);
        } catch (IOException expected) {
            check("拒绝残缺单据且保留原文件", Files.exists(invalid));
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("==== finance-ledger-v4 启动测试 ====");

        testPasswordUtil();
        testMoney();
        testFirstAdmin(newBundle("admin"));
        testLoginGuard();
        testChangePasswordRules(newBundle("passwd"));
        testBillFlow();
        testQueryFilters();
        testUserManagement();
        testBackupAndLog();
        testLockAndPersistence();
        testLedgerRules();

        System.out.println("==== 结果：" + passed + " 通过 / " + failed + " 失败 ====");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
