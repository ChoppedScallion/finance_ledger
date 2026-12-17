package com.finance.entity;

import com.finance.exception.BalanceNotEnoughException;
import com.finance.exception.BizException;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * 账户：钱的载体。所有账单直接记在公司账户上，没有个人中转。
 */
public class Account {
    private String id;
    private String name;
    private BigDecimal initialBalance;   // 期初余额，只在创建时设定
    private BigDecimal balance;          // 当前余额，只能通过 adjustBalance 修改

    /** 无参构造器：JavaBean 规范需要。 */
    public Account() {
    }

    /** 全参构造器：真正赋值的地方，并做字段校验。 */
    public Account(String id, String name, BigDecimal initialBalance) {
        this.id = id;
        setName(name);
        if (initialBalance == null || initialBalance.signum() < 0) {
            throw new BizException("期初余额不能为负数");
        }
        this.initialBalance = initialBalance;
        this.balance = initialBalance;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new BizException("账户名不能为空");
        }
        this.name = name.trim();
    }

    public BigDecimal getInitialBalance() {
        return initialBalance;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    /**
     * 余额增减。delta 为正表示增加，为负表示减少。
     * 实体层兜底：若结果为负，直接拒绝，且不修改任何数据（先算后改）。
     * 注意：只应由 Service 层调用，界面层不得直接调用。
     */
    public void adjustBalance(BigDecimal delta) {
        BigDecimal next = this.balance.add(delta);
        if (next.signum() < 0) {
            throw new BalanceNotEnoughException(name, balance, delta.negate());
        }
        this.balance = next;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Account)) {
            return false;
        }
        Account other = (Account) o;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
