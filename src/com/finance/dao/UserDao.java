package com.finance.dao;

import com.finance.entity.User;

import java.util.List;
import java.util.Optional;

/** 用户数据访问接口。业务层只认识这个接口，不关心数据存在内存、文件还是数据库。 */
public interface UserDao {

    void save(User user);

    Optional<User> findById(String id);

    Optional<User> findByUsername(String username);

    List<User> findAll();

    void remove(String id);
}
