package com.finance.service;

import com.finance.advanced.OperationLogger;
import com.finance.context.UserContext;
import com.finance.dao.DataStore;
import com.finance.entity.User;
import com.finance.exception.*;
import com.finance.util.DataFileStorage;
import java.io.IOException;

public final class UnitOfWork {
    final DataStore store;
    final UserContext session = new UserContext();
    private final DataFileStorage storage;
    public UnitOfWork(DataStore store, DataFileStorage storage) {
        this.store = store;
        this.storage = storage;
    }
    User identity() {
        User u = session.current();
        if (store.getUsers().get(u.getId()) != u) throw new AuthException("账号已失效，请重新登录");
        return u;
    }
    User requireMember() {
        User u = identity();
        if (session.initial()) throw new AuthException("请先修改初始密码");
        return u;
    }
    User requireAdmin() {
        User u = requireMember();
        Permissions.requireAdmin(u);
        return u;
    }
    void commitOrRollback(String operator, String action, Runnable apply, Runnable undo) {
        try {
            apply.run();
            storage.save(store, OperationLogger.line(operator,action));
        } catch (IOException | RuntimeException e) {
            undo.run();
            store.clearDirty();
            if (e.getSuppressed().length > 0)
                throw new BizException("恢复异常，请停止操作并重启核对备份",e);
            throw new BizException("提交失败，已撤销本次操作。请检查数据和写入权限。",e);
        }
    }
}
