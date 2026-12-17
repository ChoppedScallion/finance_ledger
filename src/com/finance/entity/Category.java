package com.finance.entity;

import com.finance.exception.BizException;

import java.io.Serializable;
import java.util.Objects;

/** 分类：收入与支出共用一套粗分类，方向由单据本身决定，具体靠单据详情细追。 */
public class Category implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id;
    private String name;

    public Category() {
    }

    public Category(String id, String name) {
        this.id = id;
        setName(name);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new BizException("分类名不能为空");
        }
        this.name = name.trim();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Category)) {
            return false;
        }
        Category other = (Category) o;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
