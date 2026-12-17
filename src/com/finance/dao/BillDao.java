package com.finance.dao;

import com.finance.entity.Bill;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** 单据数据访问接口。 */
public interface BillDao {

    void save(Bill bill);

    Optional<Bill> findById(String id);

    List<Bill> findAll();

    List<Bill> findByAccountId(String accountId);

    void remove(String id);

    /**
     * 物理删除早于 cutoff 的已作废单据（管理员维护用，可作为菜单扩展点）。
     * @return 实际删除的条数
     */
    int purgeVoidedBefore(LocalDateTime cutoff);
}
