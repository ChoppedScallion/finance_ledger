package com.finance.service;

import com.finance.advanced.OperationLogger;
import com.finance.context.UserContext;
import com.finance.dao.DataStore;
import com.finance.entity.User;
import com.finance.exception.AuthException;
import com.finance.exception.BizException;
import com.finance.util.DataFileStorage;

import java.io.IOException;

/**
 * 工作单元：统一封装「修改内存 → 写入磁盘」，写盘失败时执行 undo 撤销内存修改。
 * 业务层的每次写操作都通过它完成，保证内存与磁盘保持一致。
 */
public class UnitOfWork {

    private final DataStore store;          // store 数据存储对象
    private final DataFileStorage storage;  // storage 数据存储文件的存储对象
    private final OperationLogger logger;   // 可空：不接日志就传 null

    public UnitOfWork(DataStore store, DataFileStorage storage) {
        this(store, storage, null);
    }

    public UnitOfWork(DataStore store, DataFileStorage storage, OperationLogger logger) {
        this.store = store;
        this.storage = storage;
        this.logger = logger;
    }

    /** 桌面程序持有本账本的用户对象，删除后旧引用随即失效。 */
    public void requireMember(User operator) {
        Permissions.requireLogin(operator);
        if (store.getUsers().get(operator.getId()) != operator)
            throw new AuthException("账号已失效，请重新登录");
    }

    public void requireAdmin(User operator) {
        requireMember(operator);
        Permissions.requireAdmin(operator);
    }

    public DataStore getStore() {
        return store;
    }

    /**
     * @param action 操作名称，用于错误提示，如「录入单据」
     * @param apply  修改内存的动作；必须先做可能失败的事，再做不会失败的事
     * @param undo   恢复操作前的状态，在内存修改或写盘失败时执行
     */
    //`Runnable` 是 Java 里的**函数式接口**，代表一个可以被执行的任务，本身不包含线程
    public void commitOrRollback(String action, Runnable apply, Runnable undo) {
        try {
            apply.run();
            storage.save(store);
        } catch (IOException e) {
            rollback(undo);
            if (e.getSuppressed().length > 0)
                throw new BizException(action + "失败，部分文件恢复失败，请停止录入并核对备份", e);
            throw new BizException(action + "失败，已自动撤销（磁盘写入出错：" + e.getMessage() + "）", e);
        } catch (RuntimeException e) {
            rollback(undo);
            throw e;
        }
        // 走到这里说明「改内存 + 写盘」都成功了，补一条操作日志
        if (logger != null) {
            logger.log(currentOperator(), action);
        }
    }

    /** 日志里的操作人：没登录（如首次启动建管理员）就记「系统」。 */
    private static String currentOperator() {
        return UserContext.isLoggedIn() ? UserContext.getCurrentUser().getUsername() : "系统";
    }

    /** 即使 apply 在中途失败，也执行撤销动作，避免只回滚写盘失败的情况。 */
    private void rollback(Runnable undo) {
        try {
            undo.run();
        } catch (RuntimeException rollbackError) {
            throw new BizException("数据回滚失败：" + rollbackError.getMessage(), rollbackError);
        }
    }
}
