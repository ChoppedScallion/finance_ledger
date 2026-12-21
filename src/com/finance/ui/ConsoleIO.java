package com.finance.ui;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

/** 控制台输入工具：所有循环输入都在这里做校验，保证界面层不会因为乱输入而崩溃或死循环。 */
public final class ConsoleIO {

    private static final Scanner SCANNER = new Scanner(System.in);
    /** 输入日期格式 yyyy.M.d（月、日不带前导零）；存储仍为标准 ISO 日期。 */
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("uuuu.M.d")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);

    private ConsoleIO() {
    }

    /**
     * 读取一行：提示与输入在同一行，账号密码这类连续输入不打断排版。
     * 输入流结束（如 Ctrl+Z）时直接退出，避免死循环。
     */
    public static String readLine(String prompt) {
        System.out.print(prompt);
        return readRawLine();
    }

    /** 不带提示读取一行；输入流结束时直接退出程序。 */
    private static String readRawLine() {
        if (!SCANNER.hasNextLine()) { //SCANNER.hasNextLine() 判断有无输入，无输入则退出程序
            System.out.println("输入已结束，程序退出。");
            System.exit(0);
        }
        return SCANNER.nextLine().trim();
    }

    /**
     * 读取菜单序号：提示单独一行，输入在下一行（选项列在上面，换行更清楚）。
     * 不是整数或超出范围时重新输入。
     */
    public static int readInt(String prompt, int min, int max) {
        while (true) {
            System.out.println(prompt);
            String s = readRawLine();
            try {
                int v = Integer.parseInt(s);
                if (v >= min && v <= max) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
                // 下面统一提示
            }
            System.out.println("[提示] 请输入 " + min + " ~ " + max + " 之间的整数");
        }
    }

    /** 读取金额。使用字符串构造 BigDecimal，保证精度；范围由 {@link com.finance.util.Money} 统一校验。 */
    public static BigDecimal readMoney(String prompt) {
        return readMoney(prompt, false);
    }

    public static BigDecimal readMoney(String prompt, boolean allowZero) {
        while (true) {
            String s = readLine(prompt);
            try {
                BigDecimal value = new BigDecimal(s);
                if (allowZero && value.signum() == 0) return BigDecimal.ZERO;
                return com.finance.util.Money.normalize(value);
            } catch (NumberFormatException e) {
                System.out.println("[提示] 金额格式不正确，例如 123.45");
            } catch (IllegalArgumentException e) {
                System.out.println("[提示] " + e.getMessage());
            }
        }
    }

    /**
     * 读取日期，输入格式 2026.10.2（yyyy.M.d）。2 月 30 日这类不存在的日期也会被拒绝。
     * 提示语自动带上日期格式，避免用户现猜。
     */
    public static LocalDate readDate(String prompt) {
        String shown = prompt + "（格式 2026.10.2）";
        while (true) {
            String s = readLine(shown);
            try {
                return LocalDate.parse(s, DATE_FMT);
            } catch (DateTimeParseException e) {
                System.out.println("[提示] 日期格式应为 2026.10.2 这样的 yyyy.M.d，例如 2026.3.1");
            }
        }
    }
}
