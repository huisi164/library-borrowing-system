package com.example.library.entity;

/** 图书可暂不分类，已分配的分类由外键保护。 */
public record Category(long id, String name) {
    public long getId() { return id; }
    public String getName() { return name; }
}
