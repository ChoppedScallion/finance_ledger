package com.finance.dao;

import com.finance.entity.Account;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 账户的内存实现。 */
public class MemoryAccountDao implements AccountDao {

    private final DataStore store;

    public MemoryAccountDao(DataStore store) {
        this.store = store;
    }

    @Override
    public void save(Account account) {
        store.getAccounts().put(account.getId(), account);
        store.markDirty();
    }

    @Override
    public Optional<Account> findById(String id) {
        return Optional.ofNullable(store.getAccounts().get(id));
    }

    @Override
    public List<Account> findAll() {
        return new ArrayList<>(store.getAccounts().values());
    }

    @Override
    public void remove(String id) {
        if (store.getAccounts().remove(id) != null) {
            store.markDirty();
        }
    }
}
