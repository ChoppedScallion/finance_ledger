package com.finance;

import com.finance.advanced.BackupScheduler;
import com.finance.advanced.OperationLogger;
import com.finance.dao.AccountDao;
import com.finance.dao.BillDao;
import com.finance.dao.CategoryDao;
import com.finance.dao.DataStore;
import com.finance.dao.MemoryAccountDao;
import com.finance.dao.MemoryBillDao;
import com.finance.dao.MemoryCategoryDao;
import com.finance.dao.MemoryUserDao;
import com.finance.dao.UserDao;
import com.finance.service.AccountService;
import com.finance.service.BillService;
import com.finance.service.CategoryService;
import com.finance.service.ReportService;
import com.finance.service.UnitOfWork;
import com.finance.service.UserService;
import com.finance.ui.ConsoleMenu;
import com.finance.util.DataFileStorage;
import com.finance.util.DataInit;
import com.finance.util.LedgerLock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 程序入口：加锁 → 加载数据 → 装配对象 → 启动菜单 → 退出时备份、写日志、释放锁。
 * 数据目录结构：
 *   data/users.txt、accounts.txt、categories.txt  主数据（一行一条）
 *   data/bills/单号.txt                           每张单据一个文件
 *   data/operation.log                           操作日志
 *   data/data.lock                               实例锁（防双开）
 *   backup/                                      自动备份（50 份轮转）
 */
public class App {
    public static void main(String[] args) {
        Path dataDir = Paths.get("data");// 数据目录
        Path backupDir = Paths.get("backup");// 备份目录

        // 1. 先抢实例锁：账本同一时刻只允许一个程序写
        LedgerLock lock;
        try {
            Files.createDirectories(dataDir); // 空目录首启时 data 还不存在
            lock = LedgerLock.acquire(dataDir.resolve("data.lock"));//LedgerLock.acquire 获取锁 dataDir.resolve("data.lock") 拼接文件相对路径
        } catch (IOException | IllegalStateException e) {//IllegalStateException 已有其他实例持有锁
            System.out.println("[致命] " + e.getMessage());
            return;
        }

        OperationLogger logger = new OperationLogger(dataDir.resolve("operation.log"));
        BackupScheduler backup = new BackupScheduler(dataDir, backupDir);
        try {
            // 2. 加载数据；首次启动写入基础数据
            DataFileStorage storage = new DataFileStorage(dataDir);
            DataStore store;
            try {
                store = storage.load();//首次加载会返回null
                if (store == null) {
                    store = DataInit.createDemoData();//初始化数据
                    storage.save(store);
                }
            } catch (IOException e) {
                // 读取失败时不覆盖原文件，直接退出，保护已有数据
                System.out.println("[致命] 数据文件读取失败：" + e.getMessage());
                System.out.println("请检查 data/users.txt、accounts.txt、categories.txt 或 data/bills 是否损坏、被占用。");
                return;
            }

            // 3. 装配对象并启动菜单（UnitOfWork 挂上操作日志，写盘成功自动记一条）
            UnitOfWork uow = new UnitOfWork(store, storage, logger); // 工作单元 设置回滚、日志、提交
            //直接传store建对象，获取store中的对应数据
            UserDao userDao = new MemoryUserDao(store);            // 面向接口：左边是接口类型
            AccountDao accountDao = new MemoryAccountDao(store);   // 右边是具体实现，将来可整体替换
            CategoryDao categoryDao = new MemoryCategoryDao(store);
            BillDao billDao = new MemoryBillDao(store);

            backup.backupOnce();   // 启动先快照一份，出事能回到今天早上的状态
            backup.start();        // 之后每 5 分钟自动备份一次

            new ConsoleMenu(
                    new UserService(userDao, uow),//uow
                    new AccountService(accountDao, uow),//uow
                    new CategoryService(categoryDao),
                    new BillService(uow, accountDao, categoryDao, billDao),//uow
                    new ReportService(billDao, accountDao, uow)
            ).start();
        } finally {
            // 4. 收尾：停调度、刷日志、放锁，顺序不能反
            backup.stop();
            logger.flushAndStop();
            try {
                lock.close();
            } catch (IOException ignored) {
                // 锁释放失败不影响退出
            }
        }
    }
}
