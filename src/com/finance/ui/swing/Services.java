package com.finance.ui.swing;

import com.finance.dao.*;
import com.finance.advanced.*;
import com.finance.service.*;
import com.finance.util.*;
import java.io.IOException;
import java.nio.file.*;
import java.time.Clock;

/** 两个入口共用一套装配，不向界面公开工作单元或 DAO。 */
public final class Services implements AutoCloseable {
    public final UserService userService;
    public final OrderService orders;
    public final ReportService reportService;
    private final LedgerLock lock;
    private final BackupScheduler backup;

    private Services(UnitOfWork uow, DataStore store, LedgerLock lock, BackupScheduler backup, Path export) {
        this.lock=lock;
        this.backup=backup;
        userService=new UserService(new MemoryUserDao(store),uow);
        OrderDao dao=new MemoryOrderDao(store);
        orders=new OrderService(uow,dao,Clock.systemDefaultZone());
        reportService=new ReportService(uow,dao,export);
    }
    public static Services boot() { return boot(Path.of(".")); }
    public static Services boot(Path root) {
        Path data=root.resolve("data");
        LedgerLock lock=null;
        try {
            LegacyDetector.check(data);
            Files.createDirectories(data);
            lock=LedgerLock.acquire(data.resolve("data.lock"));
            DataFileStorage storage=new DataFileStorage(data);
            DataStore store=storage.load();
            if (store==null) {
                store=DataInit.createDemoData();
                storage.save(store,OperationLogger.line("系统","初始化"));
            }
            BackupScheduler backup=new BackupScheduler(data,root.resolve("backup"));
            Services s=new Services(new UnitOfWork(store,storage),store,lock,backup,root.resolve("export"));
            backup.backupOnce();
            backup.start();
            return s;
        } catch (IOException | RuntimeException e) {
            if (lock!=null) try { lock.close(); } catch (IOException ignored) {}
            throw new IllegalStateException("启动失败，"+e.getMessage(),e);
        }
    }
    public void shutdown() { close(); }
    @Override public void close() {
        userService.logout();
        backup.stop();
        try { lock.close(); } catch (IOException ignored) {}
    }
}
