package com.finance.context;

import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.AuthException;

/**
 * 登录上下文：记录当前登录的用户。
 * 控制台程序同一时间只有一个用户，因此使用静态变量即可。
 * 注意：Web 项目中静态变量会被所有请求共享，必须改用会话（Session）或线程本地变量。
 */
public final class UserContext {

    private static User currentUser;

    private UserContext() {
    }

    public static void login(User user) {
        currentUser = user;
    }

    public static void logout() {
        currentUser = null;
    }

    public static boolean isLoggedIn() {
        return currentUser != null;
    }

    public static User getCurrentUser() {
        if (currentUser == null) {
            throw new AuthException("请先登录");
        }
        return currentUser;
    }

    public static boolean isAdmin() {
        return isLoggedIn() && currentUser.getRole() == Role.ADMIN;
    }
}
