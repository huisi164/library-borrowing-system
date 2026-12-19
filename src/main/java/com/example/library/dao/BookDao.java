package com.example.library.dao;

import com.example.library.dto.BookPage;
import com.example.library.entity.Book;
import java.sql.Connection;
import java.util.List;

/**
 * 图书与库存数据访问契约。库存写方法必须保留传入连接，由 Service 统一提交或回滚。
 */
public interface BookDao {
    Book findById(long bookId);

    /** 读者请求时在取图片的同一条 SQL 中限制上架状态。 */
    byte[] findCover(long bookId, boolean activeOnly);

    boolean lockById(Connection conn, long bookId);

    int decrementAvailable(Connection conn, long bookId);

    int incrementAvailable(Connection conn, long bookId);

    /** 读者检索：只返回上架图书。keyword 由 Service 做长度校验，空串表示不过滤。 */
    List<Book> searchActive(String keyword);

    /** 管理员检索：上架与已下架图书都返回。空串表示不过滤。 */
    List<Book> searchAll(String keyword);

    /** 分页使用服务端指定的上架范围，与库存事务相互独立。 */
    BookPage searchPage(String keyword, boolean activeOnly, long requestedPage, Long categoryId);

    /** 新增图书，初始可借数等于总册数，返回影响行数。 */
    int insert(Book book, byte[] coverJpeg);

    /** 无新图且未勾选移除时保持原封面。库存字段不受影响。 */
    int updateMeta(long bookId, String title, String author, Long categoryId, byte[] coverJpeg, boolean removeCover);

    /** 下架图书：is_active 置为 0，返回影响行数。 */
    int deactivate(long bookId);

    /** 统计在借、已归还及已归档的借阅记录。 */
    long countBorrowHistory(long bookId);

    /**
     * 物理删除图书，返回影响行数。
     * 业务表与归档表的 RESTRICT 外键防止并发借阅时误删。
     */
    int deleteById(long bookId);
}
