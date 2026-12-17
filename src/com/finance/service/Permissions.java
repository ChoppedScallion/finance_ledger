package com.finance.service;

import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.AuthException;

/**
 * 权限校验工具：Service 层的敏感方法第一行都调用它（二次校验，防止绕过界面越权）。
 * 账都是公司账，登录即可查看；管理类操作仅限管理员。
 */
public final class Permissions {

    private Permissions() {
    }

    /** 要求已登录。 */
    public static void requireLogin(User operator) {
        if (operator == null) {
            throw new AuthException("请先登录");
        }
    }

    /** 要求管理员。 */
    public static void requireAdmin(User operator) {
        requireLogin(operator);
        if (operator.getRole() != Role.ADMIN) {
            throw new AuthException("权限不足：仅管理员可执行此操作");
        }
    }
}
