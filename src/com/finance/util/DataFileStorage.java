package com.finance.util;

import com.finance.dao.DataStore;
import com.finance.entity.*;
import java.io.IOException;
import java.nio.file.*;
import java.math.BigInteger;
import java.security.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Stream;
import static java.nio.charset.StandardCharsets.UTF_8;
import static com.finance.util.OrderCodec.*;

public class DataFileStorage {
    private final Path root;
    private final FileTransaction tx;
    private static final String USERS = "users.txt", TYPES = "order-types.txt",
            SEQ = "sequence.txt", LOG = "operation.log";
    private Map<String,String> last = new LinkedHashMap<>();

    public DataFileStorage(Path root) {
        this.root = root;
        tx = new FileTransaction(root);
    }

    private static String signed(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(UTF_8));
            return text + "# SHA256 " + String.format("%064x",new BigInteger(1,hash)) + "\n";
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    private String read(String name) throws IOException {
        String raw = Files.readString(root.resolve(name));
        int pos = raw.lastIndexOf("# SHA256 ");
        if (pos < 0 || !signed(raw.substring(0,pos)).equals(raw))
            throw new IOException(name + " 校验失败，请从完整备份恢复");
        last.put(name,raw);
        return raw.substring(0,pos);
    }

    public DataStore load() throws IOException {
        synchronized (DataFileStorage.class) {
            LegacyDetector.check(root);
            Files.createDirectories(root);
            tx.recover();
            last.clear();
            if (Files.notExists(root.resolve(USERS))) {
                try (Stream<Path> paths = Files.list(root)) {
                    if (paths.anyMatch(p -> !p.getFileName().toString().matches("data\\.lock|\\.(done|stage)-.*")
                            && !(p.endsWith("orders") && emptyDirectory(p))))
                        throw new IOException("已有数据缺少 users.txt，请检查备份");
                }
                return null;
            }
            DataStore store = new DataStore();
            String current = USERS;
            try {
                String[] users = read(USERS).split("\n");
                Set<String> names = new HashSet<>();
                for (int i=1; i<users.length; i++) {
                    String[] f = fields(users[i],5);
                    User user = new User(f[0],f[1],f[2],Role.valueOf(f[3]),LocalDateTime.parse(f[4],OrderTime.TIME));
                    check(f[0].matches("U[A-Z0-9]+") && names.add(f[1]) && store.getUsers().put(f[0],user)==null);
                    check(f[2].matches("pbkdf2\\$600000\\$[A-Za-z0-9+/]{22}==\\$[A-Za-z0-9+/]{43}=|[A-Fa-f0-9]{64}"));
                }
                check(!names.isEmpty() && usersText(store).equals(String.join("\n",users)+"\n"));
                current = TYPES;
                check(typesText().equals(read(TYPES)));
                current = SEQ;
                int count = Integer.parseInt(read(SEQ).strip());
                check(count >= 0);
                current = LOG;
                last.put(LOG, Files.readString(root.resolve(LOG)));
                current = "orders";
                try (Stream<Path> files = Files.list(root.resolve(current))) {
                    check(files.filter(p -> !p.getFileName().toString().matches("\\.order-.*\\.tmp")).count() == count);
                }
                for (int n=1; n<=count; n++) {
                    String id = DataStore.id(n);
                    current = "orders/" + id + ".txt";
                    Order o = decode(read(current));
                    check(id.equals(o.id));
                    if (!o.status.terminal() && !o.handlerId.isEmpty()) {
                        User u = store.getUsers().get(o.handlerId);
                        check(u != null && u.getRole()==Role.HANDLER && u.getUsername().equals(o.handler));
                    }
                    store.getOrders().put(id,o);
                }
                check(store.getUsers().values().stream().anyMatch(u -> u.getRole()==Role.ADMIN)
                        || (count==0 && names.equals(Set.of("clerk01","handler01","handler02"))));
                return store;
            } catch (RuntimeException ex) {
                throw new IOException(current + " 数据损坏，请核对备份",ex);
            }
        }
    }

    private static boolean emptyDirectory(Path p) {
        try (Stream<Path> s = Files.list(p)) { return s.findAny().isEmpty(); }
        catch (IOException ex) { return false; }
    }

    private static String usersText(DataStore store) {
        StringBuilder b = new StringBuilder("# ID|用户名|密码摘要|角色|创建时间\n");
        for (User u : store.getUsers().values())
            b.append(row(u.getId(),u.getUsername(),u.getPasswordHash(),u.getRole(),OrderTime.show(u.getCreatedAt())));
        return b.toString();
    }
    private static String typesText() {
        StringBuilder b = new StringBuilder("# 编码|订单类型\n");
        for (OrderType type : OrderType.values()) b.append(row(type,type.toString()));
        return b.toString();
    }

    public void save(DataStore store, String logLine) throws IOException {
        synchronized (DataFileStorage.class) {
            LegacyDetector.check(root);
            Files.createDirectories(root.resolve("orders"));
            Map<String,String> data = new LinkedHashMap<>();
            data.put(USERS,signed(usersText(store)));
            data.put(TYPES,signed(typesText()));
            for (Order order : store.getOrders().values())
                data.put("orders/"+order.id+".txt",signed(encode(order)));
            data.put(SEQ,signed(store.getOrders().size()+"\n"));
            data.put(LOG,last.getOrDefault(LOG,"")+logLine);
            Map<String,String> changed = new LinkedHashMap<>();
            for (Map.Entry<String,String> entry : data.entrySet()) {
                String name = entry.getKey(), old = last.get(name);
                if (entry.getValue().equals(old)) continue;
                Path path = root.resolve(name);
                if (old == null ? Files.exists(path) : !old.equals(Files.readString(path)))
                    throw new IOException(name + " 已被外部修改，请重新检查数据");
                changed.put(name,entry.getValue());
            }
            tx.commit(changed);
            last = data;
            store.clearDirty();
        }
    }
}
