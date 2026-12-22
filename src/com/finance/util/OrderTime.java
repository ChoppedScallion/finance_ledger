package com.finance.util;

import com.finance.exception.BizException;
import java.time.*;
import java.time.format.*;

public final class OrderTime {
    private OrderTime() {}
    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu.M.d")
            .withResolverStyle(ResolverStyle.STRICT);
    public static LocalDate date(String text) {
        try { return LocalDate.parse(text.strip().replace('-', '.'), DATE); }
        catch (DateTimeException e) { throw new BizException("日期无效，请按 2026-10-02 或 2026.10.2 填写"); }
    }
    public static LocalDateTime parse(String text) {
        if (text == null || text.isBlank()) return null;
        if (!text.strip().contains(" ")) return date(text).atStartOfDay();
        try { return LocalDateTime.parse(text.strip(), TIME); }
        catch (DateTimeException e) { throw new BizException("请按 yyyy-MM-dd HH:mm:ss 填写下单时间"); }
    }
    public static String show(LocalDateTime time) { return time == null ? "" : TIME.format(time); }

    public static final class Range {
        public final LocalDate first, last;
        private final LocalDateTime begin, end;
        public Range(LocalDate first, LocalDate last) {
            if (first == null || last == null || first.isAfter(last))
                throw new BizException("请填写完整日期，开始日期不能晚于结束日期");
            this.first = first;
            this.last = last;
            begin = first.atStartOfDay();
            end = last.equals(LocalDate.MAX) ? null : last.plusDays(1).atStartOfDay();
        }
        public boolean includes(LocalDateTime time) {
            return !time.isBefore(begin) && (end == null || time.isBefore(end));
        }
    }
}
