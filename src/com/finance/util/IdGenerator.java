package com.finance.util;

import java.util.UUID;

/** 非单据实体的 ID 生成器：前缀 + 12 位大写十六进制。 */
public final class IdGenerator {

    private IdGenerator() {
    }

    public static String newId(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }
}
