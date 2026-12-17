package com.finance.dao;

import com.finance.entity.User;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 用户的内存实现：数据放在 DataStore 的 Map 里。 */
public class MemoryUserDao implements UserDao {

    private final DataStore store;

    public MemoryUserDao(DataStore store) {
        this.store = store;
    }

    @Override
    public void save(User user) {
        store.getUsers().put(user.getId(), user);
        store.markDirty();
    }

    @Override
    public Optional<User> findById(String id) {
        return Optional.ofNullable(store.getUsers().get(id));
    }

    /** Stream 过滤：在所有用户中找第一个用户名相同的。 */
    @Override
    public Optional<User> findByUsername(String username) {
        return store.getUsers().values().stream()
                .filter(u -> u.getUsername().equals(username))
                .findFirst();
    }

    /** 返回副本：外部修改返回的列表，不会影响内部数据。 */
    @Override
    public List<User> findAll() {
        return new ArrayList<>(store.getUsers().values());
    }

    @Override
    public void remove(String id) {
        if (store.getUsers().remove(id) != null) {
            store.markDirty();
        }
    }
}
