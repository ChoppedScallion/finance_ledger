package com.finance.util;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * 数据文件锁：防止两个程序实例同时写同一份数据。
 * 利用 {@link FileLock} 在 data.lock 上加排他锁；拿不到锁就拒绝启动。
 */
public final class LedgerLock implements AutoCloseable {

    private final FileChannel channel;
    private final FileLock lock;

    private LedgerLock(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    /**
     * 尝试获取排他锁。
     *
     * @param lockFile 锁文件路径（如 data/data.lock）
     * @return 获取成功返回锁对象
     * @throws IllegalStateException 已有其他实例持有锁
     */
    public static LedgerLock acquire(Path lockFile) throws IOException {
        FileChannel channel = FileChannel.open(lockFile,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock lock;
        try { lock = channel.tryLock(); }
        catch (IOException | RuntimeException ex) { channel.close(); throw ex; }
        if (lock == null) {
            channel.close();
            throw new IllegalStateException("数据已被其他实例占用：" + lockFile.toAbsolutePath());
        }
        return new LedgerLock(channel, lock);
    }

    @Override
    public void close() throws IOException {
        try {
            lock.release();
        } finally {
            channel.close();
        }
    }
}
