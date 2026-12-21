package com.finance.service;

import com.finance.dao.AccountDao;
import com.finance.dao.BillDao;
import com.finance.entity.Account;
import com.finance.entity.Bill;
import com.finance.entity.BillStatus;
import com.finance.entity.Direction;
import com.finance.entity.User;
import com.finance.exception.BillNotFoundException;
import com.finance.exception.BizException;
import com.finance.util.HtmlReportExporter;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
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
 * 概览共用基础统计，完整报表和文件生成仅向本账本管理员开放。
 */
public class ReportService {

    private final BillDao billDao;
    private final AccountDao accountDao;
    private final UnitOfWork uow;

    /** 兼容只使用基础统计的调用方。 */
    public ReportService(BillDao billDao, AccountDao accountDao) {
        this(billDao, accountDao, null);
    }

    public ReportService(BillDao billDao, AccountDao accountDao, UnitOfWork uow) {
        this.billDao = billDao;
        this.accountDao = accountDao;
        this.uow = uow;
    }

    public static final class GeneratedReport {
        public final FinancialReport report;
        public final Path file;

        private GeneratedReport(FinancialReport report, Path file) {
            this.report = report;
            this.file = file;
        }
    }

    private void requireReportAccess(User operator) {
        if (uow == null) throw new BizException("未配置报表权限校验");
        uow.requireAdmin(operator);
    }

    public FinancialReport previewReport(User operator, LocalDate from, LocalDate to) {
        requireReportAccess(operator);
        return new FinancialReport(from, to, operator.getUsername(),
                effectiveBetween(from, to).collect(Collectors.toList()),
                lowBalanceAccounts(FinancialReport.LOW_BALANCE));
    }

    /** 仅写报表文件，返回与文件完全相同的统计快照供界面显示。 */
    public GeneratedReport generateReport(User operator, LocalDate from, LocalDate to) {
        FinancialReport report = previewReport(operator, from, to);
        Path directory = Path.of("export", "reports");
        try {
            return new GeneratedReport(report, HtmlReportExporter.write(report, directory));
        } catch (IOException | SecurityException ex) {
            throw new BizException("无法保存报表，请检查 " + directory + " 的写入权限和磁盘空间。", ex);
        }
    }

    public Bill reportBill(User operator, String id) {
        requireReportAccess(operator);
        return billDao.findById(id).orElseThrow(() -> new BillNotFoundException(id));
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

    /** 只汇总区间内的生效单据，首末月可不足整月。 */
    public Map<YearMonth, BigDecimal> monthly(LocalDate from, LocalDate to, Direction direction) {
        return effectiveBetween(from, to).filter(b -> b.getDirection() == direction)
                .collect(Collectors.groupingBy(b -> YearMonth.from(b.getOccurredAt()), TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, Bill::getAmount, BigDecimal::add)));
    }

    public List<Bill> top(LocalDate from, LocalDate to, Direction direction, int n) {
        return effectiveBetween(from, to).filter(b -> b.getDirection() == direction)
                .sorted(Comparator.comparing(Bill::getAmount).reversed().thenComparing(Comparator.naturalOrder()))
                .limit(n).collect(Collectors.toList());
    }

    // ================= 私有辅助 =================

    /** 区间内、已生效的单据流。 */
    private Stream<Bill> effectiveBetween(LocalDate from, LocalDate to) {
        LedgerRules.dates(from, to);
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
