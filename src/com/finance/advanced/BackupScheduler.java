package com.finance.advanced;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 定时备份 data 目录（订单数据）。
 * <p>
 * 轮转策略：备份目录最多保留 {@link #KEEP} 份，超出删最旧；
 * SHA-256 摘要检测：内容没变就不产生新备份。
 */
public class BackupScheduler {

    public static final int KEEP = 50;

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private final Path sourceDir;
    private final Path backupDir;
    private final ScheduledExecutorService scheduler;
    private String lastDigest;

    public BackupScheduler(Path sourceDir, Path backupDir) {
        this.sourceDir = sourceDir;
        this.backupDir = backupDir;
        // 守护线程：主线程结束时，备份线程不会阻止 JVM 退出
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "backup-thread");
            t.setDaemon(true);
            return t;
        });
    }

    /** 启动：首次延迟 5 分钟，之后每次结束后再等 5 分钟。 */
    public void start() {
        scheduler.scheduleWithFixedDelay(this::backupOnce, 5, 5, TimeUnit.MINUTES);
    }

    public void stop() {
        scheduler.shutdownNow();
    }

    /** 单次备份。异常在这里捕获，否则调度器会悄悄停止后续任务。 */
    public void backupOnce() {
        synchronized (com.finance.util.DataFileStorage.class) {
            copySnapshot();
        }
    }

    private void copySnapshot() {
        try {
            if (!Files.isDirectory(sourceDir)) {
                return;
            }
            if (Files.exists(sourceDir.resolve(".pending"))) return;
            String digest = digestTree(sourceDir);
            if (lastDigest == null && Files.isDirectory(backupDir)) {
                try (Stream<Path> stream = Files.list(backupDir)) {
                    Path latest = stream.filter(BackupScheduler::automatic)
                            .max(Comparator.comparing(Path::getFileName)).orElse(null);
                    if (latest != null) lastDigest = digestTree(latest);
                }
            }
            if (digest.equals(lastDigest)) {
                return; // 内容没变，不产生新备份
            }
            Files.createDirectories(backupDir);
            String name = "orders-" + LocalDateTime.now().format(STAMP);
            Path target = backupDir.resolve(name);
            if (Files.exists(target)) target = backupDir.resolve(name + "-" + System.nanoTime());
            Path staging = Files.createTempDirectory(backupDir, ".partial-");
            copyTree(sourceDir, staging);
            Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE);
            lastDigest = digest;
            prune();
            System.out.println("[备份] 已生成 " + name);
        } catch (IOException e) {
            System.out.println("[备份失败] " + e.getMessage());
        }
    }

    /** 计算整个 data 目录内容的 SHA-256（路径 + 文件字节，按路径排序保证稳定）。备份目录自身不参与。 */
    private String digestTree(Path base) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            List<Path> files;
            try (Stream<Path> s = Files.walk(base)) {
                files = s.filter(Files::isRegularFile)
                        .filter(p -> (!base.equals(sourceDir) || !p.startsWith(backupDir)) && !temporary(base,p))
                        .filter(p -> !"data.lock".equals(p.getFileName().toString())) // 锁文件被独占，读不动也不用备
                        .sorted(Comparator.comparing(Path::toString))
                        .collect(Collectors.toList());
            }
            for (Path f : files) {
                md.update(base.relativize(f).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                md.update(Files.readAllBytes(f));
            }
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 不可用", e);
        }
    }

    private void copyTree(Path src, Path dst) throws IOException {
        try (Stream<Path> s = Files.walk(src)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                if (p.startsWith(backupDir) || temporary(src,p)) {
                    continue; // 备份目录在数据目录里时不能自打包，否则路径滚雪球
                }
                if ("data.lock".equals(p.getFileName().toString())) {
                    continue; // 实例锁文件被 FileLock 独占，复制会报「文件被锁定」
                }
                Path to = dst.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(to);
                } else {
                    Files.createDirectories(to.getParent());
                    Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static boolean automatic(Path dir) {
        return Files.isDirectory(dir, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                && dir.getFileName().toString().matches("orders-[0-9]{8}-[0-9]{6}(-[0-9]+)?");
    }

    private boolean temporary(Path base, Path file) {
        for (Path part : base.relativize(file))
            if (part.toString().startsWith(".")) return true;
        return false;
    }

    private void prune() throws IOException {
        if (!Files.isDirectory(backupDir)) {
            return;
        }
        List<Path> dirs;
        try (Stream<Path> s = Files.list(backupDir)) {
            dirs = s.filter(BackupScheduler::automatic)
                    .sorted(Comparator.comparing(Path::getFileName))
                    .collect(Collectors.toList());
        }
        for (int i = 0; i < dirs.size() - KEEP; i++) {
            deleteTree(dirs.get(i));
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) s.sorted(Comparator.reverseOrder())::iterator) {
                Files.deleteIfExists(p);
            }
        }
    }

    public static void main(String[] args) {
        BackupScheduler b = new BackupScheduler(Paths.get("data"), Paths.get("backup"));
        b.backupOnce();     // 演示：立即备份一次
        b.stop();
    }
}
