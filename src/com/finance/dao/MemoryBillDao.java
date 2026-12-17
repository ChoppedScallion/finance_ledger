package com.finance.dao;

import com.finance.entity.Bill;
import com.finance.entity.BillStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** 单据的内存实现。 */
public class MemoryBillDao implements BillDao {

    private final DataStore store;

    public MemoryBillDao(DataStore store) {
        this.store = store;
    }

    @Override
    public void save(Bill bill) {
        store.getBills().put(bill.getId(), bill);
        store.markDirty();
    }

    @Override
    public Optional<Bill> findById(String id) {
        return Optional.ofNullable(store.getBills().get(id));
    }

    @Override
    public List<Bill> findAll() {
        return new ArrayList<>(store.getBills().values());
    }

    /** Stream 过滤：某账户下的全部单据。 */
    @Override
    public List<Bill> findByAccountId(String accountId) {
        return store.getBills().values().stream()
                .filter(b -> b.getAccountId().equals(accountId))
                .collect(Collectors.toList());
    }

    @Override
    public void remove(String id) {
        if (store.getBills().remove(id) != null) {
            store.markDirty();
        }
    }

    /**
     * 使用 Iterator 遍历并删除。
     * 易错点：在 for-each 循环中直接调用 map.remove() 会抛出 ConcurrentModificationException；
     * 正确做法是通过 Iterator.remove()。
     */
    @Override
    public int purgeVoidedBefore(LocalDateTime cutoff) {
        int count = 0;
        Iterator<Bill> it = store.getBills().values().iterator();
        while (it.hasNext()) {
            Bill b = it.next();
            if (b.getStatus() == BillStatus.VOIDED && b.getOccurredAt().isBefore(cutoff)) {
                it.remove();
                count++;
            }
        }
        if (count > 0) {
            store.markDirty();
        }
        return count;
    }
}
