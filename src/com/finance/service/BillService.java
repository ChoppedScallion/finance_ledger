package com.finance.service;

import com.finance.dao.AccountDao;
import com.finance.dao.BillDao;
import com.finance.dao.CategoryDao;
import com.finance.entity.Account;
import com.finance.entity.Bill;
import com.finance.entity.BillStatus;
import com.finance.entity.Category;
import com.finance.entity.Direction;
import com.finance.entity.ExpenseBill;
import com.finance.entity.IncomeBill;
import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.AuthException;
import com.finance.exception.BalanceNotEnoughException;
import com.finance.exception.BillNotFoundException;
import com.finance.exception.BizException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 单据业务：录入、作废、查询。
 * 所有账单直接记在公司账户上；余额只能通过本类修改，界面层不得直接调用 Account.adjustBalance。
 */
public class BillService {

    private final UnitOfWork uow;
    private final AccountDao accountDao;
    private final CategoryDao categoryDao;
    private final BillDao billDao;

    public BillService(UnitOfWork uow, AccountDao accountDao, CategoryDao categoryDao, BillDao billDao) {
        this.uow = uow;
        this.accountDao = accountDao;
        this.categoryDao = categoryDao;
        this.billDao = billDao;
    }

    /** 录入单据，发生时间取当前时间。 */
    public Bill createBill(User operator, Direction direction, String accountId, String categoryId,
                           BigDecimal amount, String partner, String remark) {
        return createBill(operator, direction, accountId, categoryId, amount, partner, remark,
                LocalDateTime.now());
    }

    /**
     * 录入收入单或支出单（完整版，可指定发生时间，便于补录与测试）。
     * 两阶段：先校验，后生效。
     */
    public Bill createBill(User operator, Direction direction, String accountId, String categoryId,
                           BigDecimal amount, String partner, String remark, LocalDateTime occurredAt) {
        // ================= 第一阶段：只校验，不修改任何状态 =================
        uow.requireMember(operator);
        if (direction == null) {
            throw new BizException("单据方向不能为空");
        }
        amount = LedgerRules.amount(amount, false);
        if (occurredAt == null) throw new BizException("发生时间不能为空");
        LedgerRules.text(partner, false);
        LedgerRules.text(remark, false);
        if (partner == null || partner.trim().isEmpty()) {
            throw new BizException("往来方不能为空");
        }
        Account account = accountDao.findById(accountId)
                .orElseThrow(() -> new BizException("账户不存在：" + accountId));
        Category category = categoryDao.findById(categoryId)
                .orElseThrow(() -> new BizException("分类不存在：" + categoryId));
        if (category.getDirection() != direction) {
            throw new BizException("所选分类与单据收支方向不匹配");
        }
        // 收入为正，支出为负（方向决定符号）
        BigDecimal signed = direction == Direction.INCOME ? amount : amount.negate();
        BigDecimal balanceBefore = account.getBalance();
        BigDecimal balanceAfter = balanceBefore.add(signed);
        if (balanceAfter.signum() < 0) {
            throw new BalanceNotEnoughException(account.getName(), account.getBalance(), amount);
        }

        // ================= 第二阶段：生效（改余额 + 存单据 + 写盘） =================
        long previousSequence = uow.getStore().getBillSeq();
        Bill bill = direction == Direction.INCOME
                ? new IncomeBill(uow.getStore().nextBillId(), amount, occurredAt,
                        account, category, partner, remark, operator.getUsername())
                : new ExpenseBill(uow.getStore().nextBillId(), amount, occurredAt,
                        account, category, partner, remark, operator.getUsername());
        bill.setBalanceAfter(balanceAfter);

        uow.commitOrRollback("录入单据 " + bill.getId(),
                () -> {
                    account.adjustBalance(signed);
                    billDao.save(bill);
                },
                () -> {
                    billDao.remove(bill.getId());
                    uow.getStore().setBillSeq(previousSequence);
                    account.adjustBalance(balanceBefore.subtract(account.getBalance()));
                });
        return bill;
    }

    /**
     * 作废单据：冲销余额，单据状态改为 VOIDED（单据本身保留，便于追溯）。
     * 权限：管理员可作废任何单据；普通用户只能作废自己录入的单据。
     */
    public void voidBill(User operator, String billId) {
        uow.requireMember(operator);
        Bill bill = billDao.findById(billId).orElseThrow(() -> new BillNotFoundException(billId));
        Account account = accountDao.findById(bill.getAccountId())
                .orElseThrow(() -> new BizException("账户不存在：" + bill.getAccountId()));

        boolean isOwner = operator.getUsername().equals(bill.getCreatedBy());
        if (operator.getRole() != Role.ADMIN && !isOwner) {
            throw new AuthException("普通用户只能作废自己录入的单据");
        }
        if (bill.getStatus() == BillStatus.VOIDED) {
            throw new BizException("单据 " + billId + " 已作废，无需重复操作");
        }

        // 冲销量：收入单作废需要减少余额，支出单作废需要增加余额
        BigDecimal reverse = bill.getDirection() == Direction.INCOME
                ? bill.getAmount().negate()
                : bill.getAmount();
        if (account.getBalance().add(reverse).signum() < 0) {
            throw new BalanceNotEnoughException(account.getName(), account.getBalance(), bill.getAmount());
        }

        BigDecimal balanceBefore = account.getBalance();
        uow.commitOrRollback("作废单据 " + bill.getId(),
                () -> {
                    account.adjustBalance(reverse);
                    bill.markVoided();
                },
                () -> {
                    account.adjustBalance(balanceBefore.subtract(account.getBalance()));
                    bill.markEffective();
                });
    }

    /**
     * 按日期区间与方向查询单据（方向为 null 表示不限）。
     * 账都是公司账，登录即可查询，结果按时间升序（依赖 Bill.compareTo）。
     */
    public List<Bill> query(User operator, LocalDate from, LocalDate to, Direction direction) {
        return query(operator, from, to, direction, null, null, null);
    }

    /**
     * 带筛选条件的查询（条件为 null/空白表示不限）。
     *
     * @param status        只看已生效 / 只看未生效（已作废）/ null 全部
     * @param partnerKeyword 往来方关键字（含即命中，忽略大小写）
     * @param accountId     只看某个账户的收支 / null 全部账户
     */
    public List<Bill> query(User operator, LocalDate from, LocalDate to, Direction direction,
                            BillStatus status, String partnerKeyword, String accountId) {
        uow.requireMember(operator);
        LedgerRules.dates(from, to);
        String kw = partnerKeyword == null ? "" : partnerKeyword.trim().toLowerCase();
        return billDao.findAll().stream()
                .filter(b -> direction == null || b.getDirection() == direction)
                .filter(b -> status == null || b.getStatus() == status)
                .filter(b -> kw.isEmpty()
                        || (b.getPartner() != null && b.getPartner().toLowerCase().contains(kw)))
                .filter(b -> accountId == null || accountId.equals(b.getAccountId()))
                .filter(b -> {
                    LocalDate d = b.getOccurredAt().toLocalDate();
                    return !d.isBefore(from) && !d.isAfter(to);
                })
                .sorted()
                .collect(Collectors.toList());
    }
}
