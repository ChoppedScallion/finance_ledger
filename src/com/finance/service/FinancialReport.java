package com.finance.service;

import com.finance.entity.Bill;
import com.finance.entity.Direction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 页面预览与文件共用的区间统计。只从传入的有效单据汇总，金额不经浮点数转换。 */
public final class FinancialReport {
    public final LocalDate from, to;
    public final LocalDateTime createdAt;
    public final String createdBy;
    public final int billCount;
    public final BigDecimal income, expense, net;
    public final List<CategoryRow> categories;
    public final List<MonthRow> months;
    public final List<RankedBill> largest;
    public final List<String> lowAccounts;
    public static final BigDecimal LOW_BALANCE = BigDecimal.valueOf(500);

    public static final class CategoryRow {
        public final Direction direction;
        public final String name;
        public final BigDecimal amount, percent;

        private CategoryRow(Direction direction, String name, BigDecimal amount, BigDecimal total) {
            this.direction = direction;
            this.name = name;
            this.amount = amount;
            this.percent = total.signum() == 0 ? BigDecimal.ZERO
                    : amount.movePointRight(2).divide(total, 1, RoundingMode.HALF_UP);
        }
    }

    public static final class MonthRow {
        public final YearMonth month;
        public final BigDecimal income, expense, net;

        private MonthRow(YearMonth month, Map<Direction, BigDecimal> totals) {
            this.month = month;
            this.income = totals.getOrDefault(Direction.INCOME, BigDecimal.ZERO);
            this.expense = totals.getOrDefault(Direction.EXPENSE, BigDecimal.ZERO);
            this.net = income.subtract(expense);
        }
    }

    public static final class RankedBill {
        public final Direction direction;
        public final int rank;
        public final String id, partner;
        public final LocalDate date;
        public final BigDecimal amount;

        private RankedBill(int rank, Bill bill) {
            this.rank = rank;
            this.direction = bill.getDirection();
            this.id = bill.getId();
            this.partner = bill.getPartner();
            this.date = bill.getOccurredAt().toLocalDate();
            this.amount = bill.getAmount();
        }
    }

    FinancialReport(LocalDate from, LocalDate to, String operator, List<Bill> bills, List<String> lowAccounts) {
        this.from = from;
        this.to = to;
        this.createdBy = operator;
        this.createdAt = LocalDateTime.now();
        this.billCount = bills.size();
        this.lowAccounts = List.copyOf(lowAccounts);

        Map<Direction, BigDecimal> sums = new EnumMap<>(Direction.class);
        Map<Direction, Map<String, BigDecimal>> byCategory = new EnumMap<>(Direction.class);
        Map<YearMonth, Map<Direction, BigDecimal>> byMonth = new TreeMap<>();
        Map<Direction, List<Bill>> top = new EnumMap<>(Direction.class);
        Comparator<Bill> order = Comparator.comparing(Bill::getAmount).reversed()
                .thenComparing(Comparator.naturalOrder());
        for (Bill bill : bills) {
            Direction d = bill.getDirection();
            sums.merge(d, bill.getAmount(), BigDecimal::add);
            byCategory.computeIfAbsent(d, k -> new TreeMap<>())
                    .merge(bill.getCategoryName(), bill.getAmount(), BigDecimal::add);
            byMonth.computeIfAbsent(YearMonth.from(bill.getOccurredAt()), k -> new EnumMap<>(Direction.class))
                    .merge(d, bill.getAmount(), BigDecimal::add);

            // 每个方向只保留前三名，同额按时间、单号稳定排序。
            List<Bill> leaders = top.computeIfAbsent(d, k -> new ArrayList<>());
            leaders.add(bill);
            leaders.sort(order);
            if (leaders.size() > 3) leaders.remove(3);
        }
        income = sums.getOrDefault(Direction.INCOME, BigDecimal.ZERO);
        expense = sums.getOrDefault(Direction.EXPENSE, BigDecimal.ZERO);
        net = income.subtract(expense);
        List<CategoryRow> categoryRows = new ArrayList<>();
        List<MonthRow> monthRows = new ArrayList<>();
        List<RankedBill> ranked = new ArrayList<>();
        for (Direction d : Direction.values()) {
            byCategory.getOrDefault(d, Map.of()).forEach((name, amount) ->
                    categoryRows.add(new CategoryRow(d, name, amount, sums.get(d))));
            int rank = 0;
            for (Bill bill : top.getOrDefault(d, List.of())) ranked.add(new RankedBill(++rank, bill));
        }
        byMonth.forEach((month, totals) -> monthRows.add(new MonthRow(month, totals)));
        categories = List.copyOf(categoryRows);
        months = List.copyOf(monthRows);
        largest = List.copyOf(ranked);
    }
}
