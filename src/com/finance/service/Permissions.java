package com.finance.service;

import com.finance.entity.*;
import com.finance.exception.AuthException;

public final class Permissions {
    private Permissions() {}
    public static void requireAdmin(User u) {
        if (u == null || u.getRole()!=Role.ADMIN) throw new AuthException("仅管理员可执行此操作");
    }
    static void require(User u, Action action, Order order) {
        if (u.getRole()==Role.ADMIN) return;
        if (u.getRole()==Role.CLERK) {
            if (action==Action.CREATE || action==Action.ACCEPT || action==Action.REJECT
                    || (action==Action.CANCEL && order.status==OrderStatus.NEW)) return;
        } else if (order!=null && u.getId().equals(order.handlerId)) {
            switch (action) {
                case START: case NOTE: case CLOSE: case HOLD: case RESUME: return;
                default: break;
            }
        }
        throw new AuthException("你无权执行此操作，请检查角色和处理人");
    }
}
