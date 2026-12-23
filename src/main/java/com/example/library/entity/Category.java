package com.example.library.entity;

import java.io.Serializable;
import java.util.Objects;

/** 图书可暂不分类，已分配的分类由外键保护。 */
public final class Category implements Serializable {
    private static final long serialVersionUID = 1L;

    private long id;
    private String name;

    public Category() {}

    public Category(long id, String name) {
        this.id = id;
        this.name = name;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    // 导入确认时，编号相同但已更名的分类也视为发生变化。
    @Override public boolean equals(Object other) {
        return other instanceof Category c && id == c.id && Objects.equals(name, c.name);
    }

    @Override public int hashCode() { return Objects.hash(id, name); }
}
