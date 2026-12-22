package com.finance.context;

import com.finance.entity.User;
import com.finance.exception.AuthException;

/** 每个工作单元一个登录会话，不接受 UI 传来的角色。 */
public final class UserContext {
    private User current;
    private boolean initial;
    public void login(User user, boolean initial) { current = user; this.initial = initial; }
    public void logout() { current = null; initial = false; }
    public boolean initial() { return initial; }
    public User current() {
        if (current == null) throw new AuthException("请先登录");
        return current;
    }
}
