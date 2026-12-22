package com.finance.exception;

/**
 * 业务异常基类。所有“可预料”的业务错误（状态不符、订单不存在、权限不足……）都继承它。
 * 继承 RuntimeException：方法签名上不必写 throws，由 UI 层统一兜底提示。
 */
public class BizException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public BizException(String message) {
        super(message);
    }

    public BizException(String message, Throwable cause) {
        super(message, cause);
    }
}
