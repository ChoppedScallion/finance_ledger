package com.finance.util;

import java.nio.file.*;
import java.io.IOException;

public final class LegacyDetector {
    private LegacyDetector() {}
    public static void check(Path root) throws IOException {
        if (Files.exists(root.resolve("accounts.txt")) || Files.exists(root.resolve("bills/")))
            throw new IOException("检测到旧账本数据，请先把它备份到 backup 后再启动。");
    }
}
