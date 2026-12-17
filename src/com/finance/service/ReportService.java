package com.finance.service;

import com.finance.dao.AccountDao;
import com.finance.dao.BillDao;
import com.finance.entity.Account;
import com.finance.entity.Bill;
import com.finance.entity.BillStatus;
import com.finance.entity.Direction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 统计报表。所有账单都是公司账，全员可见；
 * 只统计「已生效」的单据（已作废的不计入）。
 */
public class ReportService {

    private final BillDao billDao;
    private final AccountDao accountDao;

    public ReportService(BillDao billDao, AccountDao accountDao) {
        this.billDao = billDao;
        this.accountDao = accountDao;
    }

    /**
     * 按方向汇总金额（收入合计、支出合计）。
     * groupingBy 的第二个参数指定结果 Map 的实现类：EnumMap 按枚举声明顺序排列，且比 HashMap 更快。
     */
    public Map<Direction, BigDecimal> summaryByDirection(LocalDate from, LocalDate to) {
        return effectiveBetween(from, to)
                .collect(Collectors.groupingBy(Bill::getDirection,
                        () -> new EnumMap<Direction, BigDecimal>(Direction.class),
                        Collectors.reducing(BigDecimal.ZERO, Bill::getAmount, BigDecimal::add)));
    }

    /** 支出按分类汇总。TreeMap 让分类名自动排序。 */
    public Map<String, BigDecimal> expenseByCategory(LocalDate from, LocalDate to) {
        return effectiveBetween(from, to)
                .filter(b -> b.getDirection() == Direction.EXPENSE)
                .collect(Collectors.groupingBy(Bill::getCategoryName, TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, Bill::getAmount, BigDecimal::add)));
    }

    /** 收入按分类汇总。TreeMap 让分类名自动排序。 */
    public Map<String, BigDecimal> incomeByCategory(LocalDate from, LocalDate to) {
        return effectiveBetween(from, to)
                .filter(b -> b.getDirection() == Direction.INCOME)
                .collect(Collectors.groupingBy(Bill::getCategoryName, TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, Bill::getAmount, BigDecimal::add)));
    }

    /** 按月统计某年的支出（月份作为键，自动升序）。 */
    public Map<YearMonth, BigDecimal> monthlyExpense(int year) {
        return effectiveBills()
                .filter(b -> b.getDirection() == Direction.EXPENSE)
                .filter(b -> b.getOccurredAt().getYear() == year)
                .collect(Collectors.groupingBy(b -> YearMonth.from(b.getOccurredAt()), TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, Bill::getAmount, BigDecimal::add)));
    }

    /** 按月统计某年的收入（月份作为键，自动升序）。 */
    public Map<YearMonth, BigDecimal> monthlyIncome(int year) {
        return effectiveBills()
                .filter(b -> b.getDirection() == Direction.INCOME)
                .filter(b -> b.getOccurredAt().getYear() == year)
                .collect(Collectors.groupingBy(b -> YearMonth.from(b.getOccurredAt()), TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, Bill::getAmount, BigDecimal::add)));
    }

    /** 支出 TOP N：金额降序；金额相同时按时间升序。 */
    public List<Bill> topExpenses(int n) {
        return effectiveBills()
                .filter(b -> b.getDirection() == Direction.EXPENSE)
                .sorted(Comparator.comparing(Bill::getAmount).reversed()
                        .thenComparing(Bill::getOccurredAt))
                .limit(n)
                .collect(Collectors.toList());
    }

    /** 收入 TOP N：金额降序；金额相同时按时间升序。 */
    public List<Bill> topIncomes(int n) {
        return effectiveBills()
                .filter(b -> b.getDirection() == Direction.INCOME)
                .sorted(Comparator.comparing(Bill::getAmount).reversed()
                        .thenComparing(Bill::getOccurredAt))
                .limit(n)
                .collect(Collectors.toList());
    }

    /** 余额低于阈值的账户名称列表（预警用）。 */
    public List<String> lowBalanceAccounts(BigDecimal threshold) {
        return accountDao.findAll().stream()
                .filter(a -> a.getBalance().compareTo(threshold) < 0)
                .map(Account::getName)
                .collect(Collectors.toList());
    }

    /**
     * flatMap 示例：把「账户列表」拍扁成「每一条单据明细」的文本行。
     */
    public List<String> allDetailLines() {
        return accountDao.findAll().stream()
                .flatMap(a -> billDao.findByAccountId(a.getId()).stream())
                .sorted()
                .map(Bill::format)
                .collect(Collectors.toList());
    }

    /** reduce 示例：账户余额合计。 */
    public BigDecimal totalBalance() {
        return accountDao.findAll().stream()
                .map(Account::getBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ================= 私有辅助 =================

    /** 区间内、已生效的单据流。 */
    private Stream<Bill> effectiveBetween(LocalDate from, LocalDate to) {
        return effectiveBills()
                .filter(b -> {
                    LocalDate d = b.getOccurredAt().toLocalDate();
                    return !d.isBefore(from) && !d.isAfter(to);
                });
    }

    /** 已生效的单据流。 */
    private Stream<Bill> effectiveBills() {
        return billDao.findAll().stream()
                .filter(this::isEffective);
    }

    private boolean isEffective(Bill b) {
        return b.getStatus() == BillStatus.EFFECTIVE;
    }
}
