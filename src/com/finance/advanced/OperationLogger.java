package com.finance.advanced;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/** 异步操作日志：业务线程 log() 只入队，后台线程负责写 operation.log。 */
public class OperationLogger {

    private final BlockingQueue<String> queue = new LinkedBlockingQueue<>();//BlockingQueue LinkedBlockingQueue 阻塞队列
    private final Path logFile;
    private final Thread consumer;
    private static final String STOP = "";

    public OperationLogger(Path logFile) {
        //设置日志文件路径
        this.logFile = logFile;
        //创建后台线程
        this.consumer = new Thread(this::drainLoop, "log-writer");
        this.consumer.setDaemon(true);
        this.consumer.start();
    }

    /** 生产者：非阻塞入队，业务线程不必等待磁盘 IO。 */
    public void log(String operator, String action) {
        queue.offer(LocalDateTime.now() + " | " + operator + " | " + action);
    }

    /** 优雅收尾：停掉后台线程前把队列里没写的日志刷完。 */
    public void flushAndStop() {
        queue.offer(STOP);
        try {
            consumer.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        for (String line = queue.poll(); line != null; line = queue.poll()) {
            append(line);
        }
    }

    /** 消费者：阻塞取出并写入文件。 */
    private void drainLoop() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                String line = queue.take();
                if (STOP.equals(line)) break;          // 队列为空时阻塞等待
                append(line);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();     // 恢复中断标志，让线程正常结束
        }
    }

    private void append(String line) {
        try {
            Path dir = logFile.toAbsolutePath().getParent();
            if (dir != null) {
                Files.createDirectories(dir);
            }
            Files.write(logFile, (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("[日志写入失败] " + e.getMessage());
        }
    }

    public static void main(String[] args) throws InterruptedException {
        OperationLogger logger = new OperationLogger(Paths.get("data", "operation.log"));
        logger.log("admin", "登录");
        logger.log("admin", "录入收入 B000001");
        Thread.sleep(200);      // 给后台线程一点时间写完（演示用）
    }
}
