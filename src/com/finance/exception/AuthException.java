package com.finance.exception;

/** 认证或权限异常：未登录、账号密码错误、权限不足。 */
public class AuthException extends BizException {
    private static final long serialVersionUID = 1L;

    public AuthException(String message) {
        super(message);
    }
}
