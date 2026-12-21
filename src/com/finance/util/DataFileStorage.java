package com.finance.util;

import com.finance.dao.DataStore;
import com.finance.entity.Account;
import com.finance.entity.Bill;
import com.finance.entity.BillStatus;
import com.finance.entity.Category;
import com.finance.entity.Direction;
import java.util.LinkedHashMap;
import java.util.Map;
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
 * 布局：data/users.txt（账号密码，密码为 PBKDF2 摘要）、data/accounts.txt（账户）、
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
        if (Files.notExists(usersFile)) {
            if (Files.exists(accountsFile) || Files.exists(categoriesFile) || Files.isRegularFile(billsDir)
                    || (Files.isDirectory(billsDir) && hasBills()))
                throw new IOException("已有账本缺少 users.txt，请从备份恢复");
            return null;
        }
        try {
            DataStore store = new DataStore();
            readUsers(store);
            readAccounts(store);
            readCategories(store);
            readBills(store);
            return store;
        } catch (RuntimeException ex) {
            throw new IOException("账本格式错误，请检查主数据和单据文件", ex);
        }
    }

    private boolean hasBills() throws IOException {
        try (Stream<Path> files = Files.list(billsDir)) {
            return files.anyMatch(f -> f.getFileName().toString().endsWith(".txt"));
        }
    }

    /** 与备份共用磁盘锁。保存前记录变化文件的旧内容，普通 I/O 失败时逐个恢复。 */
    public void save(DataStore store) throws IOException {
        synchronized (DataFileStorage.class) {
            Map<Path,String> changes = new LinkedHashMap<>();
            changes.put(usersFile, usersText(store));
            changes.put(accountsFile, accountsText(store));
            changes.put(categoriesFile, categoriesText(store));
            Files.createDirectories(billsDir);
            for (Bill bill : store.getBills().values()) {
                changes.put(billsDir.resolve(bill.getId() + ".txt"), billText(bill));
            }
            Map<Path,String> previous = new LinkedHashMap<>();
            try {
                for (Map.Entry<Path,String> item : changes.entrySet()) {
                    Path file = item.getKey();
                    String original = Files.notExists(file) ? null : Files.readString(file);
                    if (item.getValue().equals(original)) continue;
                    atomicWrite(file, item.getValue());
                    previous.put(file, original);
                }
            } catch (IOException failure) {
                for (Map.Entry<Path,String> item : previous.entrySet()) {
                    try {
                        if (item.getValue() == null) Files.deleteIfExists(item.getKey());
                        else atomicWrite(item.getKey(), item.getValue());
                    } catch (IOException restore) {
                        failure.addSuppressed(restore);
                    }
                }
                throw failure;
            }
            store.clearDirty();
        }
    }

    // ================= 读取 =================

    /** 逐行读用户：ID | 用户名 | 密码摘要 | 角色 | 创建时间。 */
    private void readUsers(DataStore store) throws IOException {
        for (String line : readDataLines(usersFile)) {
            String[] f = line.split("\\|", -1);
            User u = new User(f[0], f[1], f[2], Role.valueOf(f[3]), LocalDateTime.parse(f[4]));
            if (f.length != 5 || store.getUsers().values().stream().anyMatch(x -> x.getUsername().equals(u.getUsername()))
                    || store.getUsers().put(u.getId(), u) != null)
                throw new IOException("users.txt 字段或编号错误");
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
            if (f.length != 4 || store.getAccounts().put(a.getId(), a) != null)
                throw new IOException("accounts.txt 字段或编号错误");
        }
    }

    /** 逐行读分类：ID | 名称 | 方向，兼容旧版两列。 */
    private void readCategories(DataStore store) throws IOException {
        for (String line : readDataLines(categoriesFile)) {
            String[] f = line.split("\\|", -1);
            Direction direction = f.length > 2 && !f[2].isEmpty()
                    ? Direction.valueOf(f[2]) : legacyCategoryDirection(f[0], f[1]);
            if (f.length > 3 || store.getCategories().put(f[0], new Category(f[0], f[1], direction)) != null)
                throw new IOException("categories.txt 字段或编号错误");
        }
        Category other = store.getCategories().get("C0007");
        if (other != null && other.getDirection() == null && "其他".equals(other.getName())) {
            store.getCategories().put("C0007", new Category("C0007", "其他收入", Direction.INCOME));
            String id = store.getCategories().containsKey("C0008") ? IdGenerator.newId("C") : "C0008";
            store.getCategories().put(id, new Category(id, "其他支出", Direction.EXPENSE));
        }
    }

    private Direction legacyCategoryDirection(String id, String name) {
        if ("C0001".equals(id) || "C0002".equals(id) || name.contains("收入") || "入股".equals(name)) return Direction.INCOME;
        if (name.contains("支出") || "C0003".equals(id) || "C0004".equals(id) || "C0005".equals(id) || "C0006".equals(id)) return Direction.EXPENSE;
        return null;
    }

    /** 扫描 bills 文件夹，每张单据一个 txt，并据最大单号恢复序列。 */
    private void readBills(DataStore store) throws IOException {
        if (!Files.isDirectory(billsDir)) {
            throw new IOException("单据目录 bills 缺失，请检查原账本");
        }
        long maxSeq = 0;
        List<Path> files;
        try (Stream<Path> s = Files.list(billsDir)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".txt"))
                    .collect(Collectors.toList());
        }
        for (Path file : files) {
            Bill bill = parseBill(file, store);
            if (!file.getFileName().toString().equals(bill.getId() + ".txt")
                    || store.getBills().put(bill.getId(), bill) != null)
                throw new IOException("单号与文件名不一致或重复 " + file.getFileName());
            maxSeq = Math.max(maxSeq, seqOf(bill.getId()));
        }
        store.setBillSeq(maxSeq);
    }

    /** 把单张单据的 key=value 文本还原成 Bill 对象。 */
    private Bill parseBill(Path file, DataStore store) throws IOException {
        String id = null, direction = null, time = null, accountId = null, categoryId = null;
        String amount = null, partner = null, remark = null, createdBy = null;
        String balanceAfter = null, status = null, accountName = null, categoryName = null;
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
                    case "账户名": accountName = v; break;
                    case "分类名": categoryName = v; break;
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
        if (id == null || direction == null || time == null || accountId == null || categoryId == null
                || amount == null || createdBy == null || createdBy.isBlank()
                || (!BillStatus.EFFECTIVE.name().equals(status) && !BillStatus.VOIDED.name().equals(status))) {
            throw new IOException("单据字段缺失或状态异常 " + file.getFileName());
        }
        Account account = store.getAccounts().get(accountId);
        Category category = store.getCategories().get(categoryId);
        if (account == null || category == null) throw new IOException("单据找不到账户或分类 " + id);
        // 构造历史快照时优先使用单据上的原名称，不修改当前主数据。
        if (accountName != null && !accountName.isBlank())
            account = new Account(accountId, accountName, BigDecimal.ZERO);
        if (categoryName != null && !categoryName.isBlank())
            category = new Category(categoryId, categoryName);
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
            throw new IOException("缺少主数据文件 " + file.getFileName());
        }
        List<String> lines;
        try (Stream<String> s = Files.lines(file, StandardCharsets.UTF_8)) {
            lines = s.map(String::trim)
                    .filter(l -> !l.isEmpty() && !l.startsWith("#"))
                    .collect(Collectors.toList());
        }
        if (lines.isEmpty()) throw new IOException("主数据为空 " + file.getFileName());
        return lines;
    }

    // ================= 写入 =================

    /** 写用户：账号密码（密码为摘要）。 */
    private String usersText(DataStore store) {
        StringBuilder sb = new StringBuilder("# 财务收支记账系统 - 用户（密码为 PBKDF2 摘要，非明文）\n");
        sb.append("# 字段：ID | 用户名 | 密码摘要 | 角色 | 创建时间\n");
        for (User u : store.getUsers().values()) {
            sb.append(u.getId()).append('|').append(u.getUsername()).append('|')
                    .append(u.getPasswordHash()).append('|').append(u.getRole().name()).append('|')
                    .append(u.getCreatedAt()).append('\n');
        }
        return sb.toString();
    }

    /** 写账户。 */
    private String accountsText(DataStore store) {
        StringBuilder sb = new StringBuilder("# 财务收支记账系统 - 账户（全部为公司账户）\n");
        sb.append("# 字段：ID | 名称 | 期初余额 | 当前余额\n");
        for (Account a : store.getAccounts().values()) {
            sb.append(a.getId()).append('|').append(a.getName()).append('|')
                    .append(a.getInitialBalance().toPlainString()).append('|')
                    .append(a.getBalance().toPlainString()).append('\n');
        }
        return sb.toString();
    }

    /** 写分类。 */
    private String categoriesText(DataStore store) {
        StringBuilder sb = new StringBuilder("# 财务收支记账系统 - 分类\n");
        sb.append("# 字段：ID | 名称 | 方向（兼容旧版两列）\n");
        for (Category c : store.getCategories().values()) {
            sb.append(c.getId()).append('|').append(c.getName()).append('|')
                    .append(c.getDirection() == null ? "" : c.getDirection().name()).append('\n');
        }
        return sb.toString();
    }

    private String billText(Bill b) {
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
        return sb.toString();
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
