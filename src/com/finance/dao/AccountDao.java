package com.finance.dao;

import com.finance.entity.Account;

import java.util.List;
import java.util.Optional;

/** 账户数据访问接口。 */
public interface AccountDao {

    void save(Account account);

    Optional<Account> findById(String id);

    List<Account> findAll();

    void remove(String id);
}
