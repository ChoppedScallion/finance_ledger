package com.finance.ui.swing;

import com.finance.dao.*;
import com.finance.advanced.BackupScheduler;
import com.finance.advanced.OperationLogger;
import com.finance.service.*;
import com.finance.util.DataFileStorage;
import com.finance.util.DataInit;
import com.finance.util.LedgerLock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * GUI 版启动装配：加锁 → 加载 → 创建 Service。与控制台 App 保持同样的启动契约。
 * 所有业务动作仍由 Service 完成，界面层只负责调用。
 */
public final class Services {
    public final UserService userService;
    public final AccountService accountService;
    public final CategoryService categoryService;
    public final BillService billService;
    public final ReportService reportService;
    public final UnitOfWork uow;
    public final LedgerLock lock;
    private final BackupScheduler backup;
    private final OperationLogger logger;

    private Services(UserService us, AccountService as, CategoryService cs,
                     BillService bs, ReportService rs, UnitOfWork uow, LedgerLock lock, BackupScheduler backup, OperationLogger logger) {
        this.backup = backup;
        this.logger = logger;
        this.userService = us;
        this.accountService = as;
        this.categoryService = cs;
        this.billService = bs;
        this.reportService = rs;
        this.uow = uow;
        this.lock = lock;
    }

    /** 启动失败抛 IllegalStateException，由入口统一提示。 */
    public static Services boot() {
        Path dataDir = Path.of("data");
        Path backupDir = Path.of("backup");
        LedgerLock lock;
        try {
            Files.createDirectories(dataDir);
            lock = LedgerLock.acquire(dataDir.resolve("data.lock"));
        } catch (IOException | IllegalStateException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
        try {
            DataFileStorage storage = new DataFileStorage(dataDir);
            DataStore store = storage.load();
            if (store == null) {
                store = DataInit.createDemoData();
                storage.save(store);
            }
            BackupScheduler backup = new BackupScheduler(dataDir, backupDir);
            backup.backupOnce();
            backup.start();
            OperationLogger logger = new OperationLogger(dataDir.resolve("operation.log"));
            UnitOfWork uow = new UnitOfWork(store, storage, logger);
            UserDao userDao = new MemoryUserDao(store);
            AccountDao accountDao = new MemoryAccountDao(store);
            CategoryDao categoryDao = new MemoryCategoryDao(store);
            BillDao billDao = new MemoryBillDao(store);
            return new Services(
                    new UserService(userDao, uow),
                    new AccountService(accountDao, uow),
                    new CategoryService(categoryDao),
                    new BillService(uow, accountDao, categoryDao, billDao),
                    new ReportService(billDao, accountDao, uow),
                    uow, lock, backup, logger);
        } catch (IOException e) {
            try { lock.close(); } catch (IOException ignored) {}
            throw new IllegalStateException("数据文件读取失败：" + e.getMessage(), e);
        }
    }

    public void shutdown() {
        backup.stop();
        logger.flushAndStop();
        try { lock.close(); } catch (IOException ignored) {}
    }
}
