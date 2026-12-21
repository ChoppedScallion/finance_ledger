package com.finance.service;

import com.finance.dao.AccountDao;
import com.finance.entity.Account;
import com.finance.entity.User;
import com.finance.exception.BizException;
import com.finance.util.IdGenerator;

import java.math.BigDecimal;
import java.util.List;

/** 账户业务：查账户、新增公司账户（仅管理员）。 */
public class AccountService {

    private final AccountDao accountDao;
    private final UnitOfWork uow;

    public AccountService(AccountDao accountDao, UnitOfWork uow) {
        this.accountDao = accountDao;
        this.uow = uow;
    }

    /** 列出全部账户（都是公司账户）。 */
    public List<Account> listAll() {
        return accountDao.findAll();
    }

    /** 按 id 查账户，不存在则抛异常。 */
    public Account findById(String id) {
        return accountDao.findById(id).orElseThrow(() -> new BizException("账户不存在：" + id));
    }

    /** 新增公司账户（仅管理员）。账户名不可重复。 */
    public Account createAccount(User operator, String name, BigDecimal initialBalance) {
        uow.requireAdmin(operator);
        String trimmed = name == null ? "" : name.trim();
        LedgerRules.text(trimmed, true);
        initialBalance = LedgerRules.amount(initialBalance, true);
        boolean exists = accountDao.findAll().stream()
                .anyMatch(a -> a.getName().equals(trimmed));
        if (exists) {
            throw new BizException("账户名已存在：" + trimmed);
        }
        Account account = new Account(IdGenerator.newId("A"), trimmed, initialBalance);
        uow.commitOrRollback("新增账户",
                () -> accountDao.save(account),
                () -> accountDao.remove(account.getId()));
        return account;
    }
}
