package com.finance.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录限速：同一账号连续失败 5 次后锁定 30 秒。
 * 进程内计数（教学版）；多进程部署应落库或用统一缓存。
 */
public final class LoginGuard {

    public static final int MAX_FAILURES = 5;
    public static final long LOCK_SECONDS = 30;

    private static final class Entry {
        int failures;           // 登录失败次数
        Instant lockedUntil;    // 锁定结束时间 Instant绝对时刻 如2026-12-11T08:38:53Z
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    /** 账号当前剩余锁定秒数，0 表示未锁定。 */
    public long lockedSecondsLeft(String username) {
        Entry e = entries.get(username);
        if (e == null || e.lockedUntil == null) { //账号不存在或未被锁定
            return 0;
        }
        long left = (Duration.between(Instant.now(), e.lockedUntil).toMillis() + 999) / 1000;
        return Math.max(0, left);//left可能小于0，说明锁定已过期，返回0表示未锁定
    }

    /** 登录失败时调用；返回本次失败后账号是否被锁定。 */
    public boolean recordFailure(String username) {
        Entry e = entries.computeIfAbsent(username, k -> new Entry());
        synchronized (e) {
            e.failures++;
            if (e.failures >= MAX_FAILURES) {
                e.lockedUntil = Instant.now().plusSeconds(LOCK_SECONDS);
                e.failures = 0;
                return true;//用于报5次失败后锁定30秒的信息
            }
            return false;
        }
    }

    /** 登录成功时调用，清空失败计数。 */
    public void recordSuccess(String username) {
        Entry e = entries.get(username);
        if (e != null) {
            synchronized (e) {
                e.failures = 0;
                e.lockedUntil = null;
            }
        }
    }
}
