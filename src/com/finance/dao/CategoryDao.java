package com.finance.dao;

import com.finance.entity.Category;

import java.util.List;
import java.util.Optional;

/** 分类数据访问接口（本版本只读使用，演示数据内置）。 */
public interface CategoryDao {

    void save(Category category);

    Optional<Category> findById(String id);

    List<Category> findAll();
}
