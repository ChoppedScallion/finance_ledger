package com.finance.service;

import com.finance.dao.CategoryDao;
import com.finance.entity.Category;
import com.finance.entity.Direction;

import java.util.List;

/** 分类业务：按单据方向提供录入选项。 */
public class CategoryService {

    private final CategoryDao categoryDao;

    public CategoryService(CategoryDao categoryDao) {
        this.categoryDao = categoryDao;
    }

    /** 全部分类，含历史分类。 */
    public List<Category> listAll() {
        return categoryDao.findAll();
    }

    /** 无方向的历史类别仅供回读，不能新录入。 */
    public List<Category> listByDirection(Direction direction) {
        List<Category> result = new java.util.ArrayList<>();
        for (Category category : categoryDao.findAll()) {
            if (direction != null && category.getDirection() == direction) result.add(category);
        }
        return result;
    }
}
