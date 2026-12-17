package com.finance.dao;

import com.finance.entity.Category;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 分类的内存实现。 */
public class MemoryCategoryDao implements CategoryDao {

    private final DataStore store;

    public MemoryCategoryDao(DataStore store) {
        this.store = store;
    }

    @Override
    public void save(Category category) {
        store.getCategories().put(category.getId(), category);
        store.markDirty();
    }

    @Override
    public Optional<Category> findById(String id) {
        return Optional.ofNullable(store.getCategories().get(id));
    }

    @Override
    public List<Category> findAll() {
        return new ArrayList<>(store.getCategories().values());
    }
}
