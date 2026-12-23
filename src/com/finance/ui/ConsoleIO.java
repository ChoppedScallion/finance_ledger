package com.finance.ui;

import java.io.*;
import java.util.*;
import java.math.BigDecimal;
import com.finance.exception.BizException;

public final class ConsoleIO {
    private final Scanner scanner;
    private final PrintStream out;
    private final Console console;
    public ConsoleIO(InputStream in,PrintStream out) {
        console=in==System.in?System.console():null;
        this.out=out;
        scanner=new Scanner(in);
    }
    public String readLine(String prompt) {
        out.print(prompt); out.flush();
        if (console!=null) {
            String line=console.readLine();
            if (line==null) throw new NoSuchElementException();
            return line.strip();
        }
        return scanner.nextLine().strip();
    }
    public String password(String prompt) {
        if (console==null) { out.print(prompt); out.flush(); return scanner.nextLine(); }
        char[] input=console.readPassword("%s",prompt);
        if (input==null) throw new NoSuchElementException();
        try { return new String(input); } finally { Arrays.fill(input,' '); }
    }
    public int readInt(String prompt,int min,int max) {
        while (true) {
            try {
                int n=Integer.parseInt(readLine(prompt));
                if (n>=min && n<=max) return n;
            } catch (NumberFormatException ignored) {}
            out.println("请输入 "+min+" 到 "+max+" 的整数");
        }
    }
    public BigDecimal amount(boolean optional) {
        String raw=readLine(optional?"订单约定总额（元，未确认请留空）：":"订单约定总额（元）：");
        if (raw.isEmpty() && optional) return null;
        try { return new BigDecimal(raw); }
        catch (NumberFormatException e) { throw new BizException("请填写有效金额"); }
    }
}
