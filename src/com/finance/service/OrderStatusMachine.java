package com.finance.service;

import com.finance.entity.*;
import com.finance.exception.BizException;
import static com.finance.entity.OrderStatus.*;

/** 唯一的流转规则，界面选项和读盘时的历史校验也使用同一张表。 */
public final class OrderStatusMachine {
    private OrderStatusMachine() {}

    public static OrderStatus next(OrderStatus s, Action a) {
        if (s == null && a == Action.CREATE) return NEW;
        if (s == null || a == null) throw new BizException("订单操作无效");
        if (s.terminal()) throw new BizException("该订单" + s + "，不能再修改。");
        switch (a) {
            case ACCEPT: if (s == NEW) return ACCEPTED; break;
            case REJECT: if (s == NEW) return REJECTED; break;
            case CANCEL: return CANCELLED;
            case START: if (s == ACCEPTED) return PROCESSING; break;
            case NOTE: if (s == PROCESSING) return PROCESSING; break;
            case CLOSE: if (s == PROCESSING) return CLOSED; break;
            case HOLD: if (s == PROCESSING) return ON_HOLD; break;
            case RESUME: if (s == ON_HOLD) return PROCESSING; break;
            case PRICE: return s;
            default: break;
        }
        throw new BizException("订单" + (s == NEW ? "还没有接单" : "当前为" + s) + "，不能直接" + a + "。");
    }
}
