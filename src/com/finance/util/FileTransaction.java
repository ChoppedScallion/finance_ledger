package com.finance.util;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.StandardOpenOption.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** 先原子发布完整撤销目录，再逐个替换文件。提交点为撤销目录改名成功。 */
class FileTransaction {
    private final Path root, pending;
    FileTransaction(Path root) {
        this.root = root;
        pending = root.resolve(".pending");
    }

    private static void write(Path file, byte[] data) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = Files.createTempFile(file.getParent(), ".order-", ".tmp");
        try {
            try (FileChannel ch = FileChannel.open(tmp, WRITE)) {
                ByteBuffer buf = ByteBuffer.wrap(data);
                while (buf.hasRemaining()) ch.write(buf);
                ch.force(true);
            }
            Files.move(tmp, file, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }

    private void finish() throws IOException {
        Path done = root.resolve(".done-" + UUID.randomUUID());
        Files.move(pending, done, ATOMIC_MOVE);
        clean(done);
    }

    private void clean(Path dir) {
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path p : (Iterable<Path>)paths.sorted(Comparator.reverseOrder())::iterator)
                Files.deleteIfExists(p);
        } catch (IOException | RuntimeException ignored) {
            System.err.println("事务临时目录待清理 " + dir.getFileName());
        }
    }

    void recover() throws IOException {
        if (!Files.exists(pending)) return;
        List<String> lines = Files.readAllLines(pending.resolve("index"));
        if (lines.isEmpty()) throw new IOException("事务清单损坏，请检查备份");
        int i = 0;
        for (String line : lines) {
            if (!line.matches("[01](users.txt|sequence.txt|order-types.txt|operation.log|orders/O[0-9]+.txt)".replace(".", "\\.")))
                throw new IOException("事务路径异常");
            Path target = root.resolve(line.substring(1));
            if (line.startsWith("0")) Files.deleteIfExists(target);
            else write(target, Files.readAllBytes(pending.resolve(String.valueOf(i))));
            i++;
        }
        finish();
    }

    void replace(Path file, byte[] content) throws IOException {
        write(file, content);
    }

    void commit(Map<String,String> changes) throws IOException {
        if (Files.exists(pending)) throw new IOException("存在未恢复的事务，请重启");
        Path stage = Files.createTempDirectory(root, ".stage-");
        boolean published = false;
        try {
            StringBuilder index = new StringBuilder();
            Map<Path,byte[]> updates = new LinkedHashMap<>();
            for (Map.Entry<String,String> entry : changes.entrySet()) {
                Path file = root.resolve(entry.getKey());
                byte[] data = entry.getValue().getBytes(UTF_8);
                boolean exists = Files.exists(file);
                if (exists) {
                    byte[] old = Files.readAllBytes(file);
                    if (Arrays.equals(old, data)) continue;
                    write(stage.resolve(String.valueOf(updates.size())), old);
                }
                index.append(exists ? '1' : '0').append(entry.getKey()).append('\n');
                updates.put(file, data);
            }
            if (updates.isEmpty()) return;
            write(stage.resolve("index"), index.toString().getBytes(UTF_8));
            Files.move(stage, pending, ATOMIC_MOVE);
            published = true;
            for (Map.Entry<Path,byte[]> item : updates.entrySet()) replace(item.getKey(), item.getValue());
            finish();
        } catch (IOException | RuntimeException ex) {
            if (published) {
                try { recover(); }
                catch (IOException | RuntimeException error) { ex.addSuppressed(error); }
            }
            throw ex;
        } finally {
            if (!published) clean(stage);
        }
    }
}
