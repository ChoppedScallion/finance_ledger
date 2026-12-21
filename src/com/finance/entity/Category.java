package com.finance.entity;

import com.finance.exception.BizException;

import java.io.Serializable;
import java.util.Objects;

/** 分类：方向决定可用于哪种单据。 */
public class Category implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id;
    private String name;
    private Direction direction;

    public Category() {
    }

    public Category(String id, String name) {
        this.id = id;
        setName(name);
    }

    public Category(String id, String name, Direction direction) {
        this(id, name);
        this.direction = direction;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Direction getDirection() { return direction; }

    public void setDirection(Direction direction) { this.direction = direction; }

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
