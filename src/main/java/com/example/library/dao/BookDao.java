package com.example.library.dao;

import com.example.library.entity.Book;
import java.sql.Connection;

/**
 * 图书与库存数据访问契约。库存写方法必须保留传入连接，由 Service 统一提交或回滚。
 */
public interface BookDao {
    Book findById(long bookId);

    boolean lockById(Connection conn, long bookId);

    int decrementAvailable(Connection conn, long bookId);

    int incrementAvailable(Connection conn, long bookId);
}
