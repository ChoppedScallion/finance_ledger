package com.finance.service;

import com.finance.dao.CategoryDao;
import com.finance.entity.Category;

import java.util.List;

/** 分类业务：收入支出共用一套分类，录入时直接选。 */
public class CategoryService {

    private final CategoryDao categoryDao;

    public CategoryService(CategoryDao categoryDao) {
        this.categoryDao = categoryDao;
    }

    /** 全部分类（共用，不区分收支方向）。 */
    public List<Category> listAll() {
        return categoryDao.findAll();
    }
}
