package com.finance.util;

import com.finance.dao.DataStore;
import com.finance.entity.Account;
import com.finance.entity.Bill;
import com.finance.entity.BillStatus;
import com.finance.entity.Category;
import com.finance.entity.Direction;
import com.finance.entity.ExpenseBill;
import com.finance.entity.IncomeBill;
import com.finance.entity.Role;
import com.finance.entity.User;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 可读文本存储：所有数据都用 txt 落盘，便于人工查看与手改。
 * 布局：data/users.txt（账号密码，密码为 SHA-256 摘要）、data/accounts.txt（账户）、
 * data/categories.txt（分类）、data/bills/ 下每张单据一个 txt 文件。
 * 写盘策略：先写临时文件，成功后原子替换正式文件，避免写一半损坏数据。
 */
public class DataFileStorage {

    private final Path usersFile;
    private final Path accountsFile;
    private final Path categoriesFile;
    private final Path billsDir;

    /** 以 data 目录为根，内部自行解析各文件位置。 */
    public DataFileStorage(Path dataDir) {
        this.usersFile = dataDir.resolve("users.txt");
        this.accountsFile = dataDir.resolve("accounts.txt");
        this.categoriesFile = dataDir.resolve("categories.txt");
        this.billsDir = dataDir.resolve("bills");
    }

    /**
     * 读取全部数据。
     * @return 主数据文件不存在时返回 null（由调用方决定首次初始化）
     * @throws IOException 文件损坏或格式错误
     */
    public DataStore load() throws IOException {
        if (!Files.exists(usersFile)) {
            return null;
        }
        DataStore store = new DataStore();
        readUsers(store);
        readAccounts(store);
        readCategories(store);
        readBills(store);
        return store;
    }

    /** 保存全部数据：先写单据，再写三类主数据。写失败抛异常，由 UnitOfWork 撤销内存。 */
    public void save(DataStore store) throws IOException {
        writeBills(store);
        writeUsers(store);
        writeAccounts(store);
        writeCategories(store);
        store.clearDirty();
    }

    // ================= 读取 =================

    /** 逐行读用户：ID | 用户名 | 密码摘要 | 角色 | 创建时间。 */
    private void readUsers(DataStore store) throws IOException {
        for (String line : readDataLines(usersFile)) {
            String[] f = line.split("\\|", -1);
            User u = new User(f[0], f[1], f[2], Role.valueOf(f[3]), LocalDateTime.parse(f[4]));
            store.getUsers().put(u.getId(), u);
        }
    }

    /** 逐行读账户：ID | 名称 | 期初余额 | 当前余额。 */
    private void readAccounts(DataStore store) throws IOException {
        for (String line : readDataLines(accountsFile)) {
            String[] f = line.split("\\|", -1);
            Account a = new Account(f[0], f[1], new BigDecimal(f[2]));
            BigDecimal target = new BigDecimal(f[3]);
            if (target.compareTo(a.getBalance()) != 0) {
                a.adjustBalance(target.subtract(a.getBalance()));
            }
            store.getAccounts().put(a.getId(), a);
        }
    }

    /** 逐行读分类：ID | 名称（兼容旧版带方向的三列格式，方向已废弃）。 */
    private void readCategories(DataStore store) throws IOException {
        for (String line : readDataLines(categoriesFile)) {
            String[] f = line.split("\\|", -1);
            store.getCategories().put(f[0], new Category(f[0], f[1]));
        }
    }

    /** 扫描 bills 文件夹，每张单据一个 txt，并据最大单号恢复序列。 */
    private void readBills(DataStore store) throws IOException {
        if (!Files.isDirectory(billsDir)) {
            return;
        }
        long maxSeq = 0;
        List<Path> files;
        try (Stream<Path> s = Files.list(billsDir)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".txt"))
                    .collect(Collectors.toList());
        }
        for (Path file : files) {
            Bill bill = parseBill(file, store);
            if (bill != null) {
                store.getBills().put(bill.getId(), bill);
                maxSeq = Math.max(maxSeq, seqOf(bill.getId()));
            }
        }
        store.setBillSeq(maxSeq);
    }

    /** 把单张单据的 key=value 文本还原成 Bill 对象。 */
    private Bill parseBill(Path file, DataStore store) throws IOException {
        String id = null, direction = null, time = null, accountId = null, categoryId = null;
        String amount = null, partner = null, remark = null, createdBy = null;
        String balanceAfter = null, status = null;
        try (BufferedReader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = r.readLine()) != null) {
                int i = line.indexOf('=');
                if (i < 0) {
                    continue;
                }
                String k = line.substring(0, i).trim();
                String v = line.substring(i + 1);
                switch (k) {
                    case "单号": id = v; break;
                    case "方向": direction = v; break;
                    case "时间": time = v; break;
                    case "账户ID": accountId = v; break;
                    case "分类ID": categoryId = v; break;
                    case "金额": amount = v; break;
                    case "往来方": partner = v; break;
                    case "备注": remark = v; break;
                    case "操作人": createdBy = v; break;
                    case "余额快照": balanceAfter = v; break;
                    case "状态": status = v; break;
                    default: break;
                }
            }
        }
        if (id == null || direction == null || time == null || accountId == null || categoryId == null) {
            return null;
        }
        Account account = store.getAccounts().get(accountId);
        Category category = store.getCategories().get(categoryId);
        if (account == null || category == null) {
            return null;
        }
        Bill bill = Direction.valueOf(direction) == Direction.INCOME
                ? new IncomeBill(id, new BigDecimal(amount), LocalDateTime.parse(time),
                        account, category, partner, remark, createdBy)
                : new ExpenseBill(id, new BigDecimal(amount), LocalDateTime.parse(time),
                        account, category, partner, remark, createdBy);
        if (balanceAfter != null && !balanceAfter.isEmpty()) {
            bill.setBalanceAfter(new BigDecimal(balanceAfter));
        }
        if (BillStatus.VOIDED.name().equals(status)) {
            bill.markVoided();
        }
        return bill;
    }

    /** 读取一个主数据文件的非空、非注释行。 */
    private List<String> readDataLines(Path file) throws IOException {
        if (!Files.exists(file)) {
            return List.of();
        }
        List<String> lines;
        try (Stream<String> s = Files.lines(file, StandardCharsets.UTF_8)) {
            lines = s.map(String::trim)
                    .filter(l -> !l.isEmpty() && !l.startsWith("#"))
                    .collect(Collectors.toList());
        }
        return lines;
    }

    // ================= 写入 =================

    /** 写用户：账号密码（密码为摘要）。 */
    private void writeUsers(DataStore store) throws IOException {
        StringBuilder sb = new StringBuilder("# 财务收支记账系统 - 用户（密码为 SHA-256 摘要，非明文）\n");
        sb.append("# 字段：ID | 用户名 | 密码摘要 | 角色 | 创建时间\n");
        for (User u : store.getUsers().values()) {
            sb.append(u.getId()).append('|').append(u.getUsername()).append('|')
                    .append(u.getPasswordHash()).append('|').append(u.getRole().name()).append('|')
                    .append(u.getCreatedAt()).append('\n');
        }
        atomicWrite(usersFile, sb.toString());
    }

    /** 写账户。 */
    private void writeAccounts(DataStore store) throws IOException {
        StringBuilder sb = new StringBuilder("# 财务收支记账系统 - 账户（全部为公司账户）\n");
        sb.append("# 字段：ID | 名称 | 期初余额 | 当前余额\n");
        for (Account a : store.getAccounts().values()) {
            sb.append(a.getId()).append('|').append(a.getName()).append('|')
                    .append(a.getInitialBalance().toPlainString()).append('|')
                    .append(a.getBalance().toPlainString()).append('\n');
        }
        atomicWrite(accountsFile, sb.toString());
    }

    /** 写分类。 */
    private void writeCategories(DataStore store) throws IOException {
        StringBuilder sb = new StringBuilder("# 财务收支记账系统 - 分类（收入支出共用）\n");
        sb.append("# 字段：ID | 名称\n");
        for (Category c : store.getCategories().values()) {
            sb.append(c.getId()).append('|').append(c.getName()).append('\n');
        }
        atomicWrite(categoriesFile, sb.toString());
    }

    /** 写单据：每单一个 txt；同时清理内存里已删除的多余文件。 */
    private void writeBills(DataStore store) throws IOException {
        Files.createDirectories(billsDir);
        for (Bill b : store.getBills().values()) {
            writeBill(b);
        }
        try (Stream<Path> s = Files.list(billsDir)) {
            for (Path p : s.filter(x -> x.getFileName().toString().endsWith(".txt"))
                    .collect(Collectors.toList())) {
                String id = p.getFileName().toString().replace(".txt", "");
                if (!store.getBills().containsKey(id)) {
                    Files.deleteIfExists(p);
                }
            }
        }
    }

    /** 单张单据落盘：key=value，可读可改。 */
    private void writeBill(Bill b) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("单号=").append(b.getId()).append('\n');
        sb.append("类型=").append(b.getTypeName()).append('\n');
        sb.append("方向=").append(b.getDirection().name()).append('\n');
        sb.append("时间=").append(b.getOccurredAt()).append('\n');
        sb.append("账户ID=").append(b.getAccountId()).append('\n');
        sb.append("账户名=").append(b.getAccountName()).append('\n');
        sb.append("分类ID=").append(b.getCategoryId()).append('\n');
        sb.append("分类名=").append(b.getCategoryName()).append('\n');
        sb.append("金额=").append(b.getAmount().toPlainString()).append('\n');
        sb.append("往来方=").append(b.getPartner()).append('\n');
        sb.append("备注=").append(b.getRemark() == null ? "" : b.getRemark()).append('\n');
        sb.append("操作人=").append(b.getCreatedBy()).append('\n');
        sb.append("余额快照=").append(b.getBalanceAfter() == null ? "" : b.getBalanceAfter().toPlainString()).append('\n');
        sb.append("状态=").append(b.getStatus().name()).append('\n');
        atomicWrite(billsDir.resolve(b.getId() + ".txt"), sb.toString());
    }

    /** 写临时文件后原子替换，避免中途断电损坏正式文件。 */
    private void atomicWrite(Path file, String content) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (BufferedWriter w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
            w.write(content);
        }
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** 从单号 B000001 提取序号 1。 */
    private long seqOf(String billId) {
        try {
            return Long.parseLong(billId.substring(1));
        } catch (Exception e) {
            return 0;
        }
    }
}
