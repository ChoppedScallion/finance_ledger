package com.finance.entity;

import com.finance.exception.BizException;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * 单据抽象父类。
 * 模板方法模式：print() 与 format() 为 final，固定骨架；
 * 差异点由子类实现：getTypeName()、getDirection()、getCounterpart()。
 */
public abstract class Bill implements Serializable, Comparable<Bill> {
    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private String id;
    private BigDecimal amount;
    private LocalDateTime occurredAt;
    private String accountId;
    private String accountName;        // 快照：录入时的账户名，改名不影响历史
    private String categoryId;
    private String categoryName;       // 快照：录入时的分类名
    private String partner;            // 收入=付款方，支出=收款方
    private String remark;
    private String createdBy;
    private BigDecimal balanceAfter;   // 快照：生效后该账户余额，是流水可追溯的关键
    private BillStatus status = BillStatus.EFFECTIVE;

    /** JavaBean 无参构造器，供序列化与框架使用。 */
    public Bill() {
    }

    /** 业务构造器：从实体取快照，并做字段校验。 */
    protected Bill(String id, BigDecimal amount, LocalDateTime occurredAt,
                   Account account, Category category,
                   String partner, String remark, String createdBy) {
        this.id = id;
        setAmount(amount);
        setOccurredAt(occurredAt);
        this.accountId = account.getId();
        this.accountName = account.getName();
        this.categoryId = category.getId();
        this.categoryName = category.getName();
        setPartner(partner);
        this.remark = remark == null ? "" : remark.trim();
        this.createdBy = createdBy;
    }

    // ================= 模板方法（final：子类不可改变骨架） =================

    /** 把单据打印到控制台。 */
    public final void print() {
        System.out.println(format());
    }

    /** 固定格式的一行文本。差异部分交给子类的 getTypeName()、getCounterpart()。 */
    public final String format() {
        return String.format("%-8s %-6s %s %-18s %14s  %-10s 余额:%14s  %s",
                id,
                getTypeName(),                                   // 差异点①
                occurredAt.format(FMT),
                getCounterpart(),                                // 差异点②
                amount.toPlainString(),
                accountName,
                balanceAfter == null ? "-" : balanceAfter.toPlainString(),
                status.getLabel());
    }

    // ================= 抽象方法：由子类决定 =================

    /** 方向：收入或支出。 */
    public abstract Direction getDirection();

    /** 单据类型名，如「收入单」。 */
    public abstract String getTypeName();

    /** 往来方描述，如「付款方:工资公司」。 */
    public abstract String getCounterpart();

    // ================= 普通方法 =================

    /** 作废：仅修改状态。余额冲销由 BillService 负责（职责分离）。 */
    public void markVoided() {
        this.status = BillStatus.VOIDED;
    }

    public void markEffective() {
        this.status = BillStatus.EFFECTIVE;
    }

    /** 时间升序；同一时间按单号排序。 */
    @Override
    public int compareTo(Bill other) {
        int c = occurredAt.compareTo(other.occurredAt);
        return c != 0 ? c : id.compareTo(other.id);
    }

    /** 以 id 判等。 */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Bill)) {
            return false;
        }
        Bill other = (Bill) o;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    // ================= getter / setter（setter 做校验） =================

    public String getId() {
        return id;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    /** 金额必须大于 0。0 元单据没有意义，负数由方向表示。 */
    public void setAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BizException("金额必须大于 0");
        }
        this.amount = amount;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        if (occurredAt == null) {
            throw new BizException("发生时间不能为空");
        }
        this.occurredAt = occurredAt;
    }

    public String getAccountId() {
        return accountId;
    }

    public String getAccountName() {
        return accountName;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public String getPartner() {
        return partner;
    }

    public void setPartner(String partner) {
        if (partner == null || partner.trim().isEmpty()) {
            throw new BizException("往来方不能为空");
        }
        this.partner = partner.trim();
    }

    public String getRemark() {
        return remark;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public void setBalanceAfter(BigDecimal balanceAfter) {
        this.balanceAfter = balanceAfter;
    }

    public BillStatus getStatus() {
        return status;
    }
}
